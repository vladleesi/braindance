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
- In change reviews, verify introduced issues against the diff and affected
  callers, including indirect breakage. Give each distinct finding a location,
  trigger and impact. Report no findings when none qualify.
