#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Fail on commit subjects outside the project format and on credit to an AI tool."""

import argparse
import json
import os
from pathlib import Path
import re
import subprocess


SUBJECT = r"(?:build|chore|ci|docs|feat|fix|perf|refactor|revert|style|test)(?:\([^()\s][^()]*\))?!?: \S.*"
# Git and GitHub write these subjects themselves.
AUTOMATIC = re.compile(
    r"(?:fixup|squash|amend)! .+|Revert \".+|Reapply \".+"
    r"|Merge (?:(?:remote-tracking )?branch|branches|tag|commit|pull request|[0-9a-f]{40} into) .+")
SCISSORS = re.compile(r"^.{1,8}-{24} >8 -{24}$.*", re.M | re.S)
FULL_SHA = re.compile(r"[0-9a-f]{40}")

TRAILER = re.compile(r"\s*(?:co-authored|co-developed|assisted|generated)-by\s*:\s*(.+)", re.I)
# Claude, Devin and Jules are also people's names, so a bare name counts only without an email.
TOOL_NAME = re.compile(
    r"(?:claude(?:[ -](?:code|opus|sonnet|haiku|fable|ai|\d)\b[^<]*)?|(?:openai )?codex\b[^<]*|chatgpt\b[^<]*"
    r"|(?:github )?copilot\b[^<]*|cursor(?: agent)?|gemini\b[^<]*|devin(?: ai)?|aider\b[^<]*|jules)\s*", re.I)
PERSON_NAME = re.compile(r"(?:claude|devin|jules)\s*<", re.I)
TOOL_EMAIL = re.compile(
    r"<(?:noreply@(?:anthropic|openai)\.com|codex@openai\.com|cursoragent@cursor\.com|[^<>@]*@aider\.chat"
    r"|(?:\d+\+)?(?:copilot|claude|codex|devin-ai-integration|google-labs-jules|gemini-code-assist)"
    r"(?:\[bot\])?@users\.noreply\.github\.com)>", re.I)
GENERATED = re.compile(
    r"\W*(?:co-authored|generated|made|assisted) (?:with|by|using) \W*"
    r"(?:claude|(?:openai )?codex|chatgpt|(?:github )?copilot|cursor|gemini|devin ai|aider)\b", re.I)
SESSION = re.compile(r"\s*claude-session\s*:|\W*https://claude\.ai/code/\S+\s*$", re.I)


def credits_tool(line: str) -> bool:
    if GENERATED.match(line) or SESSION.match(line):
        return True
    trailer = TRAILER.match(line)
    if not trailer:
        return False
    value = trailer[1]
    if TOOL_EMAIL.search(value):
        return True
    name = TOOL_NAME.match(value)
    return bool(name and value[name.end():name.end() + 1] in ("", "<") and not PERSON_NAME.match(value))


def credit_problems(text: str) -> list[str]:
    return [f"remove the credit to an AI tool: {line.strip()!r}"
            for line in text.splitlines() if credits_tool(line)]


def message_problems(message: str, subject: str = SUBJECT) -> list[str]:
    first = next((line.strip() for line in message.splitlines() if line.strip()), "")
    problems = []
    if not re.fullmatch(subject, first) and not AUTOMATIC.fullmatch(first):
        expected = "type(scope): summary" if subject == SUBJECT else subject
        problems.append(f"subject must match {expected}: {first!r}")
    return problems + credit_problems(message)


def git(*args: str, input_text: str | None = None) -> str:
    result = subprocess.run(["git", *args], input=input_text, capture_output=True,
                            encoding="utf-8", errors="replace")
    if result.returncode:
        raise ValueError(result.stderr.strip() or "git failed")
    return result.stdout


def commits(revisions: str, *options: str) -> list[tuple[str, str]]:
    log = git("log", "-z", "--format=%H%n%B", *options, "--end-of-options", revisions, "--")
    return [(sha[:12], message) for sha, _, message in
            (entry.partition("\n") for entry in log.split("\0") if entry)]


def github_texts(event: dict) -> tuple[list[tuple[str, str]], list[tuple[str, str]]]:
    """Return the event's commits, and pull request text to search for credits only."""
    if pull := event.get("pull_request"):
        return (commits(f"{pull['base']['sha']}..{pull['head']['sha']}"),
                [("pull request", f"{pull['title']}\n{pull.get('body') or ''}")])
    before, after = event.get("before"), event.get("after")
    if not all(isinstance(sha, str) and FULL_SHA.fullmatch(sha) for sha in (before, after)):
        raise ValueError("--github supports push and pull_request events")
    if event.get("deleted"):
        return [], []
    known = subprocess.run(["git", "cat-file", "-e", before + "^{commit}"], capture_output=True)
    if known.returncode:
        print("No earlier commit to compare with (new branch, force push or shallow clone). "
              "Checking the last commit only.")
        return commits(after, "--max-count=1"), []
    return commits(f"{before}..{after}"), []


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("message", nargs="?", type=Path, help="Message file, as Git passes to a commit-msg hook")
    source.add_argument("--range", help="Commits to check, such as origin/main..HEAD")
    source.add_argument("--github", action="store_true",
                        help="Check the push or pull request in GITHUB_EVENT_PATH")
    parser.add_argument("--subject", default=SUBJECT, metavar="REGEX",
                        help="Whole-subject pattern; defaults to Conventional Commits")
    args = parser.parse_args()
    try:
        texts = []
        if args.github:
            event = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text(encoding="utf-8"))
            messages, texts = github_texts(event)
        elif args.range:
            messages = commits(args.range)
        else:
            raw = SCISSORS.sub("", args.message.read_text(encoding="utf-8", errors="replace"))
            message = git("stripspace", "--strip-comments", input_text=raw)
            # Git itself stops a commit with an empty message.
            messages = [("commit message", message)] if message.strip() else []
        problems = [f"{name}: {problem}" for name, message in messages
                    for problem in message_problems(message, args.subject)]
        problems += [f"{name}: {problem}" for name, text in texts for problem in credit_problems(text)]
    except (ValueError, OSError, KeyError, re.error) as error:
        parser.exit(2, f"error: {error}\n")
    if problems:
        parser.exit(1, "\n".join(problems) + "\n")
    print(f"Commit messages checked: {len(messages)}")


if __name__ == "__main__":
    main()
