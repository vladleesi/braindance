# Kotlin, Android, and Multiplatform

- Keep platform APIs out of common source sets. Use small interfaces or
  `expect`/`actual` only when shared code needs platform behavior.
- Own structured concurrency for the work's lifetime; keep blocking I/O off UI/event
  loops and inject dispatchers for substitution. Never bypass lifecycle cancellation
  with unowned scopes.
- In suspend code, do not let `runCatching` or broad `catch` blocks swallow
  `CancellationException`; rethrow it. Catch expected recoverable exceptions,
  propagate unexpected failures, release resources, and define overlapping
  requests' effects on state.
- Expose read-only state with owner-controlled, atomic updates.
- Respect Android lifecycle, process recreation, permissions, and background limits.
  Persist only necessary recreation state; never retain activities/views in longer-lived owners.
- Reuse Gradle wrapper, catalog, and conventions; align plugin, Kotlin, runtime, SDK,
  and compiler compatibility. Scope experimental opt-ins narrowly; verify migrations
  on supported targets.
- Test portable behavior in common tests and platform contracts in platform tests.
- Declare one top-level class, interface, or object per file. Name the file
  after that type. Nest the subtypes of a sealed type inside it. A private type
  used only in that file may stay alongside the main type.
- Write each condition so it reads in one pass. Negate with `!`, not with
  `.not()` at the end of a call chain, and give a compound, null-chained, or
  multi-line condition a named `val` before the `if` or `when`.
- Before upgrading a library, check which Kotlin compiler version built it.
- On Android, use core library desugaring for Java APIs newer than `minSdk`.
  Run any code path that newly reaches those APIs on a `minSdk` device.

## Braindance

- Use explicit imports and short names in Kotlin code instead of fully qualified references.
  Use import aliases when names conflict.
- Declare external dependencies and plugin versions only in `gradle/libs.versions.toml`; use catalog aliases in
  build files. Keep the catalog's existing grouping and naming style. Do not remove unused dependencies.
- Use constructor injection for business dependencies.
- Split an older file into one type per file when a change next rewrites it.
- Keep durations as `kotlin.time.Duration` and call the `Duration` overloads, such as `delay(350.milliseconds)` and
  `advanceTimeBy(1.seconds)`, not the `Long` millisecond ones. Convert to a number only for an API that takes one, such
  as Compose's `tween(durationMillis)`, and name that constant with its unit (`FADE_MILLIS`). Fix deprecation warnings
  in test code as in app code.
- In suspending code, catch `CancellationException` in its own clause before any broad `catch` and rethrow it. Detekt's
  `SuspendFunSwallowedCancellation` stays off because it cannot work here: detekt 1.23.8 analyzes with Kotlin 2.0, which
  cannot read the standard library of the app's Kotlin 2.4, so `runCatching` never resolves and the rule never reports
  (checked with a probe: calls to the project's own functions resolve, calls to the standard library do not). Review
  `runCatching` in suspend code by hand until detekt's Kotlin catches up, and test cancellation instead.
