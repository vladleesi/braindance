---
name: ship-release
description: Prepare a release or its pull request, assess a candidate for shipment, ship an authorized release, or resume and verify an interrupted publication.
---

# Ship a release

Establish the requested outcome first. A readiness review is read-only. Preparation
can include updating release files and the release request within the granted scope.
An explicit request to ship covers the ordinary steps and known side effects of the
established path, subject to project policy, required sign-offs and runtime permissions.
Clarify only a material ambiguity in the target, authority or consequences.

## Identify what would ship

Read the trusted project instructions, release guide, scripts and workflow triggers
on the production revision. Inspect changes to them on the candidate. Discover the
version and build scheme, integration target, permitted merge or promotion method,
environments, approvals and downstream jobs. Check whether even a preparation
command commits, pushes, deploys or sends notifications. Compare documented gates with live
protections and the checks the workflow actually emits. A candidate can introduce
a real deployment before its proposed protection is enforced. Surface material
discrepancies and hold the affected action until its safety or authority is clear.

Find the last published or deployed revision for each affected channel, the current
target tip and the exact candidate. Compare their contents and history. Account for
production hotfixes, backports and unreleased work on the target. Check existing
branches, release requests, tags, artifacts and runs before creating anything. Resume
matching work at the first unfinished step. Investigate conflicting identities.

## Prepare the notes and review

Check version and build metadata, public examples, links and upgrade or migration
instructions. Update only what the release makes inaccurate or incomplete. Follow
the project's source of truth for notes, including fragments or generated notes.
Group related changes by user outcome. Combine duplicates and omit already shipped
fixes and commit trivia. Keep breaking changes, actions users must take, material
security or compatibility details and known limitations. Split by platform only
where behavior differs.

Where the process uses a release PR, apply its template to the existing request
or open one if needed and authorized. Preserve human notes and the scope of each
sign-off. Explain what is shipping, why it matters, the risks or rollout steps
that need attention, and the validation results.
Keep the public notes concise and put engineering evidence in the review.

## Decide whether to proceed

Use the project's checks and, if available, `verify-change` to select evidence for
security, data integrity, compatibility and credible performance risks. Identify
which journeys need staging, device, manual or upgrade checks. For each material
gate, record the revision or artifact, environment, result and evidence. Verify
the check's source and what ran against the head, test merge or queued revision.
Distinguish missing, pending, failed and legitimately inapplicable checks. Explain
each material skip. A green aggregate cannot establish an untested behavior or a
required human sign-off.

Immediately before shipping, refresh the candidate, target, approvals and gates.
If either revision moved, compare the delta, retire resolved findings and renew
affected checks or sign-offs, including any the host invalidates. Reuse evidence
that still applies. For an authorized shipment with satisfied gates, perform the
merge or promotion using the required method and an expected revision guard where
supported. For preparation or review, stop at the requested boundary and state
what remains.

## Verify what actually shipped

When publication verification is in scope, follow the resulting revision through
the existing pipeline. Check each intended destination against its tag, digest,
deployed version or delivery receipt. Report completed, failed, pending, skipped
and manual outcomes separately, with links or identifiers. A successful merge
alone is insufficient evidence of delivery.

After an interruption, reconcile destination state before retrying. A timed-out
upload or announcement may already have arrived. Use the project's recovery
procedure for only the unfinished operation on the intended revision and artifact.
Revalidate expired artifacts as required. Stop on an identity mismatch, an
unresolved gate, or a recovery action needing separate authority, such as rollback.
