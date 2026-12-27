# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Exercise the web deployment checks against a local fake of Cloudflare Pages and a fake API."""

import json
from pathlib import Path
import shutil
import subprocess
import sys
import unittest
from unittest.mock import patch

import verify_web_deploy as verify
from web_deploy_test_support import (
    ACCESS, ACCESS_HEADERS, COMMIT, OLD_COMMIT, FakeHttp, FakePages, MalformedHttp, WebDeployTestCase, sha256,
    write_dist,
)


SCRIPT = Path(__file__).with_name("verify_web_deploy.py")
ALL_PRODUCTION = ["build-info", "shell", "entry-asset", "headers", "pages", "legal", "worker", "not-found",
                  "assetlinks", "private-files", "robots"]


def build_info(commit=COMMIT, environment="production"):
    return {"environment": environment, "version": "0.39.0", "commit": commit}


class SiteTest(WebDeployTestCase):
    module = verify

    def setUp(self):
        super().setUp()
        self.dist = write_dist(self.temp / "dist")
        self.staging_dist = write_dist(self.temp / "staging-dist", staging=True)

    def pages(self, dist=None, info=None, **options):
        return self.serve(FakePages(dist or self.dist, info if info is not None else build_info(), **options))

    def site(self, fake, mode="production", dist=None, extra=(), env=None):
        argv = ["site", "--mode", mode, "--base-url", fake.url, "--dist", str(dist or self.dist),
                "--expect-commit", COMMIT, *extra]
        return self.run_main(argv, env if env is not None else {})

    def statuses(self, text):
        found = {}
        for line in text.splitlines():
            status, _, rest = line.partition(" ")
            if status in ("PASS", "WARN", "FAIL"):
                found[rest.partition(":")[0]] = status
        return found

    def test_healthy_production_passes_without_the_access_token(self):
        fake = self.pages()
        code, text = self.site(fake, env=dict(ACCESS))
        self.assertEqual(0, code, text)
        self.assertEqual({check: "PASS" for check in ALL_PRODUCTION}, self.statuses(text))
        self.assertEqual({"failed": ""}, self.outputs())
        for request in fake.http.requests:
            self.assertEqual("GET", request["method"])
            self.assertNotIn("cf-access-client-id", request["headers"])
            self.assertNotIn("cf-access-client-secret", request["headers"])

    def test_healthy_staging_passes_and_sends_the_token_only_to_the_site(self):
        fake = self.pages(self.staging_dist, build_info(environment="staging"), access=True)
        code, text = self.site(fake, "staging", self.staging_dist, env=dict(ACCESS))
        self.assertEqual(0, code, text)
        self.assertEqual({**{check: "PASS" for check in ALL_PRODUCTION}, "access": "PASS"}, self.statuses(text))
        without = [r for r in fake.http.requests if "cf-access-client-id" not in r["headers"]]
        self.assertEqual(["/build-info.json"], [r["path"] for r in without], "only the access check goes without")
        for request in fake.http.requests:
            if request not in without:
                secret = ACCESS_HEADERS["cf-access-client-secret"]
                self.assertEqual(secret, request["headers"]["cf-access-client-secret"])

    def test_a_pattern_with_two_rules_is_wrong_usage(self):
        # Staging builds once appended a second /* rule, and Pages dropped the first one's security headers.
        headers = self.staging_dist / "_headers"
        headers.write_text(headers.read_text(encoding="utf-8") + "\n/*\n  X-Robots-Tag: noindex\n", encoding="utf-8")
        fake = self.pages(self.staging_dist, build_info(environment="staging"), access=True)
        code, text = self.site(fake, "staging", self.staging_dist, env=dict(ACCESS))
        self.assertEqual(2, code, text)
        self.assertIn("more than one rule for /*", text)
        self.assertEqual([], fake.http.requests)

    def test_staging_requires_the_service_token(self):
        fake = self.pages(self.staging_dist, build_info(environment="staging"), access=True)
        code, text = self.site(fake, "staging", self.staging_dist, env={})
        self.assertEqual(2, code)
        self.assertIn("ACCESS_ID and ACCESS_SECRET must both be set", text)
        self.assertEqual([], fake.http.requests)

    def test_an_alias_without_access_refusal_fails(self):
        fake = self.pages(self.staging_dist, build_info(environment="staging"), access=False)
        code, text = self.site(fake, "staging", self.staging_dist, env=dict(ACCESS))
        self.assertEqual(1, code)
        self.assertEqual("FAIL", self.statuses(text)["access"])
        self.assertIn("the staging alias is public (HTTP 200)", text)
        self.assertEqual({"failed": "access"}, self.outputs())

    def test_staging_robots(self):
        cases = [
            ({"/robots.txt": (200, "User-agent: *\nAllow: /\n", {})}, "staging's robots.txt must disallow everything"),
            ({"/": (200, (self.staging_dist / "index.html").read_bytes(), {})}, None),
        ]
        for override, message in cases:
            fake = self.pages(self.staging_dist, build_info(environment="staging"), access=True)
            fake.override = override
            code, text = self.site(fake, "staging", self.staging_dist, env=dict(ACCESS))
            self.assertEqual(1, code)
            self.assertEqual("FAIL", self.statuses(text)["robots"], text)
            if message:
                self.assertIn(message, text)
            else:
                self.assertIn("staging must send X-Robots-Tag: noindex", text)

    def test_each_check_fails_on_its_own(self):
        index = (self.dist / "index.html").read_text(encoding="utf-8")
        headers = {"Content-Security-Policy": "frame-ancestors 'none'", "X-Frame-Options": "DENY",
                   "X-Content-Type-Options": "nosniff", "Strict-Transport-Security": "max-age=31536000"}
        immutable = {**headers, "Cache-Control": "public, max-age=31536000, immutable"}
        entry = (self.dist / "assets/index-AbCdEfGh.js").read_bytes()
        not_found = (self.dist / "404.html").read_bytes()
        cases = {
            "build-info": ({}, build_info(OLD_COMMIT)),
            "shell": ({"/": (200, index.replace("index-StYlEaBc.css", "index-OtHeRsTy.css"), headers)}, None),
            "entry-asset": ({"/assets/index-AbCdEfGh.js": (200, entry + b"// changed\n", immutable)}, None),
            "headers": ({"/": (200, index, {k: v for k, v in headers.items() if k != "X-Frame-Options"})}, None),
            "pages": ({"/sign-in": (404, not_found, headers)}, None),
            "legal": ({"/terms/": (404, not_found, headers)}, None),
            "worker": ({"/games/1942": (500, "error", headers)}, None),
            "not-found": ({}, None),
            "assetlinks": ({"/.well-known/assetlinks.json": (200, "[]", headers)}, None),
            "private-files": ({"/_headers": (200, "/*\n", headers)}, None),
            "robots": ({"/": (200, index, {**headers, "X-Robots-Tag": "noindex"})}, None),
        }
        for check, (override, info) in cases.items():
            with self.subTest(check):
                fake = self.pages(info=info)
                fake.override = override
                if check == "not-found":
                    # A single-page fallback: an unused address answers 200 with the page that looks like a 404.
                    fake.http.handler = lambda request, real=fake.answer, body=not_found: (
                        (200, body, headers) if request["path"].startswith("/deploy-check-") else real(request))
                code, text = self.site(fake)
                self.assertEqual(1, code, text)
                failed = [name for name, status in self.statuses(text).items() if status == "FAIL"]
                self.assertEqual([check], failed, text)
                self.assertEqual(check, self.outputs()["failed"])
                self.output.write_text("", encoding="utf-8")

    def test_each_legal_page_and_the_logo_must_be_served_as_built(self):
        not_found = (self.dist / "404.html").read_bytes()
        privacy = (self.dist / "privacy/index.html").read_text(encoding="utf-8")
        app_page = (self.dist / "index.html").read_bytes()
        cases = {
            "a missing page": ({"/privacy/services/": (404, not_found, {})}, "/privacy/services/ answered HTTP 404"),
            "another title": ({"/privacy/": (200, privacy.replace("Privacy Policy", "Another title"), {})},
                              "/privacy/ answered HTTP 200 without its title"),
            "the app instead of a page": ({"/terms/": (200, app_page, {})}, "/terms/ answered HTTP 200 without"),
            "a redirect instead of a page": ({"/terms/": (308, "", {"Location": "/terms"})},
                                             "/terms/ answered HTTP 308 without its title"),
            "other logo bytes": ({"/email/braindance-wordmark.png": (200, b"\x89PNG changed", {})},
                                 "the email logo answered HTTP 200 without the built bytes"),
            "a missing logo": ({"/email/braindance-wordmark.png": (404, not_found, {})},
                               "the email logo answered HTTP 404"),
        }
        for name, (override, message) in cases.items():
            with self.subTest(name):
                fake = self.pages()
                fake.override = override
                code, text = self.site(fake)
                self.assertEqual(1, code, text)
                self.assertIn(f"FAIL legal: {message}", text)
                self.assertEqual("legal", self.outputs()["failed"])
                self.output.write_text("", encoding="utf-8")

    def test_legal_pages_are_reached_by_their_slash_addresses_only(self):
        fake = self.pages()
        code, text = self.site(fake)
        self.assertEqual(0, code, text)
        self.assertEqual(["/privacy/", "/privacy/services/", "/terms/", "/email/braindance-wordmark.png"],
                         [path for path in fake.http.paths() if "privacy" in path or "terms" in path or "email" in path])
        self.assertIn("PASS legal:", text)
        # The address without its slash is a redirect in the fake, as it is on Pages, so a check that asked for it
        # would fail here.
        answer = verify.request(f"{fake.url}/privacy")
        self.assertEqual((308, "/privacy/"), (answer.status, answer.headers["location"]))

    def test_a_distribution_without_a_legal_page_or_the_logo_is_wrong_usage(self):
        for missing in ("privacy/index.html", "terms/index.html", "email/braindance-wordmark.png"):
            with self.subTest(missing):
                dist = write_dist(self.temp / f"without-{missing.replace('/', '-')}")
                (dist / missing).unlink()
                fake = self.pages(dist=dist)
                code, text = self.site(fake, dist=dist)
                self.assertEqual(2, code, text)
                self.assertEqual([], fake.http.requests)

    def test_entry_asset_needs_its_immutable_header(self):
        fake = self.pages()
        entry = (self.dist / "assets/index-AbCdEfGh.js").read_bytes()
        fake.override = {"/assets/index-AbCdEfGh.js": (200, entry, {"Cache-Control": "no-cache"})}
        code, text = self.site(fake)
        self.assertEqual(1, code)
        self.assertIn("FAIL entry-asset: the entry module lacks Cache-Control", text)

    def test_unknown_game_answers_with_the_404_page(self):
        code, text = self.site(self.pages(game_status=404))
        self.assertEqual(0, code, text)
        self.assertIn("PASS worker: a game page answered with the 404 page", text)

    def test_old_content_for_two_attempts_then_new_passes(self):
        fake = self.pages()
        old, new = (200, build_info(OLD_COMMIT), {}), (200, build_info(), {})
        fake.http.answer("GET", "/build-info.json", old, old, new)
        code, text = self.site(fake)
        self.assertEqual(0, code, text)
        self.assertEqual(3, fake.http.paths().count("/build-info.json"))
        self.assertEqual([10, 10], self.clock.waits)

    def test_propagation_checks_are_retried_up_to_the_attempts(self):
        fake = self.pages(info=build_info(OLD_COMMIT))
        code, text = self.site(fake, extra=["--attempts", "4", "--delay", "3"])
        self.assertEqual(1, code)
        self.assertEqual(4, fake.http.paths().count("/build-info.json"))
        # The shell and entry module passed on the first attempt and are not asked again.
        self.assertEqual(1, fake.http.paths().count("/assets/index-AbCdEfGh.js"))
        self.assertEqual([3, 3, 3], self.clock.waits)

    def test_the_deadline_ends_the_run(self):
        fake = self.pages(info=build_info(OLD_COMMIT))
        code, text = self.site(fake, extra=["--deadline", "25"])
        self.assertEqual(1, code)
        self.assertLessEqual(sum(self.clock.waits), 25)
        self.assertEqual(3, fake.http.paths().count("/build-info.json"))
        statuses = self.statuses(text)
        self.assertEqual("FAIL", statuses["build-info"])
        for check in ALL_PRODUCTION[3:]:
            self.assertEqual("FAIL", statuses[check])
        self.assertEqual(len(ALL_PRODUCTION[3:]), text.count(": no answer in time"))
        self.assertEqual(",".join(ALL_PRODUCTION[:1] + ALL_PRODUCTION[3:]), self.outputs()["failed"])

    def test_a_silent_site_fails_by_id(self):
        fake = self.pages()
        fake.http.hold = True
        with patch.object(verify, "REQUEST_TIMEOUT_SECONDS", 0.1), patch.object(verify, "GENERIC_ATTEMPTS", 1):
            code, text = self.site(fake, extra=["--attempts", "1"])
        self.assertEqual(1, code)
        self.assertEqual(set(ALL_PRODUCTION), set(self.outputs()["failed"].split(",")))
        self.assertIn("FAIL build-info: no answer", text)

    def test_malformed_answers_fail_by_id_without_a_traceback(self):
        for kind in ("status", "chunked", "header"):
            with self.subTest(kind):
                fake = self.serve(MalformedHttp(kind))
                code, text = self.site(fake, extra=["--attempts", "2"])
                self.assertEqual(1, code)
                self.assertEqual(ALL_PRODUCTION, self.outputs()["failed"].split(","))
                self.assertIn("FAIL build-info: no answer", text)
                self.assertGreaterEqual(fake.requests, 2, "the propagation checks are retried")
                self.output.write_text("", encoding="utf-8")

    def test_malformed_answer_through_the_entry_point(self):
        fake = self.serve(MalformedHttp("chunked"))
        result = subprocess.run(
            [sys.executable, "-B", str(SCRIPT), "site", "--mode", "production", "--base-url", fake.url, "--dist",
             str(self.dist), "--expect-commit", COMMIT, "--attempts", "1", "--deadline", "0.5"],
            capture_output=True, text=True, check=False,
            env={"PATH": "/usr/bin:/bin", "GITHUB_OUTPUT": str(self.output)},
        )
        self.assertEqual(1, result.returncode, result.stderr)
        self.assertEqual("", result.stderr)
        self.assertNotIn("Traceback", result.stdout)
        self.assert_private(result.stdout)
        self.assertEqual(ALL_PRODUCTION, self.outputs()["failed"].split(","))

    def test_wrong_usage_names_no_value(self):
        fake = self.pages()
        cases = [
            ["site", "--mode", "production", "--base-url", "http://example.com", "--dist", str(self.dist),
             "--expect-commit", COMMIT],
            ["site", "--mode", "production", "--base-url", "https://user:pw@example.com", "--dist", str(self.dist),
             "--expect-commit", COMMIT],
            ["site", "--mode", "production", "--base-url", fake.url, "--dist", str(self.dist),
             "--expect-commit", "abc"],
            ["site", "--mode", "production", "--base-url", fake.url, "--dist", str(self.temp / "nothing"),
             "--expect-commit", COMMIT],
            ["site", "--mode", "production", "--base-url", fake.url, "--expect-commit", COMMIT],
            ["site", "--mode", "elsewhere", "--base-url", fake.url],
            ["site", "--mode", "staging", "--base-url", fake.url, "--after-rollback", str(self.temp / "record")],
        ]
        for argv in cases:
            code, text = self.run_main(argv, {})
            self.assertEqual(2, code, argv)
            self.assertNotIn("example.com", text)
            self.assertNotIn("pw", text)
        self.assertEqual([], fake.http.requests)

    def test_only_https_or_loopback(self):
        self.assertEqual("https://app.example.com", verify.base_url("https://app.example.com/"))
        self.assertEqual("http://127.0.0.1:8090", verify.base_url("http://127.0.0.1:8090"))
        self.assertEqual("http://localhost:8090", verify.base_url("http://localhost:8090/"))
        for value in ("http://app.example.com", "http://127.0.0.2", "ftp://127.0.0.1", "https://", "https://a.b?x=1",
                      "https://a.b#x", "http://localhost.example.com", "http://127.0.0.1:port"):
            with self.assertRaises(verify.UsageError, msg=value):
                verify.base_url(value)


class AfterRollbackTest(WebDeployTestCase):
    module = verify

    def setUp(self):
        super().setUp()
        self.dist = write_dist(self.temp / "dist")
        entry = (self.dist / "assets/index-AbCdEfGh.js").read_bytes()
        self.record = self.temp / "pages-previous.json"
        self.record.write_text(json.dumps({"state": "recorded", "live": {
            "commit": OLD_COMMIT, "assets": ["/assets/index-AbCdEfGh.js", "/assets/index-StYlEaBc.css",
                                             "/assets/kotlin-KoTlInAb.js"],
            "policy": verify.policy((self.dist / "index.html").read_text(encoding="utf-8")),
            "entry": "/assets/index-AbCdEfGh.js", "entry_sha256": sha256(entry)}}), encoding="utf-8")

    def after(self, fake):
        return self.run_main(["site", "--mode", "production", "--base-url", fake.url, "--after-rollback",
                              str(self.record)], {})

    def test_the_recorded_deployment_serves_again(self):
        fake = self.serve(FakePages(self.dist, build_info(OLD_COMMIT)))
        code, text = self.after(fake)
        self.assertEqual(0, code, text)
        for check in ("build-info", "shell", "entry-asset", "not-found", "private-files", "robots"):
            self.assertIn(f"PASS {check}:", text)
        self.assertNotIn("headers", text)
        self.assertNotIn("legal", text)

    def test_the_legal_pages_are_not_asked_for_after_a_rollback(self):
        # The deployment served before may predate the legal pages, so a missing page must not fail the rollback.
        shutil.rmtree(self.dist / "privacy")
        (self.dist / "terms/index.html").unlink()
        (self.dist / "email/braindance-wordmark.png").unlink()
        fake = self.serve(FakePages(self.dist, build_info(OLD_COMMIT)))
        code, text = self.after(fake)
        self.assertEqual(0, code, text)
        self.assertNotIn("legal", text)
        for path in fake.http.paths():
            self.assertNotIn(path, ("/privacy/", "/privacy/services/", "/terms/", "/email/braindance-wordmark.png"))

    def test_another_deployment_still_serving_fails(self):
        fake = self.serve(FakePages(self.dist, build_info(COMMIT)))
        code, text = self.after(fake)
        self.assertEqual(1, code)
        self.assertEqual("build-info", self.outputs()["failed"])

    def test_an_unreadable_record_is_wrong_usage(self):
        fake = self.serve(FakePages(self.dist, build_info(OLD_COMMIT)))
        for content in ("", "[]", json.dumps({"live": {"commit": "short"}})):
            self.record.write_text(content, encoding="utf-8")
            code, text = self.after(fake)
            self.assertEqual(2, code)
        self.assertEqual([], fake.http.requests)


class ApiVersionTest(WebDeployTestCase):
    module = verify

    def setUp(self):
        super().setUp()
        self.api = self.serve(FakeHttp())
        self.dist = self.temp / "dist"
        self.dist.mkdir()
        self.write_policy(self.api.url)
        self.contract = self.temp / "openapi.json"
        self.contract_with("0.25.0")

    def write_policy(self, origin):
        (self.dist / "index.html").write_text(
            f'<meta http-equiv="Content-Security-Policy" content="default-src \'self\'; img-src \'self\' {origin}; '
            f'connect-src \'self\' {origin}; object-src \'none\'">', encoding="utf-8")

    def contract_with(self, value):
        info = {"title": "Braindance API", "version": "1.1.0"}
        if value is not None:
            info["x-min-backend-version"] = value
        self.contract.write_text(json.dumps({"openapi": "3.1.0", "info": info, "paths": {}}), encoding="utf-8")

    def health(self, *answers):
        self.api.answer("GET", "/health", *answers)

    def gate(self, *extra):
        return self.run_main(["api-version", "--contract", str(self.contract), "--dist", str(self.dist),
                              "--expect-commit", COMMIT, *extra], {})

    def test_equal_and_newer_pass(self):
        for version in ("0.25.0", "0.25.3", "1.0.0"):
            self.health((200, {"ok": True, "version": version}, {}))
            code, text = self.gate()
            self.assertEqual(0, code, text)
            self.assertIn(f"PASS api-version: the API reports {version}, at least 0.25.0", text)
        self.assertEqual(["GET"], list({r["method"] for r in self.api.requests}))

    def test_older_fails_and_says_to_deploy_the_api_first(self):
        self.health((200, {"ok": True, "version": "0.24.9"}, {}))
        code, text = self.gate()
        self.assertEqual(1, code)
        self.assertIn("FAIL api-version: the API reports 0.24.9, older than the 0.25.0 this release needs; deploy the "
                      "API first", text)
        self.assertEqual({"failed": "api-version"}, self.outputs())
        self.assertEqual(1, len(self.api.requests), "a version answer is final")

    def test_versions_compare_as_numbers(self):
        self.contract_with("0.10.0")
        self.health((200, {"ok": True, "version": "0.9.0"}, {}))
        code, text = self.gate()
        self.assertEqual(1, code, text)
        self.contract_with("0.9.0")
        self.health((200, {"ok": True, "version": "0.10.0"}, {}))
        code, text = self.gate()
        self.assertEqual(0, code, text)

    def test_no_usable_answer_fails(self):
        answers = {
            "unreachable": None,
            "challenge": (403, "<html>Just a moment...</html>", {"Content-Type": "text/html"}),
            "server error": (503, {"error": "down"}, {}),
            "not json": (200, "ok", {}),
            "no version": (200, {"ok": True}, {}),
        }
        for name, answer in answers.items():
            with self.subTest(name):
                self.api.requests.clear()
                self.clock.waits.clear()
                if answer is None:
                    self.write_policy("http://127.0.0.1:9")
                else:
                    self.write_policy(self.api.url)
                    self.health(answer)
                code, text = self.gate()
                self.assertEqual(1, code, text)
                self.assertIn("FAIL api-version: no usable answer from the API's health check; this release needs API "
                              "0.25.0 or later", text)
                self.assertEqual([10] * 2, self.clock.waits, "three attempts, ten seconds apart")
                if answer is not None:
                    self.assertEqual(3, len(self.api.requests))

    def test_a_cold_start_is_waited_for(self):
        self.health((503, "", {}), (503, "", {}), (200, {"ok": True, "version": "0.25.0"}, {}))
        code, text = self.gate()
        self.assertEqual(0, code, text)
        self.assertEqual([10, 10], self.clock.waits)

    def test_an_override_for_this_commit_turns_no_answer_into_a_warning(self):
        self.health((503, "", {}))
        code, text = self.gate("--override", COMMIT)
        self.assertEqual(0, code, text)
        self.assertIn("WARN api-version: no usable answer from the API's health check; the override names this "
                      "commit, so the deployment proceeds without a known API version", text)
        self.assertIn("::warning::API version gate overridden for this commit: the API gave no usable answer.", text)
        self.assertNotIn(COMMIT, text)
        self.assertEqual({"failed": ""}, self.outputs())
        self.assertEqual(3, len(self.api.requests), "the override does not skip the attempts")

    def test_an_override_never_accepts_an_older_api(self):
        self.health((200, {"ok": True, "version": "0.24.9"}, {}))
        code, text = self.gate("--override", COMMIT)
        self.assertEqual(1, code, text)
        self.assertIn("FAIL api-version: the API reports 0.24.9, older than the 0.25.0 this release needs; deploy the "
                      "API first", text)
        self.assertNotIn("::warning::", text)
        self.assertEqual({"failed": "api-version"}, self.outputs())
        self.assertEqual(1, len(self.api.requests))

    def test_an_override_for_another_commit_is_ignored(self):
        for value in (OLD_COMMIT, "true", COMMIT[:20], f" {OLD_COMMIT} "):
            with self.subTest(value):
                self.api.requests.clear()
                self.health((503, "", {}))
                code, text = self.gate("--override", value)
                self.assertEqual(1, code, text)
                self.assertIn("::notice::The override names another commit, so it is ignored.", text)
                self.assertIn("FAIL api-version: no usable answer", text)
                self.assertNotIn("::warning::", text)
                self.assertNotIn(value.strip(), text)
                self.assertEqual(3, len(self.api.requests))

    def test_an_override_is_stripped_and_matched_without_case(self):
        self.health((503, "", {}))
        code, text = self.gate("--override", f"  {COMMIT.upper()}\n")
        self.assertEqual(0, code, text)
        self.assertIn("WARN api-version", text)
        self.assertNotIn("::notice::", text)

    def test_an_empty_override_is_no_override(self):
        self.health((503, "", {}))
        code, text = self.gate("--override", "")
        self.assertEqual(1, code, text)
        self.assertNotIn("::notice::", text)

    def test_the_default_deadline_is_one_minute(self):
        self.assertEqual(60, verify.parser().parse_args(
            ["api-version", "--contract", "c", "--dist", "d"]).deadline)

    def test_malformed_answers_count_as_no_answer(self):
        for kind in ("status", "chunked", "header"):
            with self.subTest(kind):
                fake = self.serve(MalformedHttp(kind))
                self.write_policy(fake.url)
                code, text = self.gate()
                self.assertEqual(1, code)
                self.assertIn("FAIL api-version: no usable answer", text)
                self.assertEqual(3, fake.requests)

    def test_the_deadline_bounds_the_wait(self):
        self.health((503, "", {}))
        code, text = self.gate("--deadline", "25")
        self.assertEqual(1, code)
        self.assertLessEqual(sum(self.clock.waits), 25)

    def test_configuration_errors(self):
        cases = {
            "no field": lambda: self.contract_with(None),
            "two origins": lambda: self.write_policy(f"{self.api.url} https://other.example"),
            "plain http": lambda: self.write_policy("http://api-origin-private.example"),
            "no origin": lambda: self.write_policy(""),
        }
        for name, change in cases.items():
            with self.subTest(name):
                self.contract_with("0.25.0")
                self.write_policy(self.api.url)
                change()
                code, text = self.gate()
                self.assertEqual(2, code, text)
                self.assertNotIn("other.example", text)
        self.contract_with("0.25.0")
        self.write_policy(self.api.url)
        base = ["api-version", "--contract", str(self.contract), "--dist", str(self.dist)]
        arguments = {
            "override without a commit": [*base, "--override", COMMIT],
            "short commit": [*base, "--expect-commit", COMMIT[:12]],
            "short commit with an override": [*base, "--expect-commit", COMMIT[:12], "--override", COMMIT],
            "uppercase commit": [*base, "--expect-commit", COMMIT.upper()],
        }
        for name, argv in arguments.items():
            with self.subTest(name):
                code, text = self.run_main(argv, {})
                self.assertEqual(2, code, text)
                self.assertNotIn(COMMIT, text)
        self.assertEqual([], self.api.requests)

    def test_the_known_reporting_hosts_beside_the_api_are_not_the_api(self):
        hosts = "https://www.google-analytics.com https://region1.google-analytics.com"
        sentry = "https://o4500000000.ingest.de.sentry.io"
        for name, extra in {"google": hosts, "sentry": sentry, "both": f"{hosts} {sentry}"}.items():
            with self.subTest(name):
                self.write_policy(f"{self.api.url} {extra}")
                self.health((200, {"ok": True, "version": "0.25.0"}, {}))
                code, text = self.gate()
                self.assertEqual(0, code, text)
                self.assertIn("PASS api-version: the API reports 0.25.0", text)

    def test_the_known_hosts_do_not_let_a_second_unknown_origin_pass(self):
        known = "https://www.google-analytics.com https://o4500000000.ingest.de.sentry.io"
        cases = {
            "another origin": "https://other.example",
            "a lookalike of Sentry": "https://evil.ingest.de.sentry.io.example",
            "a lookalike of Google": "https://www.google-analytics.com.example",
            "Sentry in another region": "https://o4500000000.ingest.us.sentry.io",
            "a Sentry host with a path": "https://o4500000000.ingest.de.sentry.io/x",
            "a Google subdomain": "https://stats.google-analytics.com",
        }
        for name, other in cases.items():
            with self.subTest(name):
                self.write_policy(f"{self.api.url} {known} {other}")
                code, text = self.gate()
                self.assertEqual(2, code, text)
                self.assertNotIn("example", text)
        self.assertEqual([], self.api.requests)

    def test_the_known_hosts_without_an_api_fail(self):
        for known in ("https://www.google-analytics.com", "https://o4500000000.ingest.de.sentry.io",
                      "https://www.google-analytics.com https://region1.google-analytics.com "
                      "https://o4500000000.ingest.de.sentry.io"):
            with self.subTest(known):
                self.write_policy(known)
                code, text = self.gate()
                self.assertEqual(2, code, text)
        self.assertEqual([], self.api.requests)

    def test_the_served_page_policy_with_the_token_only_for_the_site(self):
        site = self.serve(FakeHttp())
        site.answer("GET", "/", (200, (self.dist / "index.html").read_text(encoding="utf-8"), {}))
        self.health((200, {"ok": True, "version": "0.25.0"}, {}))
        code, text = self.run_main(["api-version", "--contract", str(self.contract), "--site", site.url], dict(ACCESS))
        self.assertEqual(0, code, text)
        self.assertEqual(ACCESS_HEADERS["cf-access-client-id"], site.requests[0]["headers"]["cf-access-client-id"])
        for request in self.api.requests:
            self.assertNotIn("cf-access-client-id", request["headers"])
            self.assertNotIn("cf-access-client-secret", request["headers"])

    def test_the_repository_contract_names_a_minimum(self):
        root = Path(__file__).resolve().parents[2]
        self.assertIsNotNone(verify.minimum_version(root / "docs/openapi.json", "contract"))


if __name__ == "__main__":
    unittest.main()
