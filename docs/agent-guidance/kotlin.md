# Kotlin, Android, and Multiplatform

- Keep platform APIs out of common sources. Use small interfaces or
  `expect`/`actual` only for required platform behavior.
- Apply guidance written for one platform, such as an Android skill or
  document, only in that platform's source sets and modules. Before using it
  in common code, confirm the API in every declared target. Prefer a
  multiplatform migration path where one exists.
- Scope structured concurrency to the work's lifetime. Preserve lifecycle
  cancellation, inject dispatchers and keep blocking I/O off UI and event loops.
- In suspend code, rethrow `CancellationException` even with `runCatching` or
  broad catches. Handle expected recoverable errors, propagate unexpected ones
  and release resources. Define how overlapping requests affect state.
- Expose read-only state. Keep updates atomic and owner-controlled.
- Respect Android lifecycle, permissions and background limits. Save only
  necessary process recreation state. Never retain activities or views in
  longer-lived owners. Fix state loss by saving state, not by opting out of
  activity recreation or locking orientation.
- On Android, request a runtime permission where its feature starts, and prefer
  a system picker that needs none. Check the grant at each use instead of
  caching it. Handle denial without asking again in a loop.
- Add an R8 keep rule only for a failure reproduced in a minified build, scoped
  to the members that need it, with the reason. Never keep whole packages,
  repeat a library's own rules or switch shrinking, optimization or
  obfuscation off globally.
- Reuse Gradle wrapper, catalog and conventions. Align plugins, Kotlin, runtime,
  SDK and compiler. Check library compiler versions before upgrades. Limit opt-ins
  and verify migrations on supported targets.
- Test portable behavior in common tests and platform contracts in platform tests.
- Name each file after its single top-level class, interface or object. Nest
  sealed subtypes inside their parent. Private types used only in that file
  may stay alongside the main type.
- Negate with `!` instead of a trailing `.not()`. Give compound, null-chained
  or multi-line conditions a named `val` before the `if` or `when`.
- When every branch of a `when` tests the same value, make it the subject:
  `when (stage)`, not `when { stage == … }`. Over a sealed type or enum, list
  the cases instead of `else` when a new one needs its own decision.
- Keep a call's only argument, or a short condition, on the same line when it
  fits: `.size(touchTarget)`, not three lines and a trailing comma.
- On Android, use core library desugaring for Java APIs newer than `minSdk`.
  Exercise newly affected paths on a `minSdk` device.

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
- In suspending code, catch `CancellationException` in its own clause before any broad `catch` and rethrow it. Review
  `runCatching` in suspend code by hand and test cancellation: detekt's `SuspendFunSwallowedCancellation` stays off
  until detekt's Kotlin can read the app's standard library (1.23.8 cannot, so the rule never reports).
