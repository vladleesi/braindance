# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Local fakes for the web deployment script tests: HTTP servers on 127.0.0.1, a Cloudflare Pages site built from a
temporary distribution, and a clock that moves only when a script waits. Nothing here reaches the network."""

import contextlib
import hashlib
import http.server
import io
import json
import os
from pathlib import Path
import socketserver
import tempfile
import threading
import unittest
from unittest.mock import patch


COMMIT = "1a2b3c4d5e6f7a8b9c0d1e2f3a4b5c6d7e8f9a0b"
OLD_COMMIT = "0f1e2d3c4b5a69788796a5b4c3d2e1f00f1e2d3c"
ACCESS = {"ACCESS_ID": "access-id-private.access", "ACCESS_SECRET": "access-secret-private-value"}
ACCESS_HEADERS = {"cf-access-client-id": ACCESS["ACCESS_ID"], "cf-access-client-secret": ACCESS["ACCESS_SECRET"]}
API_ORIGIN_NAME = "api-origin-private.example"


class QuietServer(http.server.ThreadingHTTPServer):
    """Prints nothing, and joins its request threads on close: a client that gave up leaves no stray traceback."""

    daemon_threads = False
    block_on_close = True

    def handle_error(self, request, client_address):
        pass


class FakeHttp:
    """Answers each request from `handler(request)` unless (method, path) has a queue of answers (the last repeats).

    With `hold` set, a request is recorded and then waits until the test ends, and gets no answer at all, so a handler
    never writes to a client that already gave up. `close` releases held requests and joins every thread.
    """

    def __init__(self, handler=None):
        self.routes, self.requests, self.hold, self.release = {}, [], False, threading.Event()
        self.handler = handler or (lambda request: (404, "not here", {}))
        self.closed = False
        fake = self

        class Handler(http.server.BaseHTTPRequestHandler):
            def log_message(self, *args):
                pass

            def handle_any(self):
                length = int(self.headers.get("Content-Length") or 0)
                body = self.rfile.read(length) if length else b""
                path = self.path.split("?", 1)[0]
                fake.requests.append({"method": self.command, "path": self.path, "body": body,
                                      "headers": {k.lower(): v for k, v in self.headers.items()}})
                if fake.hold:
                    fake.release.wait()
                    self.close_connection = True
                    return
                queue = fake.routes.get((self.command, path))
                if queue:
                    status, payload, headers = queue.pop(0) if len(queue) > 1 else queue[0]
                else:
                    status, payload, headers = fake.handler(fake.requests[-1])
                data = payload if isinstance(payload, bytes) else (
                    payload.encode() if isinstance(payload, str) else json.dumps(payload).encode())
                self.send_response(status)
                for name, value in headers.items():
                    self.send_header(name, value)
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                if self.command != "HEAD":
                    self.wfile.write(data)

            do_GET = do_POST = do_HEAD = do_PUT = do_DELETE = handle_any

        self.server = QuietServer(("127.0.0.1", 0), Handler)
        self.thread = threading.Thread(target=self.server.serve_forever, kwargs={"poll_interval": 0.05})
        self.thread.start()

    @property
    def url(self):
        return f"http://127.0.0.1:{self.server.server_port}"

    def answer(self, method, path, *responses):
        self.routes[(method, path)] = list(responses)

    def paths(self, method=None):
        return [r["path"].split("?", 1)[0] for r in self.requests if method in (None, r["method"])]

    def close(self):
        if self.closed:
            return
        self.closed = True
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


# Answers that `http.client` cannot parse: a status line that is not HTTP, a chunked body cut short, and a header line
# longer than the 65536 bytes `http.client` accepts.
MALFORMED = {
    "status": b"GARBAGE\r\n\r\n",
    "chunked": b"HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nTransfer-Encoding: chunked\r\n\r\n"
               b"40\r\n{\"commit\"",
    "header": b"HTTP/1.1 200 OK\r\nX-Long: " + b"a" * 70000 + b"\r\n\r\n",
}


class MalformedHttp:
    """Reads one request per connection, sends one of the MALFORMED answers, and closes."""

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


class FakeClock:
    """Time that moves only when the script waits, so deadlines are exact and tests never sleep."""

    def __init__(self):
        self.now = 1000.0
        self.waits = []

    def __call__(self):
        return self.now

    def sleep(self, seconds):
        self.waits.append(seconds)
        self.now += seconds


POLICY = ("default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' https://{api} "
          "https://images.igdb.com; connect-src 'self' https://{api}; object-src 'none'; base-uri 'self'")
HEADERS_FILE = """# Response headers for Cloudflare Pages.

/*
  Content-Security-Policy: frame-ancestors 'none'
  X-Frame-Options: DENY
  X-Content-Type-Options: nosniff
  Strict-Transport-Security: max-age=31536000

/assets/*
  Cache-Control: public, max-age=31536000, immutable

https://:project.pages.dev/*
  X-Robots-Tag: noindex
"""
# Staging builds add the noindex header to the one /* rule (webStatic in webApp/build.gradle.kts).
STAGING_HEADERS = HEADERS_FILE.replace("\n/*\n", "\n/*\n  X-Robots-Tag: noindex, nofollow\n", 1)
NOT_FOUND = """<!DOCTYPE html>
<html lang="en">
<head>
    <meta name="robots" content="noindex">
    <title>Page not found | Braindance</title>
    <link rel="stylesheet" href="404.css">
</head>
<body><h1>Page not found</h1></body>
</html>
"""


LEGAL_TITLES = {
    "privacy/index.html": "Privacy Policy | Braindance",
    "privacy/services/index.html": "Services I use | Braindance",
    "terms/index.html": "Terms of Use | Braindance",
}
EMAIL_LOGO_BYTES = b"\x89PNG\r\n\x1a\nthe wordmark on ink\n"


def legal_page(page_title):
    return f"""<!DOCTYPE html>
<html lang="en">
<head>
  <title>{page_title}</title>
  <link rel="stylesheet" href="/legal.css">
</head>
<body><h1>{page_title}</h1></body>
</html>
"""


def shell(entry="/assets/index-AbCdEfGh.js", style="/assets/index-StYlEaBc.css", title="Braindance",
          api=API_ORIGIN_NAME):
    return f"""<!DOCTYPE html>
<html lang="en">
<head>
    <meta http-equiv="Content-Security-Policy" content="{POLICY.format(api=api)}">
    <title>{title}</title>
  <script type="module" crossorigin src="{entry}"></script>
  <link rel="modulepreload" crossorigin href="/assets/kotlin-KoTlInAb.js">
  <link rel="stylesheet" crossorigin href="{style}">
</head>
<body><div id="root"></div></body>
</html>
"""


def write_dist(root, staging=False, entry_body=b"export const app = 1;\n", entry="/assets/index-AbCdEfGh.js",
               api=API_ORIGIN_NAME):
    """A small distribution with the files the checks read, in the shape `webDistribution` builds."""
    root = Path(root)
    (root / "assets").mkdir(parents=True, exist_ok=True)
    (root / ".well-known").mkdir(exist_ok=True)
    (root / "index.html").write_text(shell(entry=entry, api=api), encoding="utf-8")
    (root / "sign-in.html").write_text(shell(entry=entry, title="Sign in | Braindance", api=api), encoding="utf-8")
    (root / "404.html").write_text(NOT_FOUND, encoding="utf-8")
    (root / "_headers").write_text(STAGING_HEADERS if staging else HEADERS_FILE, encoding="utf-8")
    (root / "_worker.js").write_text("export default {};\n", encoding="utf-8")
    (root / ".well-known/assetlinks.json").write_text('[{"relation": ["x"], "target": {"package_name": "a.b"}}]\n',
                                                     encoding="utf-8")
    (root / "robots.txt").write_text("User-agent: *\nDisallow: /\n" if staging else "User-agent: *\nAllow: /\n",
                                     encoding="utf-8")
    for file, page_title in LEGAL_TITLES.items():
        (root / file).parent.mkdir(parents=True, exist_ok=True)
        (root / file).write_text(legal_page(page_title), encoding="utf-8")
    (root / "email").mkdir(exist_ok=True)
    (root / "email/braindance-wordmark.png").write_bytes(EMAIL_LOGO_BYTES)
    (root / entry.lstrip("/")).write_bytes(entry_body)
    (root / "assets/kotlin-KoTlInAb.js").write_bytes(b"kotlin\n")
    (root / "assets/index-StYlEaBc.css").write_bytes(b"body{}\n")
    return root


def header_rules(text):
    rules, current = [], None
    for line in text.splitlines():
        if line.startswith("/"):
            current = (line.strip(), [])
            rules.append(current)
        elif line and not line[0].isspace():
            current = None
        elif current and ":" in line and not line.strip().startswith("#"):
            name, _, value = line.strip().partition(":")
            current[1].append((name.strip(), value.strip()))
    return rules


class FakePages:
    """Serves a distribution the way Cloudflare Pages does, as far as the checks look: pages without their extension,
    a folder's index.html at its address with a slash (and a 308 to it from the address without one), game pages through
    the worker, the 404 page for other addresses, Pages' own files hidden, and `_headers` rules.

    `build_info` is the JSON served at /build-info.json (None for none). With `access`, a request without the service
    token gets Access's redirect. `override` maps a path to an answer, to break one check at a time.
    """

    def __init__(self, dist, build_info, access=False, game_status=200):
        self.dist, self.build_info, self.access, self.game_status = Path(dist), build_info, access, game_status
        self.override = {}
        self.http = FakeHttp(self.answer)

    @property
    def url(self):
        return self.http.url

    def headers_for(self, path):
        # A later rule for the same pattern replaces the earlier one, as Pages served staging's two /* rules.
        found, rules = {}, dict(header_rules((self.dist / "_headers").read_text(encoding="utf-8")))
        for pattern, values in rules.items():
            prefix = pattern[:-1] if pattern.endswith("*") else None
            if pattern == path or (prefix is not None and path.startswith(prefix)):
                for name, value in values:
                    found[name] = f"{found[name]}, {value}" if name in found else value
        return found

    def file(self, path):
        if path in ("/_headers", "/_worker.js", "/_routes.json", "/_redirects"):
            return None
        if path == "/":
            path = "/index.html"
        elif path.endswith("/"):
            path += "index.html"
        for candidate in (path, f"{path}.html"):
            full = (self.dist / candidate.lstrip("/")).resolve()
            if full.is_file() and self.dist.resolve() in full.parents:
                return full
        return None

    def answer(self, request):
        path = request["path"].split("?", 1)[0]
        if self.access and any(request["headers"].get(k) != v for k, v in ACCESS_HEADERS.items()):
            return 302, "", {"Location": "https://team.cloudflareaccess.example/"}
        if path in self.override:
            return self.override[path]
        headers = self.headers_for(path)
        if path == "/build-info.json":
            if self.build_info is None:
                return 404, (self.dist / "404.html").read_bytes(), {**headers, "Content-Type": "text/html"}
            return 200, json.dumps(self.build_info), {**headers, "Content-Type": "application/json"}
        if path.startswith("/games/"):
            if self.game_status == 200:
                return 200, (self.dist / "index.html").read_bytes(), {**headers, "Content-Type": "text/html"}
            body = (self.dist / "404.html").read_text(encoding="utf-8").replace("Page not found", "Game not found")
            return 404, body, {**headers, "Content-Type": "text/html"}
        found = self.file(path)
        if found is None and not path.endswith("/") and self.file(f"{path}/") is not None:
            return 308, "", {**headers, "Location": f"{path}/"}
        if found is None:
            return 404, (self.dist / "404.html").read_bytes(), {**headers, "Content-Type": "text/html"}
        return 200, found.read_bytes(), headers

    def close(self):
        self.http.close()


def sha256(data):
    return hashlib.sha256(data).hexdigest()


class WebDeployTestCase(unittest.TestCase):
    """Temporary RUNNER_TEMP and GITHUB_OUTPUT, no proxy settings, a fake clock, and a captured entry point."""

    module = None  # The script under test, set by each test class.

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.temp = Path(temp.name)
        self.runner = self.temp / "runner"
        self.runner.mkdir()
        self.output = self.temp / "github-output"
        self.output.touch()
        clean = {k: v for k, v in os.environ.items() if k.lower() not in ("http_proxy", "https_proxy", "all_proxy")}
        clean.update({"RUNNER_TEMP": str(self.runner), "GITHUB_OUTPUT": str(self.output),
                      "PYTHONDONTWRITEBYTECODE": "1"})
        self.enterContext(patch.dict(os.environ, clean, clear=True))
        self.clock = FakeClock()
        self.fakes = []
        for module in self.patched_modules():
            self.enterContext(patch.object(module, "sleep", self.clock.sleep))
            self.enterContext(patch.object(module, "clock", self.clock))

    def patched_modules(self):
        return [self.module]

    def serve(self, fake):
        self.fakes.append(fake)
        self.addCleanup(fake.close)
        return fake

    def outputs(self):
        values = {}
        for line in self.output.read_text(encoding="utf-8").splitlines():
            key, _, value = line.partition("=")
            values[key] = value
        return values

    def private_values(self):
        """Values a deployment job holds that output must never carry. The tests add their own."""
        values = [*ACCESS.values(), API_ORIGIN_NAME, "127.0.0.1"]
        for fake in self.fakes:
            values += [fake.url, str(urlport(fake.url))]
        return values

    def run_main(self, argv, env=None):
        out, err = io.StringIO(), io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(err):
            code = self.module.main(argv, env) if env is not None else self.module.main(argv)
        text = out.getvalue() + err.getvalue()
        self.assert_private(text)
        self.assert_private(self.output.read_text(encoding="utf-8"))
        self.assertNotIn("Traceback", text)
        return code, text

    def assert_private(self, text):
        for value in self.private_values():
            self.assertNotIn(value, text)


def urlport(url):
    return int(url.rsplit(":", 1)[1])
