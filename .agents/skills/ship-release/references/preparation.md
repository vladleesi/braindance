# Prepare or assess a candidate

Read the trusted release guide, scripts and workflow triggers on the production
revision. Inspect candidate changes to them. Identify versioning, build scheme,
target tip, promotion method, environments, approvals and downstream jobs.
Compare documented gates with live protections and actual checks through
deployment. Report discrepancies and hold affected actions until safe and
authorized.

Compare target contents and history with the candidate and production.
Account for unreleased work. Check existing branches, requests, tags, artifacts
and runs before creating anything. Resume matching work and investigate
conflicting identities.

Read [changelog](changelog.md) and rewrite the version's entry with it, even
when the entry is complete. In a read-only assessment, report notes that still
need the rewrite as a missing gate. Check version and build metadata, examples,
links and migration instructions. In authorized preparation, update this other
material only where it is inaccurate or incomplete.
Apply the PR template to the existing release request or open one if needed
and authorized. Preserve human notes and the scope of sign-offs. Explain
what changes, why it matters, risks, rollout steps and validation results.
Put engineering evidence in the review.

Use project gates and `verify-change` when available. Tie each check and
sign-off to the revision or artifact and environment. Inspect check sources
and results on the head, test merge or queued revision. Include required
staging, device, manual and upgrade checks. Explain material skips and
distinguish missing, pending, failed and inapplicable gates.
