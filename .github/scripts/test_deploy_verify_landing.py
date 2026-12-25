# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Exercise the landing site check against a local fake of GitHub Pages."""

from pathlib import Path
import subprocess
import sys
import unittest
from unittest.mock import patch

import verify_landing_deploy as landing
import verify_web_deploy as web
from web_deploy_test_support import FakeHttp, MalformedHttp, WebDeployTestCase


SCRIPT = Path(__file__).with_name("verify_landing_deploy.py")
HOME = """<!DOCTYPE html>
<html lang="en">
<head>
  <title>Braindance: find what to play next</title>
  <link rel="canonical" href="https://landing-private.example/">
</head>
<body><a href="mailto:hello@example.com">hello@example.com</a></body>
</html>
"""
CHECKS = ["home", "robots-txt", "sitemap", "assetlinks", "not-found"]


class FakeGitHubPages:
    """Serves a site directory: / is index.html, other files by path, and 404 for the rest."""

    def __init__(self, site):
        self.site = Path(site)
        self.http = FakeHttp(self.answer)

    @property
    def url(self):
        return self.http.url

    def answer(self, request):
        path = request["path"].split("?", 1)[0]
        name = "index.html" if path == "/" else path.lstrip("/")
        full = (self.site / name).resolve()
        if full.is_file() and self.site.resolve() in full.parents:
            return 200, full.read_bytes(), {}
        return 404, (self.site / "404.html").read_bytes(), {"Content-Type": "text/html"}

    def close(self):
        self.http.close()


class LandingTest(WebDeployTestCase):
    module = landing

    def patched_modules(self):
        return [web]

    def setUp(self):
        super().setUp()
        self.site = self.temp / "landing"
        (self.site / ".well-known").mkdir(parents=True)
        (self.site / "index.html").write_text(HOME, encoding="utf-8")
        (self.site / "404.html").write_text("<title>Not found</title>", encoding="utf-8")
        (self.site / "robots.txt").write_text("User-agent: *\nAllow: /\n", encoding="utf-8")
        (self.site / "sitemap.xml").write_text("<urlset></urlset>\n", encoding="utf-8")
        (self.site / ".well-known/assetlinks.json").write_text("[]\n", encoding="utf-8")
        self.pages = self.serve(FakeGitHubPages(self.site))

    def private_values(self):
        return super().private_values() + ["landing-private.example"]

    def verify(self, *extra, url=None):
        return self.run_main(["--base-url", url or f"{self.pages.url}/", "--site", str(self.site), *extra])

    def test_the_deployed_site_passes(self):
        code, text = self.verify()
        self.assertEqual(0, code, text)
        for check in CHECKS:
            self.assertIn(f"PASS {check}:", text)
        self.assertEqual({"failed": ""}, self.outputs())
        self.assertEqual({"GET"}, {r["method"] for r in self.pages.http.requests})
        self.assertEqual([], self.clock.waits)

    def test_a_stale_page_is_asked_again_until_fresh(self):
        old = (200, HOME.replace("find what to play next", "an older title"), {})
        self.pages.http.answer("GET", "/", old, old, (200, HOME, {}))
        code, text = self.verify()
        self.assertEqual(0, code, text)
        self.assertEqual([30, 30], self.clock.waits)
        self.assertEqual(3, self.pages.http.paths().count("/"))
        self.assertEqual(1, self.pages.http.paths().count("/sitemap.xml"), "a passed check is not asked again")

    def test_a_changed_file_fails_after_eleven_minutes(self):
        self.pages.http.answer("GET", "/sitemap.xml", (200, "<urlset><url/></urlset>\n", {}))
        code, text = self.verify()
        self.assertEqual(1, code)
        self.assertIn("FAIL sitemap: /sitemap.xml differs from sitemap.xml", text)
        self.assertEqual({"failed": "sitemap"}, self.outputs())
        self.assertEqual(660, sum(self.clock.waits))
        self.assertEqual(22, self.pages.http.paths().count("/sitemap.xml"), "once at the start and after each wait")

    def test_an_unused_address_must_answer_404(self):
        original = self.pages.http.handler
        self.pages.http.handler = lambda request: (
            (200, HOME, {}) if request["path"].startswith("/deploy-check-") else original(request))
        code, text = self.verify("--deadline", "60")
        self.assertEqual(1, code)
        self.assertIn("FAIL not-found: an unused address answered HTTP 200", text)
        self.assertEqual({"failed": "not-found"}, self.outputs())

    def test_a_missing_file_fails(self):
        self.pages.http.answer("GET", "/.well-known/assetlinks.json", (404, "gone", {}))
        code, text = self.verify("--deadline", "60")
        self.assertEqual(1, code)
        self.assertIn("FAIL assetlinks: /.well-known/assetlinks.json answered HTTP 404", text)

    def test_title_mode_accepts_a_rewritten_page_and_nothing_else(self):
        rewritten = HOME.replace('<a href="mailto:hello@example.com">hello@example.com</a>',
                                 '<a href="/cdn-cgi/l/email-protection#abc">[email protected]</a>')
        self.pages.http.answer("GET", "/", (200, rewritten, {}))
        code, text = self.verify("--deadline", "60")
        self.assertEqual(1, code, "exact mode refuses the rewritten page")
        self.output.write_text("", encoding="utf-8")
        code, text = self.verify("--html", "title")
        self.assertEqual(0, code, text)
        self.pages.http.answer("GET", "/", (200, rewritten.replace("landing-private.example/", "elsewhere/"), {}))
        code, text = self.verify("--html", "title", "--deadline", "60")
        self.assertEqual(1, code)
        self.assertIn("FAIL home: the title or canonical link differs from the site's", text)

    def test_a_silent_site_fails_by_id(self):
        self.pages.http.hold = True
        with patch.object(landing, "REQUEST_TIMEOUT_SECONDS", 0.1):
            code, text = self.verify("--deadline", "30")
        self.assertEqual(1, code)
        self.assertEqual(CHECKS, self.outputs()["failed"].split(","))
        self.assertIn("FAIL home: no answer", text)

    def test_malformed_answers_fail_by_id_without_a_traceback(self):
        for kind in ("status", "chunked", "header"):
            with self.subTest(kind):
                fake = self.serve(MalformedHttp(kind))
                code, text = self.verify("--deadline", "60", url=fake.url)
                self.assertEqual(1, code)
                self.assertEqual(CHECKS, self.outputs()["failed"].split(","))
                self.assertEqual(10, fake.requests, "two rounds of five checks within the minute")
                self.output.write_text("", encoding="utf-8")

    def test_malformed_answer_through_the_entry_point(self):
        fake = self.serve(MalformedHttp("status"))
        result = subprocess.run(
            [sys.executable, "-B", str(SCRIPT), "--base-url", fake.url, "--site", str(self.site), "--deadline", "0.5",
             "--delay", "1"],
            capture_output=True, text=True, check=False,
            env={"PATH": "/usr/bin:/bin", "GITHUB_OUTPUT": str(self.output)},
        )
        self.assertEqual(1, result.returncode, result.stderr)
        self.assertEqual("", result.stderr)
        self.assert_private(result.stdout)
        self.assertEqual(CHECKS, self.outputs()["failed"].split(","))

    def test_wrong_usage_names_no_value(self):
        cases = [
            ["--base-url", "http://landing-private.example/", "--site", str(self.site)],
            ["--base-url", self.pages.url, "--site", str(self.temp / "nowhere")],
            ["--base-url", self.pages.url, "--site", str(self.site), "--html", "loose"],
            ["--site", str(self.site)],
        ]
        for argv in cases:
            code, text = self.run_main(argv)
            self.assertEqual(2, code, argv)
        self.assertEqual([], self.pages.http.requests)

    def test_the_repository_site_has_the_compared_files(self):
        root = Path(__file__).resolve().parents[2] / "landing"
        for _, name in landing.FILES.values():
            self.assertTrue((root / name).is_file(), name)


if __name__ == "__main__":
    unittest.main()
