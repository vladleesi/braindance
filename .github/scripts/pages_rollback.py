#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""[D3] Make the previous production deployment of the web app live again when a new one fails its checks.

`record` runs before the deployment. It reads the commit the live site names in build-info.json, the live page's asset
references, policy and entry module, and which of the checks that hold for any healthy deployment already fail against
what is live (the baseline, one attempt each). It then lists the project's production deployments through the
Cloudflare API and keeps the newest successful one built from that commit. It never fails the job. When nothing can be
recorded, it notes why.

`rollback` asks Cloudflare to make the recorded deployment live again. It declines when the live site named no commit
(the first run after this lands), when it already served the commit being deployed (a re-run), when no production
deployment of that commit was found, when every failed check already failed before the deployment, or when this job
already rolled back. Only entries whose environment is production are ever targets, so a preview or an alias never is.

The API token and account ID come from CLOUDFLARE_API_TOKEN and CLOUDFLARE_ACCOUNT_ID, go only to the Cloudflare API,
and are never printed or recorded. Nothing printed names a URL, host, token, account, project or deployment ID.
`rollback` writes `outcome=rolled-back`, `outcome=failed` or `outcome=skipped:<reason>`. Exit codes: 0 done, 1 the
rollback failed, 2 wrong usage.
"""

import dataclasses
import hashlib
import json
import os
from pathlib import Path
import re
import sys

import verify_web_deploy as web


PROJECT = re.compile(r"[a-z0-9][a-z0-9-]{0,57}", re.ASCII)
ACCOUNT = re.compile(r"[0-9a-f]{32}", re.ASCII)
TOKEN = re.compile(r"[A-Za-z0-9_-]{20,200}", re.ASCII)
DEPLOYMENT = re.compile(r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", re.ASCII)
CHECK_ID = re.compile(r"[a-z0-9][a-z0-9-]{0,39}", re.ASCII)
DEFAULT_API = "https://api.cloudflare.com"
LIST_PAGES = 3
PER_PAGE = 25
RECORD_DEADLINE_SECONDS = 60
ROLLBACK_DEADLINE_SECONDS = 60


class Declined(Exception):
    """Nothing to roll back to. The message is the reason."""


def credentials(env):
    token, account = env.get("CLOUDFLARE_API_TOKEN", ""), env.get("CLOUDFLARE_ACCOUNT_ID", "")
    if not TOKEN.fullmatch(token) or not ACCOUNT.fullmatch(account):
        raise web.UsageError("CLOUDFLARE_API_TOKEN and CLOUDFLARE_ACCOUNT_ID must be set.")
    return token, account


def project_name(value):
    if not isinstance(value, str) or not PROJECT.fullmatch(value):
        raise web.UsageError("--project has an unexpected format.")
    return value


def deployments_url(api, account, project):
    return f"{api}/client/v4/accounts/{account}/pages/projects/{project}/deployments"


def api_json(api_request):
    """The `result` of a successful Cloudflare API answer, or None."""
    try:
        answer = api_request()
    except (web.Unreachable, web.OutOfTime):
        return None
    body = web.json_body(answer)
    if answer.status != 200 or not isinstance(body, dict) or body.get("success") is not True:
        return None
    return body


def production_target(api, token, account, project, commit, deadline):
    """The ID of the newest successful production deployment built from `commit`. Raises Declined without one."""
    headers = {"Authorization": f"Bearer {token}", "Accept": "application/json"}
    matches = []
    for page in range(1, LIST_PAGES + 1):
        url = f"{deployments_url(api, account, project)}?env=production&page={page}&per_page={PER_PAGE}"
        body = api_json(lambda url=url: web.request(url, headers, deadline))
        result = body.get("result") if body else None
        if not isinstance(result, list):
            raise Declined("deployments-unreadable")
        for entry in result:
            if not isinstance(entry, dict):
                continue
            stage = entry.get("latest_stage") if isinstance(entry.get("latest_stage"), dict) else {}
            trigger = entry.get("deployment_trigger") if isinstance(entry.get("deployment_trigger"), dict) else {}
            metadata = trigger.get("metadata") if isinstance(trigger.get("metadata"), dict) else {}
            if (
                entry.get("environment") == "production"
                and stage.get("name") == "deploy" and stage.get("status") == "success"
                and metadata.get("commit_hash") == commit
                and isinstance(entry.get("id"), str) and DEPLOYMENT.fullmatch(entry["id"])
                and isinstance(entry.get("created_on"), str)
            ):
                matches.append(entry)
        info = body.get("result_info") if isinstance(body.get("result_info"), dict) else {}
        total = info.get("total_pages")
        if len(result) < PER_PAGE or (isinstance(total, int) and page >= total):
            break
    if not matches:
        raise Declined("no-earlier-production-deployment")
    # Several deployments of one commit (a re-run, say): the newest successful one is what was serving.
    return max(matches, key=lambda entry: entry["created_on"])["id"]


def live_deployment(site):
    """What the live site serves: its commit, page assets, policy and entry module. Raises Declined when unknown."""
    try:
        info = web.json_body(site.get("/build-info.json"))
        shell = site.get("/")
    except (web.Unreachable, web.OutOfTime):
        raise Declined("previous-unidentified") from None
    commit = info.get("commit") if isinstance(info, dict) else None
    if not isinstance(commit, str) or not web.COMMIT.fullmatch(commit) or shell.status != 200:
        # The first run after this lands: production had no build-info.json yet.
        raise Declined("previous-unidentified")
    text = shell.text()
    entry, page_policy = web.entry_module(text), web.policy(text)
    if not entry or page_policy is None:
        raise Declined("previous-unidentified")
    try:
        module = site.get(entry)
    except (web.Unreachable, web.OutOfTime):
        raise Declined("previous-unidentified") from None
    if module.status != 200:
        raise Declined("previous-unidentified")
    return {"commit": commit, "assets": web.asset_references(text), "policy": page_policy, "entry": entry,
            "entry_sha256": hashlib.sha256(module.body).hexdigest()}


def recorded(base, dist, deploying, project, api, env):
    """The record for the live site and its deployment. Every failure to read something becomes a state."""
    deadline = web.Deadline(RECORD_DEADLINE_SECONDS)
    site = web.Site(base, "production", deadline)
    expected = web.from_distribution(dist, deploying)
    try:
        live = live_deployment(site)
        if live["commit"] == deploying:
            # A re-run of a deployment that already went live: rolling back would only undo it.
            raise Declined("same-deployment")
    except Declined as reason:
        return {"state": str(reason), "baseline_failed": []}
    # One attempt each: a site that is failing before the deployment should not delay it. The live game page names
    # the live entry module, not the new one.
    baseline = web.run_group(site, dataclasses.replace(expected, entry=live["entry"]), list(web.GENERIC_CHECKS),
                             attempts=1, delay=0)
    web.report(baseline, prefix="baseline ")
    record = {"state": "recorded", "live": live, "baseline_failed": web.failed_ids(baseline)}
    try:
        token, account = credentials(env)
        record["target"] = production_target(api, token, account, project, live["commit"], deadline)
    except Declined as reason:
        record["state"] = str(reason)
    except web.UsageError:
        record["state"] = "cloudflare-unconfigured"
    return record


def read_record(path):
    try:
        record = json.loads(Path(path).read_text(encoding="utf-8"))
    except (OSError, UnicodeDecodeError, ValueError):
        return None
    return record if isinstance(record, dict) else None


def write_record(path, record):
    with os.fdopen(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600), "w", encoding="utf-8") as out:
        json.dump(record, out)


def decline(record, failed):
    """The reason not to roll back, or None to go ahead."""
    if record is None:
        return "previous-unknown"
    if record.get("rolled_back"):
        return "already-rolled-back"
    state = record.get("state")
    if state != "recorded":
        return state if isinstance(state, str) and CHECK_ID.fullmatch(state) else "previous-unknown"
    target, baseline = record.get("target"), record.get("baseline_failed")
    if not isinstance(target, str) or not DEPLOYMENT.fullmatch(target) or not isinstance(baseline, list):
        return "previous-unknown"
    if not failed:
        return "no-failed-checks"
    if not set(failed) - set(baseline):
        return "not-a-regression"
    return None


def rollback(api, token, account, project, target):
    url = f"{deployments_url(api, account, project)}/{target}/rollback"
    headers = {"Authorization": f"Bearer {token}", "Accept": "application/json", "Content-Type": "application/json"}
    deadline = web.Deadline(ROLLBACK_DEADLINE_SECONDS)
    body = api_json(lambda: web.request(url, headers, deadline, method="POST", body=b""))
    return body is not None


def parser():
    parse = web.Parser(description=__doc__.splitlines()[0])
    commands = parse.add_subparsers(dest="command", required=True, parser_class=web.Parser)
    record = commands.add_parser("record", help="note the live deployment and the baseline")
    record.add_argument("--base-url", required=True)
    record.add_argument("--dist", required=True)
    record.add_argument("--expect-commit", required=True, help="the commit being deployed")
    record.add_argument("--out", required=True)
    back = commands.add_parser("rollback", help="make the recorded deployment live again")
    back.add_argument("--record", required=True)
    back.add_argument("--failed", default="")
    for command in (record, back):
        command.add_argument("--project", required=True)
        command.add_argument("--api-base", default=DEFAULT_API)
    return parse


def run_record(args, env):
    """Never fails the job: whatever goes wrong, including wrong usage, ends as a state a rollback declines on."""
    try:
        base = web.base_url(args.base_url)
        api = web.base_url(args.api_base, "--api-base")
        project = project_name(args.project)
        if not web.COMMIT.fullmatch(args.expect_commit):
            raise web.UsageError("--expect-commit must be a full commit hash.")
        record = recorded(base, args.dist, args.expect_commit, project, api, env)
    except web.UsageError as error:
        print(f"::warning::{error}")
        record = {"state": "record-failed", "baseline_failed": []}
    except Exception:  # noqa: BLE001 - must never stop the production deploy, and logging could print an identifier
        # Last resort: this step must never stop the deployment. A later rollback declines with record-failed.
        record = {"state": "record-failed", "baseline_failed": []}
    try:
        write_record(args.out, record)
    except OSError:
        record["state"] = "record-failed"
    state = record["state"]
    print("Recorded the live deployment." if state == "recorded" else f"Nothing to roll back to: {state}.")
    return 0


def run_rollback(args, env):
    api = web.base_url(args.api_base, "--api-base")
    project = project_name(args.project)
    failed = sorted({item.strip() for item in args.failed.split(",") if CHECK_ID.fullmatch(item.strip())})
    record = read_record(args.record)
    reason = decline(record, failed)
    if reason:
        print(f"Not rolled back: {reason}.")
        web.write_output(outcome=f"skipped:{reason}")
        return 0
    token, account = credentials(env)
    # Marked before the attempt, so this job can never roll back a second time.
    record["rolled_back"] = True
    try:
        write_record(args.record, record)
    except OSError:
        print("::error::The rollback did not start: its record could not be marked.")
        web.write_output(outcome="failed")
        return 1
    if not rollback(api, token, account, project, record["target"]):
        print("::error::The rollback failed: Cloudflare did not accept it. Roll back by hand in the Pages project's "
              "deployment history.")
        web.write_output(outcome="failed")
        return 1
    print("Rolled back: the previous production deployment is live again.")
    web.write_output(outcome="rolled-back")
    return 0


def main(argv=None, env=None):
    env = os.environ if env is None else env
    words = sys.argv[1:] if argv is None else argv
    try:
        args = parser().parse_args(argv)
    except SystemExit as stop:
        if stop.code and words and words[0] == "rollback":
            web.write_output(outcome="failed")
        if stop.code and words and words[0] == "record":
            print("Nothing to roll back to: record-failed.")
            return 0
        return 2 if stop.code else 0
    try:
        if args.command == "record":
            return run_record(args, env)
        return run_rollback(args, env)
    except web.UsageError as error:
        print(f"::error::{error}", file=sys.stderr)
        if args.command == "rollback":
            web.write_output(outcome="failed")
        return 2


if __name__ == "__main__":
    sys.exit(main())
