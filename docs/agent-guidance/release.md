# Versioning and releases

- Where SemVer 2.0.0 is adopted, classify the declared public API from `1.0.0`:
  MAJOR for incompatible changes, MINOR for compatible additions/deprecations,
  PATCH for compatible fixes. Reset lower components on MAJOR/MINOR increments;
  `0.y.z` offers no stable API guarantee. Document user-visible changes and migrations.
- Where the project uses SemVer pre-releases, apply the leading-zero restriction
  to numeric pre-release identifiers. Build metadata does not affect precedence.

## Weekly frontend releases

- Follow `docs/releases.md` for branch preparation, changelog grouping, candidate checks, publication and recovery.
  Keep one active weekly release branch. Accumulate user-visible notes under `## Unreleased`. Finalize them at weekly
  review; preserve published entries. Update the shared version, build number and README link once when preparing the branch.
- Keep Android, iOS and Web on `version.xcconfig`. Change the version or release automation only within authorization.
  The private API releases separately. Preserve its public contract and client request compatibility.

## Release integrity

- Inspect and follow versioning, tag, release, changelog, and publication conventions.
  Introduce/change them or release automation only with user approval; suggest absent
  conventions only with a relevant, briefly explained benefit. Increment versions
  only under existing policy or explicit authorization.
- Before publishing, verify project-required checks and artifacts for the intended
  release revision. Verify that the published identifier resolves to that revision.
- Preserve published tags, notes, and assets. Correct via a new release unless changing published history is explicitly authorized.
