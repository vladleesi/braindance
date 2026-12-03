# Agent workflow

- For investigations, trace the affected callers, configuration, and tests. Check
  installed versions and primary docs for uncertain version-sensitive APIs, and
  retain relevant failures and exit status. Revalidate when evidence or scope
  changes. When repeated attempts do not converge, stop and report what you
  tried, the evidence, and the options rather than widening scope.
- For interruptible work, record the objective, constraints, decisions, checks,
  failed approaches, and next action in the plan, issue, or pull request the task
  already uses. Create no new state files unless asked.
- For change reviews, inspect the actual diff and affected callers. Report
  actionable issues caused by the changes, including indirect breakage; exclude
  unrelated pre-existing issues unless requested. Verify findings against code
  or checks, merge duplicates, and give each a location, trigger, and impact.
  Report no findings when none qualify.
