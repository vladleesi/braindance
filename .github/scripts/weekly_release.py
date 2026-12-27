#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Prepare a weekly branch or hotfix and its draft pull request, or date the final release notes."""

import argparse
from datetime import datetime, timezone
from pathlib import Path
import re
import subprocess


REPO = "vladleesi/braindance"
VERSION = r"(?:0|[1-9]\d*)(?:\.(?:0|[1-9]\d*)){2}"


def output(*args):
    return subprocess.check_output(args, text=True).strip()


def run(*args):
    subprocess.run(args, check=True)


def numbers(version):
    if not re.fullmatch(VERSION, version, re.ASCII):
        raise SystemExit(f"Expected MAJOR.MINOR.PATCH, got {version!r}")
    return tuple(map(int, version.split(".")))


def metadata(text):
    # Gradle, Xcode and the publisher must all read the same two values.
    match = re.fullmatch(r"MARKETING_VERSION = (" + VERSION + r")\nCURRENT_PROJECT_VERSION = ([1-9]\d*)\n?",
                         text, re.ASCII)
    if not match:
        raise SystemExit("Expected exactly one shared version and one positive build number in version.xcconfig")
    return match[1], int(match[2])


def notes(text, heading):
    sections = list(re.finditer(r"^## (.+)$", text, re.M))
    if not sections or not re.fullmatch(heading, sections[0][1]):
        raise SystemExit("Missing or unexpected first changelog heading")
    body = text[sections[0].end():sections[1].start() if len(sections) > 1 else None]
    platforms = {"Android", "iOS", "Web", "Android and iOS", "Android and Web", "iOS and Web",
                 "Android, iOS, and Web", "Website and documentation"}
    headings = re.findall(r"^### (.+)$", body, re.M)
    if not platforms.intersection(headings) or not re.search(r"^- \S", body, re.M):
        raise SystemExit("Add the affected platform heading and actual change bullets before finalizing")
    return body.strip()


def verify(version):
    value, _ = metadata(Path("version.xcconfig").read_text())
    if value != version or f"/releases/tag/app-v{version})" not in Path("README.md").read_text():
        raise SystemExit("Branch, shared version, and README release link must agree")
    return notes(Path("CHANGELOG.md").read_text(), re.escape(version) + r" — \d{4}-\d{2}-\d{2}")


def check_origin():
    url = output("git", "remote", "get-url", "--push", "origin").removesuffix(".git")
    if url not in {f"https://github.com/{REPO}", f"git@github.com:{REPO}", f"ssh://git@github.com/{REPO}"}:
        raise SystemExit("Run in the maintainer checkout with the project as origin")


def prepare(version, hotfix):
    numbers(version)
    branch = ("hotfix/" if hotfix else "release/") + version
    check_origin()
    latest = output("gh", "api", "--paginate", f"repos/{REPO}/releases?per_page=100",
                    "--jq", '.[] | select(.draft == false and .prerelease == false) | .tag_name')
    tags = [tag for tag in latest.splitlines() if re.fullmatch("app-v" + VERSION, tag)]
    if not tags:
        raise SystemExit("No published frontend release")
    tag = max(tags, key=lambda name: numbers(name[5:]))
    run("git", "fetch", "--prune", "--tags", "origin")
    weekly = output("git", "for-each-ref", "--format=%(refname:strip=3)", "refs/remotes/origin/release/")
    if not hotfix and weekly:
        raise SystemExit("Finish the active weekly branch first: " + weekly)
    if hotfix and weekly and any(numbers(version) >= numbers(name.split("/")[1]) for name in weekly.splitlines()):
        raise SystemExit("Choose a patch version below the active weekly version")
    urgent = output("git", "for-each-ref", "--format=%(refname:strip=3)", "refs/remotes/origin/hotfix/")
    if urgent and (hotfix or any(numbers(version) <= numbers(name.split("/")[1]) for name in urgent.splitlines())):
        raise SystemExit("Finish the existing hotfix or choose a higher weekly version")
    base = tag if hotfix else "origin/master"
    old, build = metadata(output("git", "show", base + ":version.xcconfig"))
    if metadata(output("git", "show", "origin/master:version.xcconfig"))[0] != tag[5:]:
        raise SystemExit("Complete publication of the current production version before preparing another")
    run("git", "merge-base", "--is-ancestor", tag, "origin/master")
    if numbers(version) <= max(numbers(old), numbers(tag[5:])):
        raise SystemExit("Version must advance beyond production")
    if hotfix and numbers(version) != (*numbers(old)[:2], numbers(old)[2] + 1):
        raise SystemExit("Use the next patch version for a hotfix")
    if output("git", "ls-remote", "--heads", "origin", "refs/heads/" + branch):
        raise SystemExit(f"{branch} already exists")
    old_link = release_link(old)
    if output("git", "show", base + ":README.md").count(old_link) != 1:
        raise SystemExit("Expected one current-version link in README")
    run("git", "switch", "-c", branch, base)
    if hotfix:
        # Include production housekeeping after the tag (including this workflow migration).
        run("git", "merge", "--ff-only", "origin/master")
    config = Path("version.xcconfig")
    config.write_text(f"MARKETING_VERSION = {version}\nCURRENT_PROJECT_VERSION = {build + 1}\n")
    readme = Path("README.md")
    readme.write_text(readme.read_text().replace(old_link, old_link.replace(old, version)))
    log = Path("CHANGELOG.md")
    if "\n## Unreleased\n" not in log.read_text():
        log.write_text(log.read_text().replace("\n## ", "\n## Unreleased\n\n## ", 1))
    run("git", "add", "--", "version.xcconfig", "README.md", "CHANGELOG.md")
    subject = f"chore(release): frontend {version}"
    run("git", "commit", "-m", subject)
    run("git", "push", "--set-upstream", "origin", branch)
    run("gh", "pr", "create", "--repo", REPO, "--draft", "--base", "master", "--head", branch,
        "--title", subject, "--body",
        "Finalize the notes, exercise the candidate, and merge with a merge commit when ready.")


def release_link(version):
    return f"[{version}](https://github.com/{REPO}/releases/tag/app-v{version})"


def sync_hotfix(branch):
    check_origin()
    if not re.fullmatch(r"release/" + VERSION, branch):
        raise SystemExit("Check out the active weekly branch first")
    run("git", "fetch", "--prune", "--tags", "origin")
    run("git", "merge", "--ff-only", "origin/" + branch)
    base = output("git", "merge-base", "HEAD", "origin/master")
    if base == output("git", "rev-parse", "origin/master"):
        print("The weekly branch already includes master.")
        return

    def contents(ref, path):
        return subprocess.check_output(["git", "show", f"{ref}:{path}"], text=True)

    prod, prod_build = metadata(contents("origin/master", "version.xcconfig"))
    weekly, build = metadata(contents("HEAD", "version.xcconfig"))
    old, _ = metadata(contents(base, "version.xcconfig"))
    run("gh", "release", "view", "app-v" + prod, "--repo", REPO, "--json", "tagName")
    run("git", "merge-base", "--is-ancestor", "app-v" + prod, "origin/master")
    if numbers(weekly) <= numbers(prod):
        raise SystemExit("Weekly version must be higher than the shipped hotfix")

    merged = subprocess.run(["git", "merge", "--no-ff", "--no-commit", "origin/master"])
    if merged.returncode and not Path(output("git", "rev-parse", "--git-path", "MERGE_HEAD")).exists():
        raise SystemExit("Git could not start the hotfix merge")
    conflicts = set(output("git", "diff", "--name-only", "--diff-filter=U").splitlines())

    # Resolve only the known release metadata edits. Preserve other overlaps for the maintainer.
    path = "version.xcconfig"
    if Path(path).read_text() == contents("HEAD", path) or path in conflicts:
        standard = all(re.fullmatch(r"MARKETING_VERSION = [0-9.]+\nCURRENT_PROJECT_VERSION = [0-9]+\n",
                                    contents(ref, path)) for ref in (base, "HEAD", "origin/master"))
        if standard:
            next_build = max(build, prod_build + 1)
            Path(path).write_text(f"MARKETING_VERSION = {weekly}\nCURRENT_PROJECT_VERSION = {next_build}\n")
            run("git", "add", "--", path)
    path = "README.md"
    if path in conflicts:
        original = contents(base, path)
        ours = contents("HEAD", path)
        theirs = contents("origin/master", path)
        if theirs == original.replace(release_link(old), release_link(prod)):
            Path(path).write_text(ours)
            run("git", "add", "--", path)
        elif ours == original.replace(release_link(old), release_link(weekly)):
            Path(path).write_text(theirs.replace(release_link(prod), release_link(weekly)))
            run("git", "add", "--", path)
    path = "CHANGELOG.md"
    if path in conflicts:
        preamble, sep, history = contents(base, path).partition("\n## ")
        ours = contents("HEAD", path)
        theirs = contents("origin/master", path)
        tail = sep + history
        if sep and all(text.startswith(preamble + sep) and text.endswith(tail) for text in (ours, theirs)):
            Path(path).write_text(ours[:-len(tail)] + theirs[len(preamble):])
            run("git", "add", "--", path)
    if output("git", "diff", "--name-only", "--diff-filter=U"):
        raise SystemExit("Resolve the remaining merge conflicts, verify the weekly metadata, then commit and push.")
    print("Hotfix merged into the working tree. Review, commit and push the weekly branch.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    cmds = parser.add_subparsers(dest="command", required=True)
    start = cmds.add_parser("prepare")
    start.add_argument("version")
    start.add_argument("--hotfix", action="store_true")
    cmds.add_parser("finalize")
    cmds.add_parser("sync-hotfix")
    cmds.add_parser("candidate").add_argument("version")
    check = cmds.add_parser("verify")
    check.add_argument("version")
    args = parser.parse_args()
    if args.command == "candidate":
        base, build = metadata(output("git", "show", "origin/master:version.xcconfig"))
        if numbers(args.version) <= numbers(base) or metadata(Path("version.xcconfig").read_text())[1] <= build:
            raise SystemExit("Candidate version and build must advance beyond master")
        verify(args.version)
        return
    if args.command == "verify":
        print(verify(args.version))
        return
    if output("git", "rev-parse", "--show-prefix") or output("git", "status", "--porcelain"):
        raise SystemExit("Run from the root of a clean checkout")
    if args.command == "prepare":
        prepare(args.version, args.hotfix)
        return
    branch = output("git", "branch", "--show-current")
    if args.command == "sync-hotfix":
        sync_hotfix(branch)
        return
    if not re.fullmatch(r"(release|hotfix)/" + VERSION, branch):
        raise SystemExit("Finalize on the release or hotfix branch")
    version = branch.split("/")[1]
    log = Path("CHANGELOG.md")
    text = log.read_text()
    notes(text, "Unreleased")
    if metadata(Path("version.xcconfig").read_text())[0] != version:
        raise SystemExit("Branch and version disagree")
    date = datetime.now(timezone.utc).date()
    log.write_text(text.replace("## Unreleased\n", f"## {version} — {date}\n", 1))
    print("Review and commit the dated release notes, then mark the draft PR ready.")


if __name__ == "__main__":
    main()
