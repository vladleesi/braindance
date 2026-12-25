#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Select validation jobs. Only known non-build inputs may skip client builds."""

import json
import os
from pathlib import Path
import re
import subprocess

from weekly_release import VERSION, metadata, numbers, verify


def git(*args):
    return subprocess.check_output(["git", *args])


def prose_only(path):
    return (
        path.startswith(b"docs/") and path.endswith(b".md")
        or path in {b"README.md", b"CONTRIBUTING.md", b"CHANGELOG.md", b"AGENTS.md", b"CODE_OF_CONDUCT.md"}
    )


def main():
    ref = os.environ["GITHUB_REF"]
    base = os.environ.get("BASE", "")
    known_base = bool(re.fullmatch("[0-9a-f]{40}", base)) and base != "0" * 40
    full = ref == "refs/heads/master" or ref.startswith("refs/heads/hotfix/") or not known_base
    skip_codeql = False
    if not full:
        # The PR checkout is the test merge commit. Include both sides of renames.
        paths = git("diff", "--no-renames", "--name-only", "-z", base, "HEAD").split(b"\0")[:-1]
        full = any(not (prose_only(path) or path.startswith((b"landing/", b"docs/agent-guidance/")))
                   for path in paths)
    if not full and os.environ["GITHUB_EVENT_NAME"] == "push":
        # A docs push cannot turn a failed or cancelled client build green.
        repo = os.environ["GITHUB_REPOSITORY"]
        endpoint = f"repos/{repo}/actions/workflows/build-test-push.yml/runs?event=push&head_sha={base}&per_page=100"
        result = subprocess.run(["gh", "api", endpoint], capture_output=True)
        runs = json.loads(result.stdout)["workflow_runs"] if result.returncode == 0 else []
        full = not any(run["head_branch"] == ref.removeprefix("refs/heads/") and run["conclusion"] == "success"
                       for run in runs)
        skip_codeql = (not full and ref.startswith("refs/heads/release/") and bool(paths)
                       and all(prose_only(path) for path in paths))
    landing = ref == "refs/heads/master" and os.environ["GITHUB_EVENT_NAME"] == "workflow_dispatch" and (
        os.environ.get("DEPLOY_LANDING") == "true")
    publish = False
    if ref == "refs/heads/master" and os.environ["GITHUB_EVENT_NAME"] == "push" and known_base:
        landing = bool(git("diff", "--name-only", "-z", base, "HEAD", "--", "landing/"))
        old = git("show", f"{base}:version.xcconfig")
        new = Path("version.xcconfig").read_bytes()
        if old != new:
            previous, old_build = metadata(old.decode())
            current, new_build = metadata(new.decode())
            if numbers(current) <= numbers(previous) or new_build <= old_build:
                raise ValueError("Release version and build number must advance")
            verify(current)
            tag = "app-v" + current
            if git("tag", "--list", tag).strip() and git("rev-parse", f"{tag}^{{commit}}") != git("rev-parse", "HEAD"):
                raise ValueError("Release tag already belongs to another revision")
            publish = True
    candidate = os.environ["GITHUB_EVENT_NAME"] == "push" and bool(
        re.fullmatch(r"refs/heads/(?:release|hotfix)/" + VERSION, ref, re.ASCII)
    )
    first = re.search(r"^## (.+)$", Path("CHANGELOG.md").read_text(), re.M) if candidate else None
    review = candidate and (not first or first[1] != "Unreleased")
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        print(f"clients={str(full).lower()}", f"publish={str(publish).lower()}", f"landing={str(landing).lower()}",
              f"skip_codeql={str(skip_codeql).lower()}", f"review={str(review).lower()}", sep="\n", file=output)


if __name__ == "__main__":
    main()
