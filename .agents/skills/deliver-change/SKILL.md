---
name: deliver-change
description: Take ownership of a requested repository change from requirements through implementation and verification. Use when the user wants a completed change and wants to settle material choices in one round.
---

# Deliver a change

## Find out what done means

Read the request and applicable trusted project instructions. Trace the ordinary
entry point to the affected callers, state and tests. Consult recent changes or
recorded decisions where they explain the contract. Stop exploring when you can
distinguish what the repository settles from what the user must decide.

Keep one working specification in context, or in the plan the task already uses.
For each outcome, identify who depends on it, what they do, what they should
observe, and what evidence would distinguish success from the current behavior.
Include existing guarantees and credible failure cases. For example, retrying a
partly completed import should leave the downstream total correct. Reuse coverage
that would catch the regression. Consider privacy, permissions, old clients and
data, performance, accessibility or rollout where they change the criteria.
One sentence can be enough for a small change.

## Settle material choices once

If the request and repository settle the outcome, proceed. Otherwise ask the
remaining user-owned questions together before implementing. For each, explain
what the answer changes and recommend a default when the evidence supports one.
Include foreseeable side effects that need authorization. Use the host's question
facility or a single chat message. Wait for answers that affect the work.

Fold the answers into the same criteria and proceed without another plan sign-off
unless the host requires one. Choose routine, reversible implementation details
yourself. Reopen a decision only if new evidence materially changes the outcome,
scope or authority, or exposes a blocker only the user can resolve.

## Implement and verify

Follow the agreed behavior through the project's normal entry points and affected
layers. Preserve unrelated work. Use the host's editing and command tools for
in-scope changes, builds, tests and troubleshooting. Task authorization and tool
approval are distinct. Use the host's approval flow when required and finish
independent work while a decision or environment is unavailable.

After implementation, hand the verifier the acceptance criteria, changed paths,
highest risks, and checks already run with their results and the state they covered.
Use the installed `verify-change` skill by its advertised name when the host can
invoke it. Otherwise, where permitted, read its trusted `SKILL.md` and follow it
in the current context. Respect invocation and access restrictions. If unavailable,
verify the criteria directly with project tools and disclose the missing workflow.
Fix recoverable failures and rerun affected checks. Reuse results that still cover
the final change. If a required runtime is missing, carry that finding forward,
run the strongest available partial check and leave the native result open.
Retry when the prerequisite changes.

## Close the loop

Map each agreed outcome to the change that delivers it and the command, test
result or observation that establishes it. Combine criteria supported by the same
evidence. State material assumptions and any failed or skipped check, its reason,
and the behavior left uncertain. Continue until the criteria are met or no
authorized step can advance the remainder. For a blocker, identify the attempted
check or action, what succeeded independently, and the smallest user-only action
or environment change that would unblock it. Preserve the verifier's closing
commit suggestion when its success conditions hold.

For host-specific questions, see [host capabilities and permissions](references/hosts.md).
