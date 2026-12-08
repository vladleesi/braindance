---
name: verify-change
description: Select evidence for a change, assess regression risks, and report which acceptance criteria the tested candidate satisfies.
---

# Verify a change

Inspect the request, actual change, affected callers and existing checks.
For each material criterion or credible regression, identify an observation
that would distinguish success from failure. Use the least expensive boundary
that exposes it. Reuse a test only if its inputs reach that path and its
assertions would catch the failure. For fixes, compare old and new behavior
when practical.

- For authorization or sensitive flows, use isolated synthetic data. Check the
  allowed and denied results, disclosures and resulting state. A rejected
  request can still mutate a record.
- For replay, interruption or migration, inspect the downstream records or
  totals after exercising the failure on disposable state.
- For credible performance risks or claims, compare equivalent inputs, build
  mode, environment and outputs. Repeat noisy runs and report spread. Identify
  missing baselines and the limits of partial measurements.
- For packaging, exercise the installed artifact. For UI changes with a design
  reference, compare the rendered journey at affected sizes and states and
  exercise interactions and accessibility. Use applicable project or host
  runtime tools within scope.

Run applicable required checks. Map risks to observed results on the final
candidate. Distinguish regressions, baseline failures and unavailable checks.
State which decision the evidence supports and what could close material gaps.

When all required checks pass and no material issue remains, suggest one commit
subject in project style. If the user authorizes a commit, compare staged inputs
with the verified state, rerun affected checks and let required hooks run.
