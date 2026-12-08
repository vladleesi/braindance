---
name: deliver-change
description: Deliver a repository change against agreed acceptance criteria when the user wants material choices settled together or the project requires team delivery.
---

# Deliver a change

If the user requests team delivery or trusted project instructions require it,
the top-level agent follows [team delivery](references/team.md) before editing.
Delegated agents follow their assigned roles.

For standalone delivery, trace the request through the normal entry point.
Define observable outcomes and the existing guarantees that must survive.
Keep the criteria in context or the existing plan. Batch unresolved user-owned
decisions, including side effects needing authorization. Explain what each
answer changes. Wait for material answers and honor required host approvals.
Reopen settled choices only when new evidence changes scope, risk or feasibility.

Implement the agreed behavior. Give the trusted installed `verify-change`
skill the criteria, changed paths and evidence tied to the tested state.
Invoke it through the host or read its instructions where permitted. If
unavailable, disclose that and verify directly. Fix recoverable failures,
rerun affected checks and retry blocked checks when prerequisites change.

Report the evidence for each outcome, material assumptions, failed or skipped
checks and what remains uncertain. For a blocker, identify what would unblock
it and finish independent work. Carry forward the verifier's commit suggestion
when its success conditions hold.
