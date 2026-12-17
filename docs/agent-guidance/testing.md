# Testing and validation

- Focus on changed behavior. Broaden checks for shared APIs, packaging or platform
  changes. For docs alone, review links, examples and diffs unless more is required.
- Test observable success, boundary and failure cases. When practical, probe the
  riskiest case before and after changes, reproduce bugs and add regression tests.
  Confirm failure causes and check for them across affected paths and integrations.
- For stateful changes, test distinct results, next states and side effects by
  starting state and event order, including late results after edits or cancellation.
- Mock external boundaries where useful. Keep integration tests for serialization,
  persistence, framework behavior and contracts. Check project-owned service fakes
  against isolated real instances via shared tests or sanitized fixtures refreshed
  on contract changes. Include omissions, errors and paging where relevant.
- Test across language, process and build boundaries through the built artifact
  as consumers use it. Cover value identity, notifications, unsubscribing, disposal,
  nulls and errors.
- In a disposable copy, prove each new test fails for a named deliberate fault.
  Report missed faults and why they are unreachable or covered elsewhere.
- Run CI-equivalent checks and full builds of changed modules in a clean copy of
  tracked and unignored files without local credentials or ignored configuration.
- Await asynchronous state before asserting. Treat CI-only failures as races
  until disproved. In a disposable copy, delay the suspected step to reproduce
  the failure locally and verify the fix under that delay. Never retry to pass.
- Before checking a deployment, confirm the environment permits the planned
  checks, including access and CORS. Run them at user-facing addresses and
  verify each serves the revision under test.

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
