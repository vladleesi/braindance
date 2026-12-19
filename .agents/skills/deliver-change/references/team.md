# Coordinate team delivery

Use configured profiles, models and effort. See [host guidance](hosts.md)
for invocation and waiting. Keep criteria and handoffs in context or the existing plan.
Give each role applicable instructions, decisions and only needed evidence.
Use trusted baseline instructions if the change edits them.

1. Capture request, constraints, repository root, worktree, base revision and
   existing staged, unstaged and untracked work.
2. Ask [the Architect](roles/architect.md) for numbered criteria, checks and
   questions. Wait, settle user decisions together and relay design answers.
3. Only for high-risk changes, ask a [Reviewer](roles/reviewer.md#before-implementation)
   for probes against the baseline using the request and criteria. High-risk
   changes include those that could lose writes, duplicate charges or allow
   unauthorized access.
   Wait for probes and resolve conflicts before editing.
4. Give [the Implementer](roles/implementer.md) the target, authorized scope, prior work,
   criteria and any decision table or probes. Allow one writer per worktree.
   Await results and reconcile edits with the intended target before review.
5. Always start a [new Reviewer](roles/reviewer.md#candidate-review) in fresh,
   non-forked context. Supply the original request, criteria, constraints,
   baseline, actual worktree, changed paths (including untracked files) and
   brief check evidence. Identify the full state, including untracked
   deliverables, by contents or hashes.
   Exclude prior conversations and readiness judgments.
6. Pass each defect's trigger and violated guarantee to later roles to check
   across paths. Return blockers to the writer and faulty premises to the
   Architect. Ask the user about scope, outcome or authority changes. Re-review
   corrections and target changes. Limit follow-ups to two rounds total across
   handoffs and resumptions, including early corrections. Stop sooner for a
   repeated blocker without a new resolution.
7. Report criteria, evidence, decisions, verdict, resolved findings, gaps,
   assumptions and user actions. Relay the verifier's commit suggestion on
   success. Require approval of the current state and evidence for every
   criterion and required check before declaring readiness. Stop before
   commit, merge, publication or deployment.

If a required role, configuration, capability or review target is unavailable,
report the missing stage and finish independent in-scope work. Pause team edits
if discovered before implementation. Switch to standalone only with explicit
user approval under project policy.
