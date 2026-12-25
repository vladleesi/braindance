---
name: ship-release
description: Write a changelog, prepare a release or its pull request, assess readiness, ship an authorized release, or resume and verify publication. Use for any one of these. Skip for ordinary commits and feature pull requests.
---

# Ship a release

Identify the requested stage, target and channel. Follow trusted project
instructions. Compare the exact candidate with the last published or deployed
revision for each affected channel. Account for hotfixes and backports.
Check for implicit commits, pushes, deployments and notifications before
running release tools.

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
