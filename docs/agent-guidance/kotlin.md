# Kotlin, Android, and Multiplatform

- Use precise types, immutable values, and explicit nullability; model closed
  states with sealed hierarchies/enums. Avoid unchecked casts, unnecessary `!!`,
  and scope-function chains that obscure flow.
- Keep platform APIs out of common source sets. Use small interfaces or
  `expect`/`actual` only when shared code needs platform behavior.
- Own structured concurrency for the work's lifetime; keep blocking I/O off UI/event
  loops and inject dispatchers for substitution. Never bypass lifecycle cancellation
  with unowned scopes.
- Catch expected recoverable exceptions. Propagate cancellation and unexpected
  failures, release resources, and define overlapping requests' effects on state.
  Use `runCatching` only when each captured outcome is handled correctly.
- Expose read-only state with owner-controlled mutations and atomic updates/
  synchronization; distinguish loading, empty, success, and failure where needed.
- Respect Android lifecycle, process recreation, permissions, and background limits.
  Persist only necessary recreation state; never retain activities/views in longer-lived owners.
- Reuse Gradle wrapper, catalog, and conventions; align plugin, Kotlin, runtime, SDK,
  and compiler compatibility. Scope experimental opt-ins narrowly; verify migrations
  on supported targets.
- Test portable behavior in common tests and platform contracts in platform tests.

## Braindance

- Use explicit imports and short names in Kotlin code instead of fully qualified references.
  Use import aliases when names conflict.
- Declare external dependencies and plugin versions only in `gradle/libs.versions.toml`; use catalog aliases in
  build files. Keep the catalog's existing grouping and naming style. Do not remove unused dependencies.

- Use constructor injection for business dependencies.
- In suspending code, rethrow `CancellationException` with either `try`/`catch` or `runCatching`.
- Consider Android and iOS implications of shared or platform changes.

## Target validation

- Verify dependency/API support for every affected target and source set; compile
  affected source sets. One target's success does not establish others' compatibility.
