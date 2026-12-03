# Git operations

- Use a concise, descriptive subject in the repository's adopted style. Consult
  local instructions, tooling, or relevant history when the style is unclear.
  Changes to commit enforcement or release automation require authorization.
- Split changes larger than about 400 hand-written lines or 20 files into
  self-contained commits that each pass checks, ordered by dependency (e.g., tokens,
  then shared components, then screens). Report when a change cannot be split.
- Commit regenerated artifacts (profiles, snapshot baselines, generated code) apart
  from hand-written changes, naming the generator. Keep a lockfile with the manifest
  change that requires it.
- Commit regenerated Android baseline/startup profiles in a dedicated `perf(android)` commit after the measured
  behavior or generator change. Reference the journey and source commit; both can ship in the same weekly release.
- Choose the type from the whole diff; split commits that need more than one type.
- Represent types and breaking-change status accurately. For incompatible changes
  under Conventional Commits, put `!` immediately before `:` (e.g., `feat(api)!:`)
  or add a `BREAKING CHANGE: <description>` footer separated by a blank line;
  either or both may be used. Describe the incompatibility.

## Commit review and push results

- Before committing, run applicable project-required checks and inspect
  the working tree, full intended diff, and all staged content. Exclude unrelated/
  accidental edits and unintended generated output; keep each commit focused on
  one logical change and follow commit conventions.
- Use the authorized Git identity and project-required metadata. Get explicit
  approval before overriding identity or adding optional attribution.
- After an authorized push, report the locally known commit hash and result.
  Treat rejected pushes as failures. Stop push-only tasks; fetch remote refs or
  monitor CI, deployments, releases, or promotions only on request or under an
  agreed workflow.
