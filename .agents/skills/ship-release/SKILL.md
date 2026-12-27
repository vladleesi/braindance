---
name: ship-release
description: Improve a changelog for its readers, prepare a release or its pull request, assess readiness, ship an authorized release, or resume and verify publication. Always rewrites the version's notes before a release is dated, merged or published. Use for any one of these. Skip for ordinary commits and feature pull requests.
---

# Ship a release

Identify the requested stage, target and channel. Follow trusted project
instructions. Compare the exact candidate with the last published or deployed
revision for each affected channel. Account for hotfixes and backports.
Check for implicit commits, pushes, deployments and notifications before
running release tools.

## Improve the notes before every release

This step is required for every release, also when the request says only to
ship or merge. Before you date, finalize, merge, tag or publish, read
[changelog](references/changelog.md) and rewrite the version's whole entry with
it. Complete notes and a passing format check do not replace the rewrite. Then
show the user the new text and what you cut or merged. Do not ship while this
step is missing. Skip it only if this same entry already had the rewrite and
has not changed since. Leave published entries as they are.

## Follow the stage

Read the matching guidance **before** each stage.

- For changelogs or release notes, read [changelog](references/changelog.md).
  For notes alone, update the requested draft and stop there.
- For release preparation, a release PR or a readiness assessment, read
  [preparation](references/preparation.md). Keep assessments read-only.
- Before any promotion or publication, follow preparation. For shipment,
  recovery or verification, read [publication](references/publication.md).
  Resume at the first unfinished step.

An explicit request to ship covers ordinary steps and known side effects of
the established path, subject to project policy, sign-offs and runtime
permissions. Clarify material uncertainty about the target, authority or
consequences. Stop at the requested boundary and report what remains.
