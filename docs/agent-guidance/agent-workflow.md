# Agent workflow

- For uncertain version-sensitive behavior, check installed versions and primary
  docs. Retain failures and exit status. Reassess when evidence changes. If
  attempts stop converging, report evidence and options before widening scope.
- Copy identifiers such as commit hashes, resource IDs, and versions from tool
  output into commands and reports. Never retype, extend, or complete them from
  memory.
- For interruptible work, record the objective, constraints, decisions, checks,
  failed approaches, and next action in the plan, issue, or pull request the task
  already uses. Create no new state files unless asked.
- Keep checkpoints, snapshots, and backups that a later step relies on until the
  work they record is committed. Never let rotation or cleanup remove them.
- In change reviews, verify introduced issues against the diff and affected
  callers, including indirect breakage. Give each distinct finding a location,
  trigger and impact. Report no findings when none qualify.
- For pinned `vladleesi/agent-guidelines` imports, use the `agentGuidelines`
  section of local Git config. Check on first use and every 30 days unless
  `updates=off`. Skip if access needs a prompt or state is unclear or unwritable.
  Save today's UTC date (`YYYY-MM-DD`) as `lastCheck` before each attempt.
- Read GitHub's latest stable release metadata without credentials or project
  data. Skip failures quietly. Compare `vMAJOR.MINOR.PATCH` numerically.
  If newer than the pin and any `lastOffered`, save the tag as `lastOffered`
  and ask once with both versions and a release link. On decline, set
  `updates=off` and report if saving fails.
- On approval, verify the tag and checkout against a trusted full commit SHA
  before running upstream code or editing. Follow the release's import or sync
  procedure. Preserve selection, scope and overrides. Update the pin and verify.
