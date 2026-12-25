#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Check that GitHub Pages serves the landing site that was just deployed.

The home page equals the site's index.html byte for byte (or, with `--html title`, has the same title and canonical
link, for an edge that rewrites the page), robots.txt, sitemap.xml and the App Links file equal their files, and an
unused address answers 404. GitHub Pages lets caches keep a page for ten minutes, so the checks are asked again every
30 seconds for up to 11 minutes.

Output names checks by id, one PASS or FAIL line each, and never a URL or host. `failed=<ids>` goes to $GITHUB_OUTPUT.
Exit codes: 0 passed, 1 a check failed, 2 wrong usage or configuration.
"""

import html
from pathlib import Path
import re
import secrets
import sys

import verify_web_deploy as web


CANONICAL = re.compile(r'<link rel="canonical" href="([^"]*)"', re.IGNORECASE)
# GitHub Pages can answer more slowly than Cloudflare's edge.
REQUEST_TIMEOUT_SECONDS = 20
# The served file of each check, and the file it must equal.
FILES = {"home": ("/", "index.html"), "robots-txt": ("/robots.txt", "robots.txt"),
         "sitemap": ("/sitemap.xml", "sitemap.xml"), "assetlinks": ("/.well-known/assetlinks.json",
                                                                     ".well-known/assetlinks.json")}
CHECK_IDS = [*FILES, "not-found"]


def page_identity(text):
    """The title and canonical link, which an edge that rewrites HTML (email addresses, say) leaves alone."""
    canonical = CANONICAL.search(text)
    return web.title(text), html.unescape(canonical.group(1)) if canonical else None


def ask(check, base, path, deadline):
    try:
        return web.request(f"{base}{path}", deadline=deadline, timeout=REQUEST_TIMEOUT_SECONDS), None
    except web.OutOfTime:
        return None, web.Result(check, "FAIL", "no answer in time")
    except web.Unreachable:
        return None, web.Result(check, "FAIL", "no answer")


def check_file(check, base, site, deadline, compare_html):
    path, name = FILES[check]
    answer, failed = ask(check, base, path, deadline)
    if failed:
        return failed
    expected = (site / name).read_bytes()
    if answer.status != 200:
        return web.Result(check, "FAIL", f"{path} answered HTTP {answer.status}")
    if check == "home" and compare_html == "title":
        same = page_identity(answer.text()) == page_identity(expected.decode("utf-8"))
        return web.Result(check, "PASS" if same else "FAIL",
                          "the title and canonical link equal the site's" if same else
                          "the title or canonical link differs from the site's")
    if answer.body != expected:
        return web.Result(check, "FAIL", f"{path} differs from {name}")
    return web.Result(check, "PASS", f"{path} equals {name}")


def check_not_found(base, deadline):
    answer, failed = ask("not-found", base, f"/deploy-check-{secrets.token_hex(8)}", deadline)
    if failed:
        return failed
    if answer.status != 404:
        return web.Result("not-found", "FAIL", f"an unused address answered HTTP {answer.status}")
    return web.Result("not-found", "PASS", "an unused address answers 404")


def results(base, site, compare_html, deadline, delay):
    """Every check, asked again together until all pass or the deadline ends the run."""
    found = {}
    while True:
        for check in CHECK_IDS:
            if check in found and found[check].status == "PASS":
                continue
            if deadline.left() <= 0:
                found.setdefault(check, web.Result(check, "FAIL", "no answer in time"))
            elif check == "not-found":
                found[check] = check_not_found(base, deadline)
            else:
                found[check] = check_file(check, base, site, deadline, compare_html)
        if all(result.status == "PASS" for result in found.values()) or deadline.left() <= 0:
            return [found[check] for check in CHECK_IDS]
        deadline.wait(delay)


def parser():
    parse = web.Parser(description=__doc__.splitlines()[0])
    parse.add_argument("--base-url", required=True)
    parse.add_argument("--site", required=True, help="the directory that was published, such as landing")
    parse.add_argument("--html", default="exact", choices=["exact", "title"])
    parse.add_argument("--delay", type=float, default=30)
    parse.add_argument("--deadline", type=float, default=660, help="seconds for the whole run")
    return parse


def main(argv=None):
    try:
        args = parser().parse_args(argv)
    except SystemExit as stop:
        return 2 if stop.code else 0
    try:
        base = web.base_url(args.base_url)
        if not 0 <= args.delay <= 120 or not 0 < args.deadline <= 1200:
            raise web.UsageError("--delay or --deadline is out of range.")
        site = Path(args.site)
        if not all((site / name).is_file() for _, name in FILES.values()):
            raise web.UsageError("--site must hold index.html, robots.txt, sitemap.xml and the App Links file.")
        return web.finish(results(base, site, args.html, web.Deadline(args.deadline), args.delay))
    except web.UsageError as error:
        print(f"::error::{error}", file=sys.stderr)
        web.write_output(failed="")
        return 2


if __name__ == "__main__":
    sys.exit(main())
