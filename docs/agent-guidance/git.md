# Git operations

- Use a concise, descriptive subject in the repository's adopted style. Consult
  local instructions, tooling, or relevant history when the style is unclear.
- If a change is large and the project reviews commits or pull requests
  individually, propose splitting it along dependency boundaries. Every commit
  must build and pass the checks the project runs per commit. Do not split one
  logical change only to meet a size target; report when a split is impractical.
- Commit regenerated artifacts separately and name the generator unless the
  hand-written commit needs those artifacts to build or pass checks. Keep a
  lockfile with the manifest change that requires it.
- When commits are rebuilt from saved states or partial staging, first replay
  them in a disposable clone and compare its final tree with the intended tree,
  including deletions, modes, and symbolic links.
- Under Conventional Commits, classify the whole diff. Split independent types
  where practical and mark and describe incompatible changes.
- Make commit and pull request text stand on its own for its readers. State
  limitations in the text, link only to material they can open, never to
  ignored, local, or private notes, and list only risks and rollout steps under
  a risks heading.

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
