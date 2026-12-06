# Versioning and releases

- Where SemVer 2.0.0 is adopted, classify the declared public API from `1.0.0`:
  MAJOR for incompatible changes, MINOR for compatible additions/deprecations,
  PATCH for compatible fixes. Reset lower components on MAJOR/MINOR increments;
  `0.y.z` offers no stable API guarantee. Document user-visible changes and migrations.

## Weekly frontend releases

- Follow `docs/releases.md` for branch preparation, changelog grouping, candidate checks, publication and recovery.
  Add user-visible notes to `## Unreleased` throughout the week. Finalize at weekly review from actual changes.
  Do not generate notes from Git history. Update the shared version, build number and README link once at preparation.
- Android, iOS and Web share `version.xcconfig`, which holds exactly the version and build lines: the release tools
  reject any other content. Put other iOS settings in `iosApp/Config.xcconfig`. The private API releases separately.
  Preserve its public contract, client base URLs and request compatibility.
