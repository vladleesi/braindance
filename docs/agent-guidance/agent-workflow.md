# Agent workflow

- For investigations, trace the affected callers, configuration, and tests. Use
  primary docs for uncertain version-sensitive APIs and retain relevant failures
  and exit status. Revalidate when evidence or scope changes.
- For interruptible work, keep the objective, constraints, decisions, checks,
  failed approaches, and next action in existing task state. Reference evidence
  where it can be found.
- For change reviews, inspect the actual diff and affected callers. Report
  actionable issues caused by the changes, including indirect breakage; exclude
  unrelated pre-existing issues unless requested. Verify findings against code
  or checks, merge duplicates, and give each a location, trigger, and impact.
  Report no findings when none qualify.
