---
name: verify-change
description: Verify a specific change, assess regression risk, choose or run meaningful tests, substantiate a performance claim, or compare a rendered UI with its design reference.
---

# Verify a change

Start with the decision the evidence must support. Read the request and the actual
diff. Trace the changed path to the people or downstream systems that depend on it.
Identify the intended outcome and the guarantees they still rely on. Consider existing
data, callers, configuration and supported environments where they can change the
result. Inspect nearby tests and CI to see which guarantees they exercise.

## Give security, data integrity and performance the first pass

- If a trust boundary, permission or sensitive data flow changed, exercise the normal
  interface in isolation with synthetic data. Check relevant allowed, denied and
  default outcomes. Inspect the response, resulting state and any output that could
  disclose sensitive data. A denial can still leave an unauthorized write behind.
- Where an interruption, replay or migration could lose, duplicate or corrupt data,
  exercise that failure on disposable state. Inspect the records or totals the
  downstream reader actually receives.
- If the change touches a hot path, startup, responsiveness, throughput, memory or
  I/O, identify the resource and workload that matter to the caller. For a credible
  regression or an explicit performance claim, compare baseline and candidate with the
  same inputs, build mode and environment. Check that both produce the intended
  result. Use existing budgets, repeat noisy runs and report the spread. Without a
  comparable baseline, report what the measurement establishes and which comparison
  remains open. Skip benchmarking when no credible performance question remains.

## Choose the evidence

For each credible failure, weigh its impact and likelihood. Before adding a test, name
the regression and the observable result that would reveal it. Reuse existing coverage
if its inputs reach the changed path and its assertions would catch that result.
Choose the cheapest check that can answer the question. Move to a more realistic
boundary when simpler checks cannot expose the failure.

A packaging change may need the installed CLI, and a change to resource replacement
may need a plan against representative infrastructure state. For a bug fix, run the
same check against the old and changed behavior when practical. Keep new regression
tests deterministic. Stop adding checks when the required ones have run and further
results would not change the decision.

For UI work with a supplied design, render the changed journey and compare it with the
reference at the affected platforms, sizes and states. Exercise the interactions and
accessibility behavior the change could disturb, such as focus after a dialog closes.
A screenshot alone cannot answer that question.

## Run the checks and make the decision

Use the project's tools and required checks within the requested environment. Keep the
work focused on the change. Broader audits and deployment execution are separate
tasks.

Report each material risk with the command or observation that tested it and the
actual result. Investigate failures far enough to distinguish a regression, a known
baseline failure or an environment problem when possible. Keep unresolved failures
visible. Say whether the evidence supports the requested decision, which behavior
remains uncertain, and what further observation would resolve a material gap.

When all required checks pass and no material issue remains, end the report with
one suggested commit subject in the project's style that describes the verified change.
If the user then authorizes a commit, compare the staged change with what you
verified. Reuse passing results for unchanged inputs. Rerun only checks affected
by a change in inputs or environment, and let required commit hooks run normally.
