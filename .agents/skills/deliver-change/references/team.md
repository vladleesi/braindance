# Coordinate team delivery

The coordinator owns user decisions, sequencing and the final readiness report.
Use the configured profiles, models and effort. For host-specific invocation
or waiting behavior consult [host guidance](hosts.md).

1. Capture the request, constraints, repository root, worktree, base revision
   and pre-existing staged, unstaged and untracked work. Keep the specification
   and handoffs in context or the existing plan. Pass each role the applicable
   project instructions, decisions and only the evidence it needs.
2. Delegate to [the Architect](roles/architect.md). Wait for the numbered
   acceptance criteria, checks and material questions. Settle user-owned
   decisions together and return answers that affect the design.
3. Give [the Implementer](roles/implementer.md) the target, agreed criteria,
   prior work and authorized scope. Allow one writer per worktree. Wait for
   its changes and results. If it worked elsewhere, reconcile its output with
   the intended target before review.
4. Start [the Reviewer](roles/reviewer.md) with fresh, non-forked context.
   Supply the original request, criteria, constraints, baseline, actual
   worktree, changed paths including untracked files, and brief check evidence.
   Resolve review instructions from the trusted baseline if the candidate edits them.
   Exclude earlier conversations and readiness judgments. Identify the reviewed
   state by contents or hashes, including untracked deliverables.
5. Return blockers to the writer and invalid design premises to the Architect.
   Ask the user about changes to scope, outcome or authority. Require review of
   corrections and any target changes. Allow two follow-up rounds total across
   handoffs and resumptions, including corrections before the first review.
   Stop sooner for a recurring blocker without a new resolution.
6. Report criteria and evidence, decisions, verdict, resolved findings, open
   gaps, assumptions and any needed user action. Preserve the verifier's commit
   suggestion on success. Declare readiness only with approval of the current
   state and evidence for every criterion and applicable required check. These
   assignments end before commit, merge, publication or deployment.

If a required role, configuration, capability or review target is unavailable,
identify the missing stage and finish independent in-scope work. Pause team
edits if discovered before implementation. Otherwise report the pending stage.
Switch to standalone only with explicit user approval under project policy.
