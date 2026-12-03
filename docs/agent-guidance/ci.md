# CI workflows

- Distinguish introduced, pre-existing, and infrastructure failures. Avoid redundant
  polling, unchanged checks, unbounded retries, and unrelated fixes.
- Pin supported toolchains and restore dependencies reproducibly. Key caches by
  relevant inputs; support misses. Set timeouts; cancel obsolete checks without
  interrupting releases requiring serialization.

## Braindance

- Reference GitHub Actions with readable release tags, such as `actions/checkout@v7`. Never pin actions to commit SHAs.

## Validation and promotion

- For verification, inspect checks and report status. For fixes, investigate, validate locally, and within authorization
  push and monitor until green or blocked. Account for any release or deployment the push triggers.
- Check pull requests and each published/deployed revision. Where practical, build
  once and promote the checked artifact; never substitute an unchecked branch tip
  or another commit's status.
- Minimize CI permissions and secrets; separate untrusted contribution checks from
  privileged publication. Never execute untrusted checkouts or artifacts with
  privileged `pull_request_target` or `workflow_run` credentials.
- Pass untrusted event values as data arguments or quoted environment variables
  without shell evaluation or ambiguous option parsing. Disable unneeded persisted
  checkout credentials.
- Review the source and update diff for external actions and reusable workflows. Use verified full commit SHAs for
  external reusable workflows in privileged jobs; the readable-tag policy above applies to GitHub Actions.
