# SPDX-License-Identifier: MPL-2.0

"""Exercise the release helper and CI decisions in a disposable repository."""

import contextlib
import io
import json
import os
from pathlib import Path
import runpy
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

import weekly_release as release


SCOPE = Path(__file__).with_name("validation-scope.py").resolve()


class ReleaseFlowTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.addCleanup(os.chdir, Path.cwd())
        os.chdir(self.root)
        self.enterContext(patch.dict(os.environ, {
            "GIT_CONFIG_GLOBAL": os.devnull, "GIT_CONFIG_NOSYSTEM": "1", "PYTHONDONTWRITEBYTECODE": "1",
            "GIT_AUTHOR_NAME": "Fixture", "GIT_COMMITTER_NAME": "Fixture",
            "GIT_AUTHOR_EMAIL": "fixture@example.invalid", "GIT_COMMITTER_EMAIL": "fixture@example.invalid",
        }))
        self.git("init", "--bare", "--initial-branch=master", "origin.git")
        self.git("init", "--initial-branch=master", "client")
        os.chdir(self.root / "client")
        self.git("remote", "add", "origin", str(self.root / "origin.git"))
        self.version = Path("version.xcconfig")
        self.log = Path("CHANGELOG.md")
        self.version.write_text("MARKETING_VERSION = 1.0.0\nCURRENT_PROJECT_VERSION = 10\n")
        Path("README.md").write_text(f"[1.0.0](https://github.com/{release.REPO}/releases/tag/app-v1.0.0)\n")
        self.log.write_text("# Notes\n\n## 1.0.0 — 2026-11-01\n\n### Web\n\n- First release.\n")
        self.commit("production")
        self.base = self.git("rev-parse", "HEAD")
        self.git("tag", "app-v1.0.0")
        self.git("push", "--tags", "origin", "master")
        self.calls = []
        # GitHub and the production URL are stubbed. Git operations use the disposable origin.
        self.enterContext(patch.object(release, "check_origin"))
        read = release.output
        write = release.run
        def output(*args):
            return "app-v1.0.0" if args[0] == "gh" else read(*args)
        self.enterContext(patch.object(release, "output", side_effect=output))
        def run(*args):
            if args[0] == "gh":
                self.calls.append(args)
            else:
                write(*args)
        self.enterContext(patch.object(release, "run", side_effect=run))

    @staticmethod
    def git(*args):
        return subprocess.run(["git", *args], capture_output=True, text=True, check=True).stdout.strip()

    def commit(self, message):
        self.git("add", "-A")
        self.git("commit", "-m", message)

    def cli(self, *args):
        with patch.object(sys, "argv", ["weekly_release.py", *args]), contextlib.redirect_stdout(io.StringIO()):
            release.main()

    def scope(self, ref, event, base, previous="success"):
        dest = self.root / "outputs"
        dest.write_text("")
        with patch.dict(os.environ, {"GITHUB_REF": ref, "GITHUB_EVENT_NAME": event, "BASE": base,
                                     "GITHUB_OUTPUT": str(dest), "GITHUB_REPOSITORY": release.REPO}):
            code = runpy.run_path(str(SCOPE))
            response = {"workflow_runs": [{"head_branch": ref.removeprefix("refs/heads/"), "conclusion": previous}]}
            real_run = subprocess.run
            def fake_run(args, **kwargs):
                if args[0] == "gh":
                    return subprocess.CompletedProcess(args, 0, stdout=json.dumps(response).encode())
                return real_run(args, **kwargs)
            with patch.object(subprocess, "run", side_effect=fake_run):
                code["main"]()
        values = dest.read_text().splitlines()
        review = values.pop()
        candidate = ref.startswith(("refs/heads/release/", "refs/heads/hotfix/")) and event == "push"
        expected_review = candidate and "## Unreleased" not in self.log.read_text()
        self.assertEqual(review, f"review={str(expected_review).lower()}")
        return values

    def test_weekly_candidate_and_exact_master_publication(self):
        self.cli("prepare", "1.1.0")
        self.assertIn("--draft", self.calls[-1])
        self.scope("refs/heads/release/1.1.0", "push", self.base)
        self.assertEqual(release.metadata(self.version.read_text()), ("1.1.0", 11))
        with self.assertRaises(SystemExit):
            self.cli("prepare", "1.2.0")
        with self.assertRaises(SystemExit):
            self.cli("candidate", "1.1.0")
        self.log.write_text(self.log.read_text().replace("## Unreleased", "## Unreleased\n\n### Web\n\n- New feature."))
        self.commit("feature")
        self.cli("finalize")
        self.commit("date notes")
        self.cli("candidate", "1.1.0")
        self.git("switch", "master")
        self.git("merge", "--no-ff", "release/1.1.0", "-m", "weekly merge")
        self.assertEqual(self.scope("refs/heads/master", "push", self.base),
                         ["clients=true", "publish=true", "landing=false"])
        manual = self.scope("refs/heads/master", "workflow_dispatch", self.base)
        self.assertEqual(manual, ["clients=true", "publish=false", "landing=false"])
        self.git("tag", "app-v1.1.0", self.base)
        with self.assertRaises(ValueError):
            self.scope("refs/heads/master", "push", self.base)

    def test_hotfix_and_weekly_build_collision(self):
        self.cli("prepare", "1.1.0")
        self.cli("prepare", "1.0.1", "--hotfix")
        self.assertEqual(self.git("rev-parse", "HEAD^"), self.base)
        self.log.write_text(self.log.read_text().replace("## Unreleased", "## Unreleased\n\n### Web\n\n- Urgent fix."))
        self.commit("fix")
        self.cli("finalize")
        self.commit("date notes")
        self.git("switch", "master")
        self.git("merge", "--no-ff", "hotfix/1.0.1", "-m", "hotfix merge")
        self.git("tag", "app-v1.0.1")
        self.git("push", "--tags", "origin", "master")
        self.git("switch", "release/1.1.0")
        self.cli("sync-hotfix")
        self.assertEqual(self.git("diff", "--name-only", "--diff-filter=U"), "")
        self.assertEqual(release.metadata(self.version.read_text()), ("1.1.0", 12))
        self.assertIn("## Unreleased", self.log.read_text())
        self.assertIn("## 1.0.1 — ", self.log.read_text())
        self.assertIn("- Urgent fix.", self.log.read_text())
        self.assertTrue(Path(".git/MERGE_HEAD").exists())

    def test_change_selection(self):
        Path("AGENTS.md").write_text("Docs\n")
        self.commit("instructions")
        branch = "refs/heads/release/1.1.0"
        self.assertEqual(self.scope(branch, "push", self.base), ["clients=false", "publish=false", "landing=false"])
        self.assertEqual(self.scope(branch, "push", self.base, "failure"),
                         ["clients=true", "publish=false", "landing=false"])
        self.assertEqual(self.scope("refs/pull/1/merge", "pull_request", self.base),
                         ["clients=false", "publish=false", "landing=false"])
        self.assertEqual(self.scope("refs/heads/hotfix/1.0.1", "push", self.base),
                         ["clients=true", "publish=false", "landing=false"])
        self.assertEqual(self.scope("refs/heads/master", "push", self.base),
                         ["clients=true", "publish=false", "landing=false"])
        Path("landing").mkdir()
        Path("landing/index.html").write_text("fixture")
        self.commit("site")
        self.assertEqual(self.scope("refs/heads/master", "push", self.base),
                         ["clients=true", "publish=false", "landing=true"])
        Path("build.gradle.kts").touch()
        self.commit("build logic")
        self.assertEqual(self.scope(branch, "push", self.base), ["clients=true", "publish=false", "landing=false"])


if __name__ == "__main__":
    unittest.main()
