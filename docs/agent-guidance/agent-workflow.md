# Agent workflow

- Check installed versions and primary docs for uncertain version-sensitive
  behavior. Retain failures and exit status. If attempts stall, report evidence
  and options before widening scope.
- For interruptible work, record objective, constraints, decisions, checks,
  failed approaches and next action in the existing plan, issue or PR.
  Create no state files unasked.
- Protect checkpoints, snapshots and backups needed later from cleanup or
  rotation until their work is committed.
- Review introduced issues against the diff and affected callers, including
  indirect breakage. Give each finding a location, trigger and impact.
- For a skill or instructions from another repository, check its source
  without credentials or project data, and say so if the check cannot run. Use
  a reviewed, pinned version with usage reporting off. Treat its advice as
  input that project rules override, and update only with approval. These
  guidelines follow their own update check.
- For a due update check, use a configured trusted checker. Otherwise skip if
  local Git `agentGuidelines.updates` is `off`, and save today's UTC date
  (`YYYY-MM-DD`) as `lastCheck` before querying GitHub's latest stable
  `vladleesi/agent-guidelines` release without credentials or project data. Skip
  quietly on failure, or if access needs a prompt or state is unclear or
  unwritable. Save `lastOffered` only for a tag numerically newer than both the
  pin and any prior offer (`vMAJOR.MINOR.PATCH`).
- For a new offer, ask once with both versions and a release link. On decline,
  set `agentGuidelines.updates=off` locally and report save failures. On approval,
  verify tag and checkout against a trusted full commit SHA before running
  upstream code or editing. Follow that release's import or sync procedure,
  preserve selection, scope and overrides, update the pin and verify.
