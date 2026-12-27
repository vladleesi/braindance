#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Post a failed deployment to the operations channel on Discord.

The same file is used by the client and the backend repositories; keep both copies identical.

The webhook comes from DISCORD_OPS_WEBHOOK_URL. Inside the deploy job, the step results come from DEPLOY_OUTCOME
(the deploy step's outcome), FAILED_CHECKS (check ids, comma-separated), ROLLBACK_OUTCOME and AFTER_ROLLBACK
(automatic rollback, when present). A follow-on job that reports a run stopped by a failure or a cancellation sets
PRIOR_RESULTS (the results of the jobs before the deploy job, comma-separated) and DEPLOY_JOB_RESULT instead; when
either is set, the step results are ignored.

The message names only the deployable, check ids, the version, a short commit, what serves now, the recovery
documents, and the run. The script always exits 0: a notification that cannot be sent prints a warning without the
webhook URL, so it can neither fail a job nor hide the failure it reports.
"""

import argparse
import http.client
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request


WEBHOOK = re.compile(r"https://(discord|discordapp)\.com/api/webhooks/[0-9]+/[A-Za-z0-9_-]+", re.ASCII)
RUN_URL = re.compile(r"(https://[A-Za-z0-9.-]+/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)/actions/runs/[0-9]+(/attempts/[0-9]+)?",
                     re.ASCII)
DOC_PATH = re.compile(r"[A-Za-z0-9_.-]+(/[A-Za-z0-9_.-]+)*(#[a-z0-9-]+)?", re.ASCII)
DEPLOYABLE = re.compile(r"[A-Za-z0-9][A-Za-z0-9 ()-]{0,59}", re.ASCII)
VERSION = re.compile(r"[0-9]+\.[0-9]+\.[0-9]+", re.ASCII)
COMMIT = re.compile(r"[0-9a-f]{7,40}", re.ASCII)
CHECK_ID = re.compile(r"[a-z0-9][a-z0-9-]{0,39}", re.ASCII)
NOTE = re.compile(r"[A-Za-z0-9 ,.()'-]{1,200}", re.ASCII)
ATTEMPTS = 2
TIMEOUT_SECONDS = 15
RETRY_DELAY_SECONDS = 2


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


# No proxy and no redirect: the request goes to the validated address or nowhere.
OPENER = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect())


class Parser(argparse.ArgumentParser):
    """Reports wrong usage without echoing the arguments."""

    def error(self, message):
        self.exit(2)


class Refused(Exception):
    """The notification cannot be built from these inputs; the message says why, without values."""


def open_url(request, timeout):
    return OPENER.open(request, timeout=timeout)


def warn(text):
    print(f"::warning::{text}")


def checks(raw):
    seen = []
    for item in raw.split(","):
        item = item.strip()
        if CHECK_ID.fullmatch(item) and item not in seen:
            seen.append(item)
    return seen[:20]


def doc_link(repository, value, name):
    if not DOC_PATH.fullmatch(value) or ".." in value.split("/"):
        raise Refused(f"--{name} is not a repository document path.")
    return f"{repository}/blob/master/{value}"


def results(raw):
    return [item.strip() for item in raw.split(",")]


def run_level(env):
    """(headline, live now) for a run stopped outside the deploy job's own report, or None in step-level mode."""
    prior, deploy_job = env.get("PRIOR_RESULTS", "").strip(), env.get("DEPLOY_JOB_RESULT", "").strip()
    if not prior and not deploy_job:
        return None
    nothing = "the previous deployment, nothing was deployed"
    if "failure" in results(prior):
        return "failed before the deploy job", nothing
    if "cancelled" in results(prior):
        return "cancelled before the deploy job", nothing
    if deploy_job == "cancelled":
        return "cancelled or timed out in the deploy job", "unconfirmed, check the service"
    if deploy_job == "failure":
        return "failed in the deploy job", "unconfirmed, check the service"
    return "stopped", "unconfirmed, check the service"


def step_level(env, failed):
    """(headline, rollback line or None, live now, rolled back) from the deploy job's own step results."""
    deploy = env.get("DEPLOY_OUTCOME", "").strip()
    rollback = env.get("ROLLBACK_OUTCOME", "").strip()
    after = env.get("AFTER_ROLLBACK", "").strip()

    if deploy == "failure":
        headline = "deploy failed"
    elif failed:
        headline = "verification failed"
    elif deploy == "success":
        headline = "failed after the deploy step"
    else:
        headline = "failed before the deploy step"

    rolled_back = rollback == "rolled-back"
    rollback_line = None
    if rolled_back:
        rollback_line = {
            "success": "Rolled back and healthy.",
            "failure": "Rolled back and still failing.",
        }.get(after, "Rolled back, not verified.")
    elif rollback == "failed":
        rollback_line = "Rollback failed."
    elif rollback.startswith("skipped:"):
        reason = rollback.removeprefix("skipped:")
        rollback_line = f"Not rolled back: {reason if CHECK_ID.fullmatch(reason) else 'unknown reason'}."

    if rolled_back:
        live = {
            "success": "the previous version",
            "failure": "the previous version, which is failing its checks",
        }.get(after, "the previous version, unverified")
    elif rollback == "failed":
        live = "unconfirmed, check the service"
    elif "traffic-pinned" in failed:
        live = "the revision pinned earlier by hand. The new revision is ready and receives no traffic"
    elif deploy == "success":
        live = "the new deployment"
    elif deploy in ("", "skipped"):
        live = "the previous deployment"
    else:
        live = "unconfirmed, the deploy step did not succeed"
    return headline, rollback_line, live, rolled_back


def message(args, env):
    if not DEPLOYABLE.fullmatch(args.deployable):
        raise Refused("--deployable has unexpected characters.")
    if args.version and not VERSION.fullmatch(args.version):
        raise Refused("--version is not MAJOR.MINOR.PATCH.")
    if not COMMIT.fullmatch(args.commit):
        raise Refused("--commit is not a commit hash.")
    run = RUN_URL.fullmatch(args.run_url)
    if not run:
        raise Refused("--run-url is not a workflow run address.")
    if args.rollback_note and not NOTE.fullmatch(args.rollback_note):
        raise Refused("--rollback-note has unexpected characters.")
    repository = run.group(1)
    first = doc_link(repository, args.recover_first, "recover-first")
    second = doc_link(repository, args.recover_second, "recover-second")

    stopped = run_level(env)
    if stopped:
        (headline, live), failed, rollback_line, rolled_back = stopped, [], None, False
    else:
        failed = checks(env.get("FAILED_CHECKS", ""))
        headline, rollback_line, live, rolled_back = step_level(env, failed)

    lines = [f"**{args.deployable}: {headline}.**"]
    if failed:
        lines.append(f"Checks: {', '.join(failed)}.")
    identity = f"Commit {args.commit[:7]}."
    if args.version:
        identity = f"Version {args.version}. {identity}"
    lines.append(identity)
    if rollback_line:
        lines.append(rollback_line)
    lines.append(f"Live now: {live}.")
    if rolled_back and args.rollback_note:
        lines.append(args.rollback_note)
    lines.append(f"Recover: 1. hotfix <{first}> 2. manual rollback <{second}>")
    lines.append(f"Run: <{args.run_url}>")
    return "\n".join(lines)


def deliver(url, text):
    body = json.dumps({"content": text, "allowed_mentions": {"parse": []}}).encode()
    status = "no response"
    for attempt in range(ATTEMPTS):
        if attempt:
            time.sleep(RETRY_DELAY_SECONDS)
        request = urllib.request.Request(url, data=body, method="POST", headers={
            "Content-Type": "application/json",
            "User-Agent": "braindance-deploy-notify",
        })
        try:
            with open_url(request, TIMEOUT_SECONDS) as response:
                if 200 <= response.status < 300:
                    return None
                status = f"HTTP {response.status}"
        except urllib.error.HTTPError as error:
            status = f"HTTP {error.code}"
            error.close()
        except (OSError, ValueError, http.client.HTTPException):
            # URLError, timeouts and TLS errors are OSError; an answer http.client cannot parse is HTTPException.
            # Their text can name the host, so it is not printed.
            status = "no response"
    return status


def parser():
    parse = Parser(description=__doc__.splitlines()[0])
    parse.add_argument("--deployable", required=True)
    parse.add_argument("--version", default="")
    parse.add_argument("--commit", required=True)
    parse.add_argument("--run-url", required=True)
    parse.add_argument("--recover-first", required=True)
    parse.add_argument("--recover-second", required=True)
    parse.add_argument("--rollback-note", default="")
    return parse


def main(argv=None, env=None):
    env = os.environ if env is None else env
    url = env.get("DISCORD_OPS_WEBHOOK_URL", "")
    if not url:
        print("::notice::Skipping the Discord notification: DISCORD_OPS_WEBHOOK_URL is not set.")
        return 0
    if not WEBHOOK.fullmatch(url):
        warn("DISCORD_OPS_WEBHOOK_URL is not a Discord webhook URL; the notification was not sent.")
        return 0
    try:
        args = parser().parse_args(argv)
        text = message(args, env)
    except SystemExit:
        warn("The Discord notification was not sent: its arguments are incomplete.")
        return 0
    except Refused as error:
        warn(f"The Discord notification was not sent: {error}")
        return 0
    status = deliver(url, text)
    if status:
        warn(f"The Discord notification was not delivered ({status}).")
    else:
        print("Sent the failure notification.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
