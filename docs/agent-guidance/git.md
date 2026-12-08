# Git operations

- Use a concise, descriptive subject in the repository's adopted style. Consult
  local instructions, tooling, or relevant history when the style is unclear.
- If a change is large and the project reviews commits or pull requests
  individually, propose splitting it along dependency boundaries. Every commit
  must build and pass the checks the project runs per commit. Do not split one
  logical change only to meet a size target; report when a split is impractical.
- Commit regenerated artifacts (profiles, snapshot baselines, generated code) apart
  from hand-written changes and name the generator, unless the hand-written commit
  needs them to build or pass checks. Keep a lockfile with the manifest change
  that requires it.
- Under Conventional Commits, classify the whole diff. Split independent types
  where practical and mark and describe incompatible changes.

## Braindance

- Commit regenerated Android baseline/startup profiles in a dedicated `perf(android)` commit after the measured
  behavior or generator change. Reference the journey and source commit; both can ship in the same weekly release.
- On push-only tasks, stop after reporting the result. Fetch remote refs only by request or under an agreed workflow.
