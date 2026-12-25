# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Exercise the failure notification against a local fake webhook. The same file is used by both repositories."""

import contextlib
import http.server
import io
import json
import os
from pathlib import Path
import socketserver
import subprocess
import sys
import threading
import unittest
import urllib.parse
import urllib.request
from unittest.mock import patch

import notify_discord as notify


SCRIPT = Path(__file__).with_name("notify_discord.py")
HOOK_PATH = "/api/webhooks/123456789/secret-Token_value"
HOOK = f"https://discord.com{HOOK_PATH}"
RUN = "https://github.com/owner/repository/actions/runs/42"
ARGS = ["--deployable", "API (production)", "--version", "0.25.0", "--commit", "1a2b3c4d5e6f",
        "--run-url", RUN, "--recover-first", "docs/releases.md#hotfixes",
        "--recover-second", "docs/releases.md#rollback"]
# Values a deployment job holds that a message must never carry.
PRIVATE = {"SERVICE": "svc-private-name", "GCP_PROJECT_ID": "proj-private-id", "PUBLIC_URL": "https://api.example.com",
           "IMAGE_DIGEST": "sha256:" + "9" * 64}


class QuietServer(http.server.ThreadingHTTPServer):
    """Prints nothing, and joins its request threads on close."""

    daemon_threads = False
    block_on_close = True

    def handle_error(self, request, client_address):
        pass


class FakeWebhook:
    """A webhook on 127.0.0.1 that answers from a queue (the last answer repeats) and records each request.

    With `hold` set, a request waits until the test ends and gets no answer, so nothing is written to a client that gave
    up. `close` releases held requests and joins every thread.
    """

    def __init__(self):
        self.routes, self.requests, self.hold, self.release = {}, [], False, threading.Event()
        fake = self

        class Handler(http.server.BaseHTTPRequestHandler):
            def log_message(self, *args):
                pass

            def do_POST(self):
                body = self.rfile.read(int(self.headers.get("Content-Length") or 0))
                fake.requests.append({"method": "POST", "path": self.path, "body": body,
                                      "headers": {k.lower(): v for k, v in self.headers.items()}})
                if fake.hold:
                    fake.release.wait()
                    self.close_connection = True
                    return
                queue = fake.routes.get(("POST", self.path)) or [(404, "", {})]
                status, payload, headers = queue.pop(0) if len(queue) > 1 else queue[0]
                data = payload if isinstance(payload, bytes) else payload.encode()
                self.send_response(status)
                for name, value in headers.items():
                    self.send_header(name, value)
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                self.wfile.write(data)

        self.server = QuietServer(("127.0.0.1", 0), Handler)
        self.thread = threading.Thread(target=self.server.serve_forever, kwargs={"poll_interval": 0.05})
        self.thread.start()

    @property
    def url(self):
        return f"http://127.0.0.1:{self.server.server_port}"

    def answer(self, method, path, *responses):
        self.routes[(method, path)] = list(responses)

    def close(self):
        self.release.set()
        self.server.shutdown()
        self.server.server_close()
        self.thread.join()


class QuietTcpServer(socketserver.ThreadingTCPServer):
    daemon_threads = False
    block_on_close = True
    allow_reuse_address = True

    def handle_error(self, request, client_address):
        pass


# Answers http.client cannot parse: not an HTTP status line, a chunked body cut short, an overlong header line.
MALFORMED = {
    "status": b"GARBAGE\r\n\r\n",
    "chunked": b"HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n40\r\n{",
    "header": b"HTTP/1.1 204 No Content\r\nX-Long: " + b"a" * 70000 + b"\r\n\r\n",
}


class MalformedWebhook:
    """Reads one request per connection, sends one MALFORMED answer, and closes."""

    def __init__(self, kind):
        answer = MALFORMED[kind]
        self.requests = 0
        fake = self

        class Handler(socketserver.StreamRequestHandler):
            def handle(self):
                head = b""
                while b"\r\n\r\n" not in head:
                    chunk = self.request.recv(4096)
                    if not chunk:
                        return
                    head += chunk
                fake.requests += 1
                self.request.sendall(answer)

        self.server = QuietTcpServer(("127.0.0.1", 0), Handler)
        self.thread = threading.Thread(target=self.server.serve_forever, kwargs={"poll_interval": 0.05})
        self.thread.start()

    @property
    def url(self):
        return f"http://127.0.0.1:{self.server.server_address[1]}"

    def close(self):
        self.server.shutdown()
        self.server.server_close()
        self.thread.join()


class NotifyTest(unittest.TestCase):
    def setUp(self):
        self.http = FakeWebhook()
        self.addCleanup(self.http.close)
        self.http.answer("POST", HOOK_PATH, (204, b"", {}))
        real = notify.open_url
        self.target = self.http

        def to_fake(request, timeout):
            # The validated Discord address is kept; only its host is swapped for the local fake.
            self.assertEqual(HOOK, request.full_url)
            path = urllib.parse.urlsplit(request.full_url).path
            local = urllib.request.Request(f"{self.target.url}{path}", data=request.data,
                                           method=request.get_method(), headers=dict(request.header_items()))
            return real(local, timeout)

        self.enterContext(patch.object(notify, "open_url", side_effect=to_fake))
        self.enterContext(patch.object(notify, "RETRY_DELAY_SECONDS", 0))

    def notify(self, args=ARGS, **env):
        values = {"DISCORD_OPS_WEBHOOK_URL": HOOK, **PRIVATE, **env}
        out = io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(out):
            code = notify.main(list(args), values)
        text = out.getvalue()
        self.assertNotIn("secret-Token_value", text)
        self.assertNotIn("123456789", text)
        self.assertNotIn("127.0.0.1", text)
        return code, text

    def sent(self):
        posts = [r for r in self.http.requests if r["method"] == "POST"]
        self.assertTrue(posts, "nothing was posted")
        payload = json.loads(posts[-1]["body"])
        for value in PRIVATE.values():
            self.assertNotIn(value, posts[-1]["body"].decode())
        return payload

    def test_payload_shape_and_content(self):
        code, text = self.notify(DEPLOY_OUTCOME="success", FAILED_CHECKS="session-store,,origin-giveaways,")
        self.assertEqual(0, code)
        self.assertIn("Sent the failure notification.", text)
        payload = self.sent()
        self.assertEqual({"content", "allowed_mentions"}, set(payload))
        self.assertEqual({"parse": []}, payload["allowed_mentions"])
        self.assertEqual(
            "**API (production): verification failed.**\n"
            "Checks: session-store, origin-giveaways.\n"
            "Version 0.25.0. Commit 1a2b3c4.\n"
            "Live now: the new deployment.\n"
            "Recover: 1. hotfix <https://github.com/owner/repository/blob/master/docs/releases.md#hotfixes> "
            "2. manual rollback <https://github.com/owner/repository/blob/master/docs/releases.md#rollback>\n"
            f"Run: <{RUN}>",
            payload["content"],
        )
        self.assertEqual("application/json", self.http.requests[-1]["headers"]["content-type"])

    def test_headlines_and_what_serves(self):
        cases = [
            ({"DEPLOY_OUTCOME": "failure"}, "deploy failed", "unconfirmed, the deploy step did not succeed"),
            ({"DEPLOY_OUTCOME": "skipped"}, "failed before the deploy step", "the previous deployment"),
            ({}, "failed before the deploy step", "the previous deployment"),
            ({"DEPLOY_OUTCOME": "success"}, "failed after the deploy step", "the new deployment"),
        ]
        for env, headline, live in cases:
            self.notify(**env)
            content = self.sent()["content"]
            self.assertIn(f": {headline}.**", content)
            self.assertIn(f"Live now: {live}.", content)
            self.assertNotIn("Checks:", content)

    def test_rollback_outcomes(self):
        note = ["--rollback-note", "If this release changed a cached route, purge the API cache."]
        cases = [
            ({"ROLLBACK_OUTCOME": "rolled-back", "AFTER_ROLLBACK": "success"}, "Rolled back and healthy.",
             "the previous version"),
            ({"ROLLBACK_OUTCOME": "rolled-back", "AFTER_ROLLBACK": "failure"}, "Rolled back and still failing.",
             "the previous version, which is failing its checks"),
            ({"ROLLBACK_OUTCOME": "failed"}, "Rollback failed.", "unconfirmed, check the service"),
            ({"ROLLBACK_OUTCOME": "skipped:non-additive-migration"}, "Not rolled back: non-additive-migration.",
             "the new deployment"),
            ({"ROLLBACK_OUTCOME": "skipped:<@everyone>"}, "Not rolled back: unknown reason.", "the new deployment"),
        ]
        for env, line, live in cases:
            self.notify(ARGS + note, DEPLOY_OUTCOME="success", FAILED_CHECKS="health", **env)
            content = self.sent()["content"]
            self.assertIn(f"\n{line}\n", content)
            self.assertIn(f"Live now: {live}.", content)
            self.assertLess(content.index("hotfix"), content.index("manual rollback"))
            self.assertEqual(env.get("ROLLBACK_OUTCOME") == "rolled-back", "purge the API cache" in content)

    def test_without_rollback_there_is_no_rollback_line(self):
        self.notify(DEPLOY_OUTCOME="success", FAILED_CHECKS="health")
        content = self.sent()["content"]
        self.assertNotIn("olled back", content)
        self.assertNotIn("Rollback", content)

    def test_check_ids_are_filtered(self):
        self.notify(DEPLOY_OUTCOME="success", FAILED_CHECKS="health,<@everyone>,health,@here,https://x.example")
        self.assertIn("Checks: health.", self.sent()["content"])

    def test_webhook_failure_exits_zero_without_the_address(self):
        self.http.answer("POST", HOOK_PATH, (500, "no", {}))
        code, text = self.notify(DEPLOY_OUTCOME="failure")
        self.assertEqual(0, code)
        self.assertIn("::warning::The Discord notification was not delivered (HTTP 500).", text)
        self.assertEqual(2, len(self.http.requests), "one attempt and one retry")

    def test_retry_delivers(self):
        self.http.answer("POST", HOOK_PATH, (500, "no", {}), (204, b"", {}))
        code, text = self.notify(DEPLOY_OUTCOME="failure")
        self.assertEqual(0, code)
        self.assertIn("Sent the failure notification.", text)

    def test_timeout_exits_zero(self):
        self.http.hold = True
        with patch.object(notify, "TIMEOUT_SECONDS", 0.2):
            code, text = self.notify(DEPLOY_OUTCOME="failure")
        self.assertEqual(0, code)
        self.assertIn("::warning::The Discord notification was not delivered (no response).", text)

    def test_malformed_answers_exit_zero_without_a_traceback(self):
        expected = {"status": "(no response)", "header": "(no response)", "chunked": None}
        for kind, status in expected.items():
            fake = MalformedWebhook(kind)
            self.addCleanup(fake.close)
            self.target = fake
            code, text = self.notify(DEPLOY_OUTCOME="failure")
            self.assertEqual(0, code, kind)
            self.assertNotIn("Traceback", text, kind)
            if status:
                self.assertIn(f"::warning::The Discord notification was not delivered {status}.", text, kind)
                self.assertEqual(2, fake.requests, f"{kind}: one attempt and one retry")
            else:
                # The status line said 204; the body is never read, so the post counts as delivered.
                self.assertIn("Sent the failure notification.", text, kind)

    def test_pinned_service_names_what_serves(self):
        self.notify(DEPLOY_OUTCOME="success", FAILED_CHECKS="traffic-pinned", ROLLBACK_OUTCOME="skipped:pinned")
        content = self.sent()["content"]
        self.assertIn("\nNot rolled back: pinned.\n", content)
        self.assertIn("\nLive now: the revision pinned earlier by hand. The new revision is ready and receives no "
                      "traffic.\n", content)

    def test_stopped_runs(self):
        rows = [
            ({"PRIOR_RESULTS": "success,failure", "DEPLOY_JOB_RESULT": "skipped"}, "failed before the deploy job",
             "the previous deployment, nothing was deployed"),
            ({"PRIOR_RESULTS": "failure,cancelled", "DEPLOY_JOB_RESULT": "skipped"}, "failed before the deploy job",
             "the previous deployment, nothing was deployed"),
            ({"PRIOR_RESULTS": "success,cancelled", "DEPLOY_JOB_RESULT": "cancelled"},
             "cancelled before the deploy job", "the previous deployment, nothing was deployed"),
            ({"PRIOR_RESULTS": "success,success", "DEPLOY_JOB_RESULT": "cancelled"},
             "cancelled or timed out in the deploy job", "unconfirmed, check the service"),
            ({"PRIOR_RESULTS": "success,success", "DEPLOY_JOB_RESULT": "failure"}, "failed in the deploy job",
             "unconfirmed, check the service"),
            ({"PRIOR_RESULTS": "success,failures,Failure", "DEPLOY_JOB_RESULT": "weird"}, "stopped",
             "unconfirmed, check the service"),
        ]
        for env, headline, live in rows:
            # Step-level values are ignored in this mode.
            self.notify(ARGS + ["--rollback-note", "Purge the cache."], DEPLOY_OUTCOME="success",
                        FAILED_CHECKS="health", ROLLBACK_OUTCOME="rolled-back", AFTER_ROLLBACK="success", **env)
            self.assertEqual(
                f"**API (production): {headline}.**\n"
                "Version 0.25.0. Commit 1a2b3c4.\n"
                f"Live now: {live}.\n"
                "Recover: 1. hotfix <https://github.com/owner/repository/blob/master/docs/releases.md#hotfixes> "
                "2. manual rollback <https://github.com/owner/repository/blob/master/docs/releases.md#rollback>\n"
                f"Run: <{RUN}>",
                self.sent()["content"],
                env,
            )

    def test_redirect_is_not_followed(self):
        self.http.answer("POST", HOOK_PATH, (307, "", {"Location": "http://192.0.2.1/"}))
        code, text = self.notify(DEPLOY_OUTCOME="failure")
        self.assertEqual(0, code)
        self.assertIn("(HTTP 307)", text)

    def test_webhook_address_is_validated(self):
        refused = [
            "http://discord.com/api/webhooks/1/abc",
            "https://discord.com.evil.example/api/webhooks/1/abc",
            "https://evil.example/api/webhooks/1/abc",
            "https://discord.com/api/webhooks/1/abc/extra",
            "https://discord.com/api/webhooks/1/abc?wait=true",
            "https://discord.com/api/webhooks/x/abc",
            " https://discord.com/api/webhooks/1/abc",
            "https://discord.com/api/webhooks/1/abc\n",
        ]
        for url in refused:
            code, text = self.notify(DISCORD_OPS_WEBHOOK_URL=url)
            self.assertEqual(0, code, url)
            self.assertIn("::warning::DISCORD_OPS_WEBHOOK_URL is not a Discord webhook URL", text)
            self.assertNotIn("evil", text)
            self.assertNotIn("abc", text)
        self.assertEqual([], self.http.requests)
        for url in ("https://discord.com/api/webhooks/1/a_B-9", "https://discordapp.com/api/webhooks/22/x"):
            self.assertTrue(notify.WEBHOOK.fullmatch(url), url)

    def test_unset_webhook_skips(self):
        code, text = self.notify(DISCORD_OPS_WEBHOOK_URL="")
        self.assertEqual(0, code)
        self.assertIn("::notice::Skipping the Discord notification", text)
        self.assertEqual([], self.http.requests)

    def test_bad_arguments_are_refused_without_values(self):
        cases = [
            ["--deployable", "API"],
            [*ARGS[:2], "--commit", "nothex!", *ARGS[6:]],
            [*ARGS[:6], "--run-url", "https://example.com/somewhere", *ARGS[8:]],
            [*ARGS[:8], "--recover-first", "../../etc/passwd", *ARGS[10:]],
            [*ARGS[:8], "--recover-first", "https://evil.example/x", *ARGS[10:]],
            ["--deployable", "<@everyone>", *ARGS[2:]],
        ]
        for args in cases:
            code, text = self.notify(args)
            self.assertEqual(0, code, args)
            self.assertIn("::warning::The Discord notification was not sent", text)
            self.assertNotIn("evil", text)
            self.assertNotIn("passwd", text)
        self.assertEqual([], self.http.requests)

    def test_entry_point(self):
        env = {k: v for k, v in os.environ.items() if k != "DISCORD_OPS_WEBHOOK_URL"}
        result = subprocess.run([sys.executable, "-B", str(SCRIPT), *ARGS], capture_output=True, text=True, env=env,
                                check=False)
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("Skipping the Discord notification", result.stdout)


if __name__ == "__main__":
    unittest.main()
