# Testing and validation

- Test observable success, boundaries and failures. Scale extra checks to
  risk, especially for shared APIs, packaging and platform changes. Where
  practical, probe high risks before and after, reproduce bugs and add
  regression tests. Check causes across integrations and affected paths.
- Test distinct outcomes, next states and effects by initial state and event
  order, including late results after edits or cancellation.
- Replace a slow or external dependency with a fake behind an interface. Mock
  only what cannot be faked.
- Keep integration tests for serialization, persistence, frameworks and contracts.
  Check service fakes against isolated real instances via shared tests or
  sanitized fixtures refreshed on contract changes. Cover omissions, errors
  and paging where relevant.
- Test across language, process and build boundaries using the built artifact.
  Cover identity, notifications, unsubscribing, disposal, nulls and errors.
- Prove that each new test can fail. A test that failed on the old code, for the
  reason it covers, is proven: do not break the fix again. For any other new
  test, break the code on purpose in a disposable copy and name the fault. Batch
  compatible probes. Explain why missed faults are unreachable or covered elsewhere.
- While editing, run only the tests an edit can affect. When all edits are done,
  run every required check once, before you hand the work over. After a later
  edit, repeat each check whose result it could change. If unsure, repeat them all.
- Run applicable CI equivalents and full builds of changed modules in a clean
  copy of tracked and unignored files without local credentials or ignored config.
  Reuse matching results on identical final inputs where allowed.
- Await async state. Compare CI inputs, environment and timing. For suspected
  races, reproduce and verify the fix with a delayed step in a disposable copy.
  Never retry to pass.
- Before deployment checks, confirm permission, access and CORS. Verify the
  tested revision at each user-facing address and run checks there.

## Braindance

- Before calling a change done, review its edge cases and fix or report each one: repeated and rapid actions, state
  that is already set (focus, selection, playback, an open screen), slow, failed, or interrupted loads, empty or
  missing data, rotation and resizing, every platform and input (touch, mouse, keyboard, screen reader), and cleanup
  on cancellation or leaving the screen. Name the cases you could not verify and why.
- Before a broad redesign of frequently changed shared components, screens, or pages, propose screenshot coverage
  if it is absent.
- For every new rule a screen enforces, such as a length limit, a cool-down, an allowlist, or "once per tap", add a
  test that tries to break it: an empty value, a huge value, the same action twice at once, the wrong order of steps,
  and the failure of the call that follows.
