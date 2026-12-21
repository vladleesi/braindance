# Git operations

- Write concise, descriptive subjects in project style. Check instructions,
  tooling or history if unclear.
- For large changes reviewed per commit or PR, propose splits by dependency,
  never by size alone. Explain impractical splits. Each commit must build and
  pass its required checks.
- Commit regenerated artifacts separately and name the generator unless needed
  for the hand-written commit to build or pass checks. Keep lockfiles with
  corresponding manifest changes.
- Before rebuilding commits from snapshots or partial staging, replay them in
  a disposable clone. Compare the final tree with the intended tree, including
  deletions, modes and symlinks.
- Under Conventional Commits, classify the whole diff, split independent types
  where practical and mark and describe breaking changes.
- Make commits and PRs self-contained. State limitations directly. Link only
  accessible material, never ignored, local or private notes. Reserve risks
  headings for risks and rollout steps.

## Braindance

- Commit regenerated Android baseline/startup profiles in a dedicated `perf(android)` commit after the measured
  behavior or generator change. Reference the journey and source commit; both can ship in the same weekly release.
- On push-only tasks, stop after reporting the result. Fetch remote refs only by request or under an agreed workflow.
- Local commands for the CI checks a build skips:
  - Android: `connectedCheck` on the API 24, 28, 31, 34, 35, 36 and 37.0 emulators with CI's Nexus 6 profile.
  - Workflows: `uvx zizmor --offline --min-severity medium .` and
    `docker run --rm -v "$PWD":/repo -w /repo rhysd/actionlint:1.7.12 -no-color`.
  - Changed packages in `kotlin-js-store/yarn.lock` or `webApp/package-lock.json`:
    `gh api "/advisories?ecosystem=npm&affects=<name>@<version>"`.
  - Web static files, `_headers`, or the edge worker: `./gradlew :webApp:webDistribution`, then
    `python3 -B -c 'import sys; sys.path.insert(0, ".github/scripts"); import verify_web_deploy as v; v.from_distribution("webApp/build/dist/web", "0" * 40)'`.
