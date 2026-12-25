#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Check a web app deployment on Cloudflare Pages against the distribution that was deployed.

`site` compares what the address serves with the distribution: the commit in build-info.json, the shell's asset
references and content security policy, the entry module's bytes and headers, the `_headers` rules for every page, a
fixed page, the legal pages and the email logo, a game page through the edge worker, the 404 page, the App Links file,
Pages' private files, and the robots rules. On staging it also checks that Cloudflare Access refuses a request without
the service token (ACCESS_ID and ACCESS_SECRET, which are sent to the site and nowhere else). With
`--after-rollback FILE` it checks instead that the site serves the deployment that FILE recorded before this one, with
the checks that need no distribution.

`api-version` reads the API origin from the distribution's content security policy (or the served page's, with
`--site`), asks the API's /health for its version, and compares it with `x-min-backend-version` in the API contract. An
older version fails. No usable answer fails too, unless `--override` equals `--expect-commit`: then it only warns, for
that one commit.

Output names checks by id, one PASS, WARN or FAIL line each, and never a URL, host, token or origin. `failed=<ids>` goes
to $GITHUB_OUTPUT. Exit codes: 0 passed, 1 a check failed, 2 wrong usage or configuration.
"""

import argparse
from dataclasses import dataclass, field
import hashlib
import html
import http.client
import json
import os
from pathlib import Path
import re
import secrets
import sys
import time
import urllib.error
import urllib.parse
import urllib.request


COMMIT = re.compile(r"[0-9a-f]{40}", re.ASCII)
VERSION = re.compile(r"([0-9]+)\.([0-9]+)\.([0-9]+)", re.ASCII)
ACCESS_VALUE = re.compile(r"[\x21-\x7e]{1,512}", re.ASCII)
LOOPBACK = {"127.0.0.1", "localhost"}
MAX_BODY_BYTES = 16 * 1024 * 1024
USER_AGENT = "braindance-deploy-check"
REQUEST_TIMEOUT_SECONDS = 10
GENERIC_ATTEMPTS = 3
GENERIC_DELAY_SECONDS = 5
# Three attempts ten seconds apart cover an API instance's cold start, which was measured at up to 31 seconds.
VERSION_ATTEMPTS = 3
# A game page, which _routes.json sends through the edge worker. Its status depends on the data: 200 or 404 both pass.
WORKER_PROBE_PATH = "/games/1942"
POLICY = re.compile(r'<meta http-equiv="Content-Security-Policy"\s+content="([^"]*)"', re.IGNORECASE)
ASSET_REFERENCE = re.compile(r'(?:src|href)="(/assets/[^"?#]+)"')
ENTRY_MODULE = re.compile(r'<script type="module" crossorigin src="(/assets/[A-Za-z0-9_.-]+-[A-Za-z0-9_-]{8,}\.js)"')
TITLE = re.compile(r"<title>([^<]*)</title>", re.IGNORECASE)
NO_INDEX_META = '<meta name="robots" content="noindex">'
STYLESHEET = re.compile(r'<link rel="stylesheet" href="([^"]+)">')
# The checks that compare the served deployment with this one. The others hold for any healthy deployment.
PROPAGATION_CHECKS = ("build-info", "shell", "entry-asset")
GENERIC_CHECKS = ("headers", "pages", "legal", "worker", "not-found", "assetlinks", "private-files", "robots")
# The privacy policy, the services list and the terms, by the address they are served at and their file in the
# distribution, and the logo that every account email loads. Released apps and old emails link to these addresses.
LEGAL_PAGES = {
    "/privacy/": "privacy/index.html",
    "/privacy/services/": "privacy/services/index.html",
    "/terms/": "terms/index.html",
}
EMAIL_LOGO = "/email/braindance-wordmark.png"

# Replaced by the tests, which do not wait.
sleep = time.sleep
clock = time.monotonic


class UsageError(Exception):
    """Wrong arguments or configuration (exit 2). The message names no value."""


class Unreachable(Exception):
    """No complete HTTP answer. The cause is not kept, because its text can name the host."""


class OutOfTime(Exception):
    """The run's deadline passed before the check could ask."""


@dataclass
class Result:
    check: str
    status: str  # PASS, WARN or FAIL
    detail: str


@dataclass
class Answer:
    status: int
    headers: dict
    body: bytes

    def text(self):
        return self.body.decode("utf-8", errors="replace")


class Parser(argparse.ArgumentParser):
    """Reports wrong usage without echoing the arguments, since one of them can be an address."""

    def error(self, message):
        self.exit(2, f"::error::Wrong usage of {self.prog}; see --help.\n")


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


# No proxy and no redirect: every request goes to the given address, and a redirect is reported as its status.
OPENER = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect())


def base_url(value, name="--base-url"):
    """The base URL without a trailing slash; HTTPS only, plain HTTP only on this machine (tests)."""
    if not isinstance(value, str):
        raise UsageError(f"{name} is missing.")
    try:
        parts = urllib.parse.urlsplit(value)
        hostname = parts.hostname
        _ = parts.port  # raises ValueError for a port that is not a number
    except ValueError as error:
        raise UsageError(f"{name} is not a valid address.") from error
    secure = parts.scheme == "https" and bool(hostname)
    local = parts.scheme == "http" and hostname in LOOPBACK
    if not (secure or local) or parts.username or parts.password or parts.query or parts.fragment:
        raise UsageError(f"{name} must be an https:// address without credentials, query or fragment.")
    return urllib.parse.urlunsplit((parts.scheme, parts.netloc, parts.path.rstrip("/"), "", ""))


class Deadline:
    """The time left for the whole run. Every request and wait is cut to it."""

    def __init__(self, seconds):
        self.end = clock() + seconds

    def left(self):
        return self.end - clock()

    def wait(self, seconds):
        pause = min(seconds, self.left())
        if pause > 0:
            sleep(pause)


def request(url, headers=None, deadline=None, method="GET", timeout=None, body=None):
    """One request and its whole answer. Anything that is not a complete HTTP answer raises Unreachable."""
    timeout = timeout or REQUEST_TIMEOUT_SECONDS
    if deadline is not None:
        left = deadline.left()
        if left <= 0:
            raise OutOfTime()
        timeout = min(timeout, left)
    sent = {"User-Agent": USER_AGENT, **(headers or {})}
    try:
        try:
            response = OPENER.open(urllib.request.Request(url, data=body, method=method, headers=sent),
                                   timeout=timeout)
        except urllib.error.HTTPError as error:
            # A status of 400 or more, or a redirect that is not followed: an answer, read below like any other.
            response = error
        with response:
            data = response.read(MAX_BODY_BYTES + 1) if response.fp else b""
            return Answer(response.status, {k.lower(): v for k, v in (response.headers or {}).items()}, data)
    except (OSError, ValueError, http.client.HTTPException) as error:
        # Connection, timeout and TLS failures, and answers http.client cannot parse: a bad status line, a body cut
        # short, an overlong header. Their text can name the host, so it is dropped.
        raise Unreachable() from error


def json_body(answer):
    if len(answer.body) > MAX_BODY_BYTES:
        return None
    try:
        return json.loads(answer.body)
    except (UnicodeDecodeError, ValueError):
        return None


def title(text):
    match = TITLE.search(text)
    return html.unescape(match.group(1)).strip() if match else None


def policy(text):
    found = POLICY.findall(text)
    return html.unescape(found[0]) if len(found) == 1 else None


def asset_references(text):
    return sorted(set(ASSET_REFERENCE.findall(text)))


def entry_module(text):
    found = ENTRY_MODULE.findall(text)
    return found[0] if len(found) == 1 else None


def header_rules(text):
    """The `_headers` rules for paths on this site, as {pattern: [(name, value)]}, without rules for other hosts."""
    rules, current = {}, None
    for line in text.splitlines():
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        if line.startswith("/"):
            # Pages serves only one of two rules for a pattern. Staging's second /* rule hid the first one's headers.
            if line.strip() in rules:
                raise UsageError(f"_headers has more than one rule for {line.strip()}.")
            current = rules[line.strip()] = []
        elif not line[0].isspace():
            # An absolute URL rule, such as the pages.dev host's own, which does not apply to every address.
            current = None
        elif current is not None and ":" in line:
            name, _, value = line.strip().partition(":")
            current.append((name.strip(), value.strip()))
    return rules


def directive_sources(policy_text, name):
    for part in (policy_text or "").split(";"):
        words = part.split()
        if words and words[0] == name:
            return words[1:]
    return []


@dataclass
class Expected:
    """What the site should serve: from the distribution, or from the record of the deployment served before."""

    commit: str
    assets: list
    policy: str
    entry: str
    entry_sha256: str = None
    entry_headers: list = field(default_factory=list)
    root_headers: list = field(default_factory=list)
    sign_in_title: str = None
    legal_titles: dict = None
    logo_sha256: str = None
    not_found_title: str = None
    not_found_stylesheet: str = None
    assetlinks: object = None


def read_text(path, name):
    try:
        return path.read_text(encoding="utf-8")
    except (OSError, UnicodeDecodeError) as error:
        raise UsageError(f"The distribution has no readable {name}.") from error


def from_distribution(dist, commit):
    """The expectations a deployment of DIST at COMMIT must meet. A distribution without its files is a usage error."""
    dist = Path(dist)
    shell = read_text(dist / "index.html", "index.html")
    entry, shell_policy = entry_module(shell), policy(shell)
    if not entry or shell_policy is None:
        raise UsageError("index.html needs one content security policy and one content-hashed entry module.")
    try:
        entry_bytes = (dist / entry.lstrip("/")).read_bytes()
    except OSError as error:
        raise UsageError("The distribution has no entry module.") from error
    rules = header_rules(read_text(dist / "_headers", "_headers"))
    not_found = read_text(dist / "404.html", "404.html")
    stylesheet = STYLESHEET.search(not_found)
    try:
        assetlinks = json.loads(read_text(dist / ".well-known/assetlinks.json", ".well-known/assetlinks.json"))
    except ValueError as error:
        raise UsageError("The distribution's assetlinks.json is not JSON.") from error
    sign_in_title = title(read_text(dist / "sign-in.html", "sign-in.html"))
    not_found_title = title(not_found)
    if not sign_in_title or not not_found_title or NO_INDEX_META not in not_found:
        raise UsageError("sign-in.html needs a title, and 404.html a title and noindex.")
    legal_titles = {address: title(read_text(dist / file, file)) for address, file in LEGAL_PAGES.items()}
    if not all(legal_titles.values()):
        raise UsageError("Each legal page needs a title.")
    try:
        logo_bytes = (dist / EMAIL_LOGO.lstrip("/")).read_bytes()
    except OSError as error:
        raise UsageError("The distribution has no email logo.") from error
    return Expected(
        commit=commit,
        assets=asset_references(shell),
        policy=shell_policy,
        entry=entry,
        entry_sha256=hashlib.sha256(entry_bytes).hexdigest(),
        entry_headers=rules.get("/assets/*", []),
        root_headers=rules.get("/*", []),
        sign_in_title=sign_in_title,
        legal_titles=legal_titles,
        logo_sha256=hashlib.sha256(logo_bytes).hexdigest(),
        not_found_title=not_found_title,
        not_found_stylesheet=stylesheet.group(1) if stylesheet else None,
        assetlinks=assetlinks,
    )


class Site:
    """The deployment under test. Access headers go only to its own base URL."""

    def __init__(self, base, mode, deadline, access=None):
        self.base, self.mode, self.deadline, self.access = base, mode, deadline, access or {}

    def get(self, path, with_access=True):
        return request(f"{self.base}{path}", self.access if with_access else None, self.deadline)


def asked(check, site, path, with_access=True):
    """(answer, None), or (None, the failed Result) when there was no answer."""
    try:
        return site.get(path, with_access), None
    except OutOfTime:
        return None, Result(check, "FAIL", "no answer in time")
    except Unreachable:
        return None, Result(check, "FAIL", "no answer")


def served_header(answer, name):
    return " ".join(answer.headers.get(name.lower(), "").split())


def missing_headers(answer, rules):
    """The names of rule headers the answer lacks. Pages joins repeated values, so a served value may hold more."""
    return [name for name, value in rules if " ".join(value.split()) not in served_header(answer, name)]


# --- the site checks ------------------------------------------------------------------------------------------------

def check_build_info(site, expected):
    answer, failed = asked("build-info", site, "/build-info.json")
    if failed:
        return failed
    body = json_body(answer)
    if answer.status != 200 or not isinstance(body, dict):
        return Result("build-info", "FAIL", f"answered HTTP {answer.status} without the build's JSON")
    if body.get("commit") != expected.commit:
        return Result("build-info", "FAIL", "the site serves another commit")
    return Result("build-info", "PASS", "the site serves the expected commit")


def check_shell(site, expected):
    answer, failed = asked("shell", site, "/")
    if failed:
        return failed
    if answer.status != 200:
        return Result("shell", "FAIL", f"answered HTTP {answer.status}")
    text = answer.text()
    if asset_references(text) != expected.assets:
        return Result("shell", "FAIL", "the served page names other assets")
    if policy(text) != expected.policy:
        return Result("shell", "FAIL", "the served page has another content security policy")
    return Result("shell", "PASS", "the served page names the expected assets and policy")


def check_entry_asset(site, expected):
    answer, failed = asked("entry-asset", site, expected.entry)
    if failed:
        return failed
    if answer.status != 200:
        return Result("entry-asset", "FAIL", f"the entry module answered HTTP {answer.status}")
    if expected.entry_sha256 and hashlib.sha256(answer.body).hexdigest() != expected.entry_sha256:
        return Result("entry-asset", "FAIL", "the entry module's bytes differ")
    missing = missing_headers(answer, expected.entry_headers)
    if missing:
        return Result("entry-asset", "FAIL", f"the entry module lacks {', '.join(missing)}")
    return Result("entry-asset", "PASS", "the entry module is served as built")


def check_headers(site, expected):
    answer, failed = asked("headers", site, "/")
    if failed:
        return failed
    missing = missing_headers(answer, expected.root_headers)
    if answer.status != 200 or missing:
        return Result("headers", "FAIL", f"answered HTTP {answer.status} without {', '.join(missing) or 'a page'}")
    return Result("headers", "PASS", "the page carries every header of the /* rule")


def check_pages(site, expected):
    answer, failed = asked("pages", site, "/sign-in")
    if failed:
        return failed
    if answer.status != 200 or title(answer.text()) != expected.sign_in_title:
        return Result("pages", "FAIL", f"the sign-in page answered HTTP {answer.status} without its title")
    return Result("pages", "PASS", "a fixed page is served with its own title")


def check_legal(site, expected):
    """The three legal pages answer 200 with the distribution's titles, and the email logo has the built bytes."""
    for address, expected_title in expected.legal_titles.items():
        answer, failed = asked("legal", site, address)
        if failed:
            return failed
        if answer.status != 200 or title(answer.text()) != expected_title:
            return Result("legal", "FAIL", f"{address} answered HTTP {answer.status} without its title")
    answer, failed = asked("legal", site, EMAIL_LOGO)
    if failed:
        return failed
    if answer.status != 200 or hashlib.sha256(answer.body).hexdigest() != expected.logo_sha256:
        return Result("legal", "FAIL", f"the email logo answered HTTP {answer.status} without the built bytes")
    return Result("legal", "PASS", "the legal pages are served with their titles, and the email logo is unchanged")


def is_not_found_page(answer, expected, exact_title):
    text = answer.text()
    if answer.status != 404 or NO_INDEX_META not in text:
        return False
    if exact_title and expected.not_found_title is not None:
        return title(text) == expected.not_found_title
    # The worker replaces the heading and title of an unknown game, but the page still names its own stylesheet.
    return expected.not_found_stylesheet is None or f'href="{expected.not_found_stylesheet}"' in text


def check_worker(site, expected):
    answer, failed = asked("worker", site, WORKER_PROBE_PATH)
    if failed:
        return failed
    if answer.status == 200 and f'src="{expected.entry}"' in answer.text():
        return Result("worker", "PASS", "a game page names the same entry module")
    if is_not_found_page(answer, expected, exact_title=False):
        return Result("worker", "PASS", "a game page answered with the 404 page")
    return Result("worker", "FAIL", f"a game page answered HTTP {answer.status} without the app or the 404 page")


def check_not_found(site, expected):
    answer, failed = asked("not-found", site, f"/deploy-check-{secrets.token_hex(8)}")
    if failed:
        return failed
    if not is_not_found_page(answer, expected, exact_title=True):
        return Result("not-found", "FAIL", f"an unused address answered HTTP {answer.status} without the 404 page")
    return Result("not-found", "PASS", "an unused address gets the noindex 404 page")


def check_assetlinks(site, expected):
    answer, failed = asked("assetlinks", site, "/.well-known/assetlinks.json")
    if failed:
        return failed
    if answer.status != 200 or json_body(answer) != expected.assetlinks:
        return Result("assetlinks", "FAIL", f"answered HTTP {answer.status} without the built file")
    return Result("assetlinks", "PASS", "the App Links file equals the built one")


def check_private_files(site, expected):
    for path in ("/_worker.js", "/_headers"):
        answer, failed = asked("private-files", site, path)
        if failed:
            return failed
        if answer.status != 404:
            return Result("private-files", "FAIL", f"{path} answered HTTP {answer.status}")
    return Result("private-files", "PASS", "Pages keeps its own files private")


def check_robots(site, expected):
    answer, failed = asked("robots", site, "/")
    if failed:
        return failed
    tag = served_header(answer, "X-Robots-Tag").lower()
    if site.mode == "production":
        if answer.status != 200 or "noindex" in tag:
            return Result("robots", "FAIL", f"answered HTTP {answer.status}; production must stay indexable")
        return Result("robots", "PASS", "production stays indexable")
    if "noindex" not in tag:
        return Result("robots", "FAIL", "staging must send X-Robots-Tag: noindex")
    robots, failed = asked("robots", site, "/robots.txt")
    if failed:
        return failed
    if robots.status != 200 or "Disallow: /" not in [line.strip() for line in robots.text().splitlines()]:
        return Result("robots", "FAIL", "staging's robots.txt must disallow everything")
    return Result("robots", "PASS", "staging asks not to be indexed")


def check_access(site, expected):
    answer, failed = asked("access", site, "/build-info.json", with_access=False)
    if failed:
        return failed
    if answer.status not in (302, 401, 403):
        return Result("access", "FAIL", f"the staging alias is public (HTTP {answer.status})")
    return Result("access", "PASS", "Cloudflare Access refuses a request without the service token")


CHECKS = {
    "build-info": check_build_info,
    "shell": check_shell,
    "entry-asset": check_entry_asset,
    "headers": check_headers,
    "pages": check_pages,
    "legal": check_legal,
    "worker": check_worker,
    "not-found": check_not_found,
    "assetlinks": check_assetlinks,
    "private-files": check_private_files,
    "robots": check_robots,
    "access": check_access,
}


def run_group(site, expected, ids, attempts, delay):
    """Runs the checks together until all pass, up to `attempts` times, and returns the last result of each."""
    results = {}
    for index in range(attempts):
        if index:
            site.deadline.wait(delay)
        pending = [check for check in ids if check not in results or results[check].status != "PASS"]
        for check in pending:
            if site.deadline.left() <= 0:
                # A check asked before keeps its last answer. One never asked could not finish.
                results.setdefault(check, Result(check, "FAIL", "no answer in time"))
            else:
                results[check] = CHECKS[check](site, expected)
        if all(results[check].status == "PASS" for check in ids) or site.deadline.left() <= 0:
            break
    return [results[check] for check in ids]


def site_results(site, expected, propagation, generic, attempts, delay):
    """The propagation checks first, retried together while the edge catches up, then every other check."""
    results = run_group(site, expected, propagation, attempts, delay) if propagation else []
    if generic:
        results += run_group(site, expected, generic, attempts=GENERIC_ATTEMPTS, delay=GENERIC_DELAY_SECONDS)
    return results


def generic_ids(mode, after_rollback=False):
    if after_rollback:
        return ["not-found", "private-files", "robots"]
    return list(GENERIC_CHECKS) + (["access"] if mode == "staging" else [])


# --- api-version ----------------------------------------------------------------------------------------------------

def version_tuple(value):
    match = VERSION.fullmatch(value) if isinstance(value, str) else None
    return tuple(int(part) for part in match.groups()) if match else None


def minimum_version(path, name):
    try:
        contract = json.loads(Path(path).read_text(encoding="utf-8"))
    except (OSError, UnicodeDecodeError, ValueError) as error:
        raise UsageError(f"{name} is not a readable JSON file.") from error
    info = contract.get("info") if isinstance(contract, dict) else None
    value = info.get("x-min-backend-version") if isinstance(info, dict) else None
    parsed = version_tuple(value)
    if parsed is None:
        raise UsageError(f"{name} has no x-min-backend-version in MAJOR.MINOR.PATCH form.")
    return parsed


# The hosts visit counting and error reports add to connect-src (webContentSecurityPolicy in webApp/build.gradle.kts),
# by exact text for Google and by pattern for the Sentry project's own ingest host. They are never the API.
REPORTING_ORIGINS = ("https://www.google-analytics.com", "https://region1.google-analytics.com")
SENTRY_ORIGIN = re.compile(r"https://o[0-9]+\.ingest\.de\.sentry\.io")


def is_reporting_origin(source):
    return source in REPORTING_ORIGINS or SENTRY_ORIGIN.fullmatch(source) is not None


def api_origin(policy_text):
    """The one origin besides 'self' and the reporting hosts the policy lets the page connect to. Never printed."""
    sources = [source for source in directive_sources(policy_text, "connect-src")
               if source != "'self'" and not is_reporting_origin(source)]
    if len(sources) != 1:
        raise UsageError("The page's policy must name exactly one API origin in connect-src.")
    origin = base_url(sources[0], "The API origin")
    if urllib.parse.urlsplit(origin).path:
        raise UsageError("The API origin in the page's policy has a path.")
    return origin


def ask_version(origin, deadline):
    """The version /health reports, or None for no usable answer: none at all, another status, or another body."""
    try:
        answer = request(f"{origin}/health", {"Accept": "application/json"}, deadline)
    except (Unreachable, OutOfTime):
        return None
    body = json_body(answer)
    if answer.status != 200 or not isinstance(body, dict):
        return None
    return version_tuple(body.get("version"))


def show(version):
    return ".".join(map(str, version))


def api_version_result(origin, minimum, overridden, attempts, delay, deadline):
    reported = None
    for index in range(attempts):
        if index:
            deadline.wait(delay)
        if deadline.left() <= 0:
            break
        reported = ask_version(origin, deadline)
        if reported is not None:
            break
    if reported is None:
        if overridden:
            return Result("api-version", "WARN", "no usable answer from the API's health check; the override names "
                                                 "this commit, so the deployment proceeds without a known API version")
        return Result("api-version", "FAIL", f"no usable answer from the API's health check; this release needs API "
                                             f"{show(minimum)} or later, so it waits for the API")
    if reported < minimum:
        return Result("api-version", "FAIL", f"the API reports {show(reported)}, older than the {show(minimum)} this "
                                             "release needs; deploy the API first")
    return Result("api-version", "PASS", f"the API reports {show(reported)}, at least {show(minimum)}")


# --- output ---------------------------------------------------------------------------------------------------------

def failed_ids(results):
    return [result.check for result in results if result.status == "FAIL"]


def report(results, prefix=""):
    for result in results:
        print(f"{prefix}{result.status} {result.check}: {result.detail}")


def write_output(**values):
    path = os.environ.get("GITHUB_OUTPUT")
    if not path:
        return
    with open(path, "a", encoding="utf-8") as output:
        for key, value in values.items():
            output.write(f"{key}={value}\n")


def finish(results):
    report(results)
    failed = failed_ids(results)
    write_output(failed=",".join(failed))
    return 1 if failed else 0


def access_headers(env):
    """The service token's headers from ACCESS_ID and ACCESS_SECRET, which staging requires."""
    values = env.get("ACCESS_ID", ""), env.get("ACCESS_SECRET", "")
    if not all(ACCESS_VALUE.fullmatch(value) for value in values):
        raise UsageError("ACCESS_ID and ACCESS_SECRET must both be set for staging.")
    return {"CF-Access-Client-Id": values[0], "CF-Access-Client-Secret": values[1]}


def read_record(path):
    """The deployment served before this one, as the rollback record names it, or a usage error."""
    try:
        record = json.loads(Path(path).read_text(encoding="utf-8"))
    except (OSError, UnicodeDecodeError, ValueError) as error:
        raise UsageError("The rollback record is not readable.") from error
    live = record.get("live") if isinstance(record, dict) else None
    if not isinstance(live, dict) or not COMMIT.fullmatch(str(live.get("commit"))) or not all(
        isinstance(live.get(key), str) for key in ("policy", "entry", "entry_sha256")
    ) or not isinstance(live.get("assets"), list):
        raise UsageError("The rollback record names no served deployment.")
    return Expected(commit=live["commit"], assets=sorted(live["assets"]), policy=live["policy"], entry=live["entry"],
                    entry_sha256=live["entry_sha256"])


def parser():
    parse = Parser(description=__doc__.splitlines()[0])
    commands = parse.add_subparsers(dest="command", required=True, parser_class=Parser)
    site = commands.add_parser("site", help="check the served site against the distribution")
    site.add_argument("--mode", required=True, choices=["production", "staging"])
    site.add_argument("--base-url", required=True)
    site.add_argument("--dist")
    site.add_argument("--expect-commit")
    site.add_argument("--after-rollback", metavar="FILE", help="check the deployment recorded before this one")
    site.add_argument("--attempts", type=int, default=12)
    site.add_argument("--delay", type=float, default=10)
    site.add_argument("--deadline", type=float, default=300, help="seconds for the whole run")
    version = commands.add_parser("api-version", help="check that the API is recent enough for this release")
    version.add_argument("--contract", required=True)
    source = version.add_mutually_exclusive_group(required=True)
    source.add_argument("--dist")
    source.add_argument("--site", help="read the policy from the served page instead (staging)")
    version.add_argument("--expect-commit")
    version.add_argument("--override", default="")
    version.add_argument("--attempts", type=int, default=VERSION_ATTEMPTS)
    version.add_argument("--delay", type=float, default=10)
    version.add_argument("--deadline", type=float, default=60)
    return parse


def run_site(args, env):
    base = base_url(args.base_url)
    if not 1 <= args.attempts <= 60 or not 0 <= args.delay <= 60 or not 0 < args.deadline <= 1800:
        raise UsageError("--attempts, --delay or --deadline is out of range.")
    access = access_headers(env) if args.mode == "staging" else None
    if args.after_rollback:
        if args.dist or args.expect_commit or args.mode != "production":
            raise UsageError("--after-rollback is for production and takes no --dist or --expect-commit.")
        expected = read_record(args.after_rollback)
        generic = generic_ids(args.mode, after_rollback=True)
    else:
        if not args.dist or not isinstance(args.expect_commit, str) or not COMMIT.fullmatch(args.expect_commit):
            raise UsageError("--dist and a full --expect-commit are required.")
        expected = from_distribution(args.dist, args.expect_commit)
        generic = generic_ids(args.mode)
    site = Site(base, args.mode, Deadline(args.deadline), access)
    return finish(site_results(site, expected, list(PROPAGATION_CHECKS), generic, args.attempts, args.delay))


def override_names_commit(args):
    """Whether --override is exactly this commit's full hash. Another value is ignored and never printed."""
    commit = args.expect_commit
    if commit is not None and not COMMIT.fullmatch(commit):
        raise UsageError("--expect-commit must be a full commit hash.")
    override = args.override.strip().lower()
    if not override:
        return False
    if commit is None:
        raise UsageError("--override needs a full --expect-commit.")
    if override != commit:
        print("::notice::The override names another commit, so it is ignored.")
        return False
    return True


def run_api_version(args, env):
    if not 1 <= args.attempts <= 20 or not 0 <= args.delay <= 60 or not 0 < args.deadline <= 600:
        raise UsageError("--attempts, --delay or --deadline is out of range.")
    minimum = minimum_version(args.contract, "--contract")
    overridden = override_names_commit(args)
    deadline = Deadline(args.deadline)
    if args.dist:
        shell = read_text(Path(args.dist) / "index.html", "index.html")
    else:
        site = Site(base_url(args.site, "--site"), "staging", deadline,
                    access_headers(env) if env.get("ACCESS_ID") or env.get("ACCESS_SECRET") else None)
        try:
            answer = site.get("/")
        except (Unreachable, OutOfTime) as error:
            raise UsageError("The site's page could not be read.") from error
        shell = answer.text() if answer.status == 200 else ""
    origin = api_origin(policy(shell))
    result = api_version_result(origin, minimum, overridden, args.attempts, args.delay, deadline)
    if result.status == "WARN":
        print("::warning::API version gate overridden for this commit: the API gave no usable answer.")
    return finish([result])


def main(argv=None, env=None):
    env = os.environ if env is None else env
    try:
        args = parser().parse_args(argv)
    except SystemExit as stop:
        return 2 if stop.code else 0
    try:
        if args.command == "site":
            return run_site(args, env)
        return run_api_version(args, env)
    except UsageError as error:
        print(f"::error::{error}", file=sys.stderr)
        write_output(failed="")
        return 2


if __name__ == "__main__":
    sys.exit(main())
