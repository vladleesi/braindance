# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""[D3] Exercise the Pages rollback against a local fake of the Cloudflare API and of the live site."""

import json
import os
from pathlib import Path
import stat
import subprocess
import sys
import unittest
from unittest.mock import patch

import pages_rollback as rollback
import verify_web_deploy as web
from web_deploy_test_support import (
    COMMIT, OLD_COMMIT, FakeHttp, FakePages, MalformedHttp, WebDeployTestCase, write_dist,
)


SCRIPT = Path(__file__).with_name("pages_rollback.py")
TOKEN = "cf-token-private-value_0123456789"
ACCOUNT = "0123456789abcdef0123456789abcdef"
PROJECT = "project-private-name"
LIVE_ID = "11111111-2222-4333-8444-555555555555"
OLDER_ID = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"
PREVIEW_ID = "99999999-8888-4777-8666-555555555555"
NEW_ID = "12121212-3434-4565-8787-909090909090"
ENV = {"CLOUDFLARE_API_TOKEN": TOKEN, "CLOUDFLARE_ACCOUNT_ID": ACCOUNT}
LIST_PATH = f"/client/v4/accounts/{ACCOUNT}/pages/projects/{PROJECT}/deployments"


def deployment(identifier, commit, created, environment="production", stage=("deploy", "success")):
    return {"id": identifier, "environment": environment, "created_on": created,
            "latest_stage": {"name": stage[0], "status": stage[1]},
            "deployment_trigger": {"type": "ad_hoc", "metadata": {"branch": "master", "commit_hash": commit}}}


class FakeCloudflare:
    """The two Pages API calls: the deployment list (paged) and the rollback. Anything without the token gets 403."""

    def __init__(self, deployments, on_rollback=None):
        self.deployments, self.on_rollback = deployments, on_rollback
        self.rollback_status = 200
        self.list_status = 200
        self.http = FakeHttp(self.answer)

    @property
    def url(self):
        return self.http.url

    def answer(self, request):
        if request["headers"].get("authorization") != f"Bearer {TOKEN}":
            return 403, {"success": False, "errors": [{"code": 10000}]}, {}
        path, _, query = request["path"].partition("?")
        if request["method"] == "GET" and path == LIST_PATH:
            if self.list_status != 200:
                return self.list_status, {"success": False}, {}
            params = dict(part.split("=") for part in query.split("&"))
            page, per = int(params["page"]), int(params["per_page"])
            # Every entry, whatever `env` asks for, so the script's own production filter is what the tests prove.
            shown = list(self.deployments)
            items = shown[(page - 1) * per:page * per]
            pages = max(1, -(-len(shown) // per))
            return 200, {"success": True, "result": items,
                         "result_info": {"page": page, "per_page": per, "total_pages": pages}}, {}
        if request["method"] == "POST" and path.startswith(f"{LIST_PATH}/") and path.endswith("/rollback"):
            if self.rollback_status == 200 and self.on_rollback:
                self.on_rollback(path.split("/")[-2])
            return self.rollback_status, {"success": self.rollback_status == 200, "result": {}}, {}
        return 404, {"success": False}, {}

    def posts(self):
        return [r["path"] for r in self.http.requests if r["method"] == "POST"]

    def close(self):
        self.http.close()


class PagesRollbackTest(WebDeployTestCase):
    module = rollback

    def patched_modules(self):
        return [web]

    def setUp(self):
        super().setUp()
        self.live_dist = write_dist(self.temp / "live", entry="/assets/index-OlDeNtRy.js", entry_body=b"old();\n")
        self.new_dist = write_dist(self.temp / "new", entry="/assets/index-NeWeNtRy.js", entry_body=b"new();\n")
        self.site = self.serve(FakePages(self.live_dist, {"environment": "production", "commit": OLD_COMMIT}))
        self.cloudflare = self.serve(FakeCloudflare([
            deployment(PREVIEW_ID, OLD_COMMIT, "2026-12-08T10:00:00Z", environment="preview"),
            deployment(LIVE_ID, OLD_COMMIT, "2026-12-08T09:00:00Z"),
            deployment(OLDER_ID, OLD_COMMIT, "2026-12-01T09:00:00Z"),
            deployment("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb", OLD_COMMIT, "2026-12-08T11:00:00Z",
                       stage=("deploy", "failure")),
            deployment("cccccccc-cccc-4ccc-8ccc-cccccccccccc", "f" * 40, "2026-12-09T09:00:00Z"),
        ]))
        self.record_file = self.runner / "pages-previous.json"

    def private_values(self):
        return super().private_values() + [TOKEN, ACCOUNT, PROJECT, LIVE_ID, OLDER_ID, PREVIEW_ID, NEW_ID]

    def record(self, env=ENV, commit=COMMIT):
        code, text = self.run_main(["record", "--base-url", self.site.url, "--dist", str(self.new_dist),
                                    "--expect-commit", commit, "--project", PROJECT, "--out", str(self.record_file),
                                    "--api-base", self.cloudflare.url], dict(env))
        self.assertEqual(0, code, text)
        return text

    def saved(self):
        return json.loads(self.record_file.read_text(encoding="utf-8"))

    def roll_back(self, failed, env=ENV):
        return self.run_main(["rollback", "--record", str(self.record_file), "--failed", failed, "--project", PROJECT,
                              "--api-base", self.cloudflare.url], dict(env))

    # --- record ---

    def test_record_finds_the_newest_successful_production_deployment_of_the_live_commit(self):
        text = self.record()
        self.assertIn("Recorded the live deployment.", text)
        record = self.saved()
        self.assertEqual("recorded", record["state"])
        self.assertEqual(LIVE_ID, record["target"])
        self.assertEqual(OLD_COMMIT, record["live"]["commit"])
        self.assertEqual("/assets/index-OlDeNtRy.js", record["live"]["entry"])
        self.assertEqual([], record["baseline_failed"])
        self.assertEqual(0o600, stat.S_IMODE(os.stat(self.record_file).st_mode))
        self.assertNotIn(TOKEN, self.record_file.read_text(encoding="utf-8"))
        self.assertNotIn(ACCOUNT, self.record_file.read_text(encoding="utf-8"))
        lists = [r for r in self.cloudflare.http.requests if r["method"] == "GET"]
        self.assertEqual(1, len(lists))
        self.assertIn("env=production", lists[0]["path"])
        self.assertEqual([], self.cloudflare.posts())
        for request in self.site.http.requests:
            self.assertNotIn("authorization", request["headers"], "the token goes only to the Cloudflare API")
            self.assertEqual("GET", request["method"])

    def test_a_preview_is_never_a_target(self):
        self.cloudflare.deployments = [
            deployment(PREVIEW_ID, OLD_COMMIT, "2026-12-08T10:00:00Z", environment="preview"),
            {**deployment(NEW_ID, OLD_COMMIT, "2026-12-08T10:00:00Z"), "environment": None},
        ]
        self.record()
        self.assertEqual("no-earlier-production-deployment", self.saved()["state"])
        self.assertNotIn("target", self.saved())

    def test_no_earlier_production_deployment(self):
        self.cloudflare.deployments = []
        self.record()
        self.assertEqual("no-earlier-production-deployment", self.saved()["state"])

    def test_a_target_on_a_later_page(self):
        filler = [deployment(f"{i:08x}-0000-4000-8000-000000000000", "e" * 40, "2026-12-09T00:00:00Z")
                  for i in range(25)]
        self.cloudflare.deployments = filler + [deployment(LIVE_ID, OLD_COMMIT, "2026-12-08T09:00:00Z")]
        self.record()
        self.assertEqual(LIVE_ID, self.saved()["target"])
        self.cloudflare.http.requests.clear()
        self.cloudflare.deployments = filler * 4 + [deployment(LIVE_ID, OLD_COMMIT, "2026-12-08T09:00:00Z")]
        self.record()
        self.assertEqual("no-earlier-production-deployment", self.saved()["state"])
        self.assertEqual(3, len(self.cloudflare.http.requests), "at most three pages")

    def test_a_live_site_without_build_info_is_unidentified(self):
        self.site.build_info = None
        self.record()
        self.assertEqual({"state": "previous-unidentified", "baseline_failed": []}, self.saved())
        self.assertEqual([], self.cloudflare.http.requests)

    def test_a_rerun_of_the_live_commit_is_the_same_deployment(self):
        self.record(commit=OLD_COMMIT)
        self.assertEqual("same-deployment", self.saved()["state"])
        self.assertEqual([], self.cloudflare.http.requests)

    def test_an_api_refusal_is_recorded(self):
        for env, status in ((ENV, 403), ({**ENV, "CLOUDFLARE_API_TOKEN": "other-token-value-0123456789"}, 200)):
            self.cloudflare.list_status = status
            self.record(env)
            self.assertEqual("deployments-unreadable", self.saved()["state"])
        self.record({})
        self.assertEqual("cloudflare-unconfigured", self.saved()["state"])

    def test_record_keeps_failures_that_exist_before_the_deployment(self):
        self.site.override = {"/_headers": (200, "/*\n", {})}
        text = self.record()
        self.assertIn("baseline FAIL private-files", text)
        self.assertEqual(["private-files"], self.saved()["baseline_failed"])
        once = self.site.http.paths().count("/_headers")
        self.assertEqual(1, once, "one attempt per check before the deployment")
        self.assertEqual([], self.clock.waits)

    def test_record_never_fails_the_job(self):
        for kind in ("status", "chunked", "header"):
            with self.subTest(kind):
                fake = self.serve(MalformedHttp(kind))
                code, text = self.run_main(["record", "--base-url", fake.url, "--dist", str(self.new_dist),
                                            "--expect-commit", COMMIT, "--project", PROJECT, "--out",
                                            str(self.record_file), "--api-base", self.cloudflare.url], dict(ENV))
                self.assertEqual(0, code)
                self.assertEqual("previous-unidentified", self.saved()["state"])
        malformed_api = self.serve(MalformedHttp("chunked"))
        code, text = self.run_main(["record", "--base-url", self.site.url, "--dist", str(self.new_dist),
                                    "--expect-commit", COMMIT, "--project", PROJECT, "--out", str(self.record_file),
                                    "--api-base", malformed_api.url], dict(ENV))
        self.assertEqual(0, code)
        self.assertEqual("deployments-unreadable", self.saved()["state"])
        with patch.object(rollback, "live_deployment", side_effect=RuntimeError("boom")):
            text = self.record()
        self.assertIn("Nothing to roll back to: record-failed.", text)
        self.assertEqual("record-failed", self.saved()["state"])
        for argv in (["record", "--base-url", "http://site-private.example", "--dist", str(self.new_dist),
                      "--expect-commit", COMMIT, "--project", PROJECT, "--out", str(self.record_file)],
                     ["record", "--project", PROJECT]):
            code, text = self.run_main(argv, dict(ENV))
            self.assertEqual(0, code, argv)
            self.assertNotIn("site-private", text)

    # --- rollback ---

    def test_a_regression_is_rolled_back_once(self):
        self.record()
        code, text = self.roll_back("build-info,shell")
        self.assertEqual(0, code, text)
        self.assertIn("Rolled back: the previous production deployment is live again.", text)
        self.assertEqual({"outcome": "rolled-back"}, self.outputs())
        self.assertEqual([f"{LIST_PATH}/{LIVE_ID}/rollback"], self.cloudflare.posts())
        post = [r for r in self.cloudflare.http.requests if r["method"] == "POST"][0]
        self.assertEqual("0", post["headers"].get("content-length"))
        self.assertTrue(self.saved()["rolled_back"])
        self.output.write_text("", encoding="utf-8")
        code, text = self.roll_back("build-info,shell")
        self.assertEqual(0, code)
        self.assertEqual({"outcome": "skipped:already-rolled-back"}, self.outputs())
        self.assertEqual(1, len(self.cloudflare.posts()), "never a second rollback")

    def test_declines(self):
        cases = [
            (None, "build-info", "previous-unknown"),
            ({"state": "previous-unidentified", "baseline_failed": []}, "build-info", "previous-unidentified"),
            ({"state": "same-deployment", "baseline_failed": []}, "build-info", "same-deployment"),
            ({"state": "no-earlier-production-deployment", "baseline_failed": []}, "build-info",
             "no-earlier-production-deployment"),
            ({"state": "record-failed"}, "build-info", "record-failed"),
            ({"state": "<@everyone>"}, "build-info", "previous-unknown"),
            ({"state": "recorded", "target": "not-an-id", "baseline_failed": []}, "build-info", "previous-unknown"),
            ({"state": "recorded", "target": PREVIEW_ID}, "build-info", "previous-unknown"),
            ({"state": "recorded", "target": LIVE_ID, "baseline_failed": []}, "", "no-failed-checks"),
            ({"state": "recorded", "target": LIVE_ID, "baseline_failed": ["robots", "pages"]}, "pages,robots",
             "not-a-regression"),
        ]
        for record, failed, reason in cases:
            with self.subTest(reason):
                if record is None:
                    self.record_file.unlink(missing_ok=True)
                else:
                    self.record_file.write_text(json.dumps(record), encoding="utf-8")
                self.output.write_text("", encoding="utf-8")
                code, text = self.roll_back(failed)
                self.assertEqual(0, code, text)
                self.assertIn(f"Not rolled back: {reason}.", text)
                self.assertEqual({"outcome": f"skipped:{reason}"}, self.outputs())
        self.assertEqual([], self.cloudflare.http.requests)

    def test_a_new_failure_next_to_an_old_one_is_a_regression(self):
        self.record_file.write_text(json.dumps({"state": "recorded", "target": LIVE_ID, "baseline_failed": ["robots"],
                                                "live": {}}), encoding="utf-8")
        code, text = self.roll_back("robots,entry-asset")
        self.assertEqual(0, code, text)
        self.assertEqual({"outcome": "rolled-back"}, self.outputs())

    def test_a_refused_rollback_fails(self):
        self.record()
        for status in (500, 403):
            self.cloudflare.rollback_status = status
            self.saved_record = self.saved()
            self.saved_record.pop("rolled_back", None)
            self.record_file.write_text(json.dumps(self.saved_record), encoding="utf-8")
            self.output.write_text("", encoding="utf-8")
            code, text = self.roll_back("build-info")
            self.assertEqual(1, code)
            self.assertIn("::error::The rollback failed", text)
            self.assertEqual({"outcome": "failed"}, self.outputs())

    def test_a_malformed_rollback_answer_fails_without_a_traceback(self):
        self.record()
        for kind in ("status", "chunked", "header"):
            with self.subTest(kind):
                fake = self.serve(MalformedHttp(kind))
                record = self.saved()
                record.pop("rolled_back", None)
                self.record_file.write_text(json.dumps(record), encoding="utf-8")
                self.output.write_text("", encoding="utf-8")
                code, text = self.run_main(["rollback", "--record", str(self.record_file), "--failed", "shell",
                                            "--project", PROJECT, "--api-base", fake.url], dict(ENV))
                self.assertEqual(1, code)
                self.assertEqual({"outcome": "failed"}, self.outputs())

    def test_wrong_usage_reports_a_failed_rollback(self):
        self.record()
        for argv, env in ((["rollback", "--record", str(self.record_file), "--project", "Bad Name!"], ENV),
                          (["rollback", "--record", str(self.record_file)], ENV),
                          (["rollback", "--record", str(self.record_file), "--failed", "shell", "--project", PROJECT,
                            "--api-base", self.cloudflare.url], {})):
            self.output.write_text("", encoding="utf-8")
            code, text = self.run_main(argv, dict(env))
            self.assertEqual(2, code, argv)
            self.assertEqual({"outcome": "failed"}, self.outputs())
        self.assertEqual([], self.cloudflare.posts())

    def test_deploy_fail_roll_back_and_verify(self):
        """The workflow's order: record, deploy, a failing verification, the rollback, then the check after it."""
        self.cloudflare.on_rollback = lambda target: setattr(self.site, "dist", self.live_dist) or setattr(
            self.site, "build_info", {"commit": OLD_COMMIT})
        self.record()
        # The new deployment goes live, broken: its entry module is missing.
        self.site.dist, self.site.build_info = self.new_dist, {"commit": COMMIT}
        self.site.override = {"/assets/index-NeWeNtRy.js": (404, "missing", {})}
        code, text = self.verify_new()
        self.assertEqual(1, code)
        failed = self.outputs()["failed"]
        self.assertEqual("entry-asset", failed)
        self.site.override = {}
        self.output.write_text("", encoding="utf-8")
        code, text = self.roll_back(failed)
        self.assertEqual(0, code, text)
        self.output.write_text("", encoding="utf-8")
        code, text = self.verify_after()
        self.assertEqual(0, code, text)
        self.assertEqual({"failed": ""}, self.outputs())

    def test_a_wrong_pick_reads_as_still_failing(self):
        """If the target were not what served, the check after the rollback fails rather than reading healthy."""
        self.cloudflare.on_rollback = lambda target: setattr(self.site, "build_info", {"commit": "d" * 40})
        self.record()
        code, text = self.roll_back("shell")
        self.assertEqual(0, code)
        self.output.write_text("", encoding="utf-8")
        code, text = self.verify_after()
        self.assertEqual(1, code)
        self.assertEqual("build-info", self.outputs()["failed"])

    def verify_new(self):
        with patch.object(web, "GENERIC_ATTEMPTS", 1):
            return self.run_web(["site", "--mode", "production", "--base-url", self.site.url, "--dist",
                                 str(self.new_dist), "--expect-commit", COMMIT, "--attempts", "2"])

    def verify_after(self):
        return self.run_web(["site", "--mode", "production", "--base-url", self.site.url, "--after-rollback",
                             str(self.record_file)])

    def run_web(self, argv):
        saved, self.module = self.module, web
        try:
            return self.run_main(argv, {})
        finally:
            self.module = saved

    def test_entry_point(self):
        result = subprocess.run(
            [sys.executable, "-B", str(SCRIPT), "rollback", "--record", str(self.temp / "missing.json"), "--failed",
             "shell", "--project", PROJECT],
            capture_output=True, text=True, check=False,
            env={"PATH": "/usr/bin:/bin", "GITHUB_OUTPUT": str(self.output)},
        )
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("Not rolled back: previous-unknown.", result.stdout)
        self.assertEqual({"outcome": "skipped:previous-unknown"}, self.outputs())


if __name__ == "__main__":
    unittest.main()
