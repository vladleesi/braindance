# Testing and validation

- Focus additional checks on changed behavior; broaden for shared APIs, packaging,
  or platform changes. Docs-only edits normally need link, example, and diff review
  unless project policy requires more.
- Test observable success, boundary, and failure contracts, not incidental structure.
  Reproduce bugs and add regression tests when practical; cover shared causes and
  affected integrations beyond the symptom.
- Mock external boundaries where appropriate; retain integration coverage for
  serialization, persistence, framework behavior, and contracts mocks can hide.

## Braindance

- Before calling a change done, review its edge cases and fix or report each one: repeated and rapid actions, state
  that is already set (focus, selection, playback, an open screen), slow, failed, or interrupted loads, empty or
  missing data, rotation and resizing, every platform and input (touch, mouse, keyboard, screen reader), and cleanup
  on cancellation or leaving the screen. Name the cases you could not verify and why.
- Before a broad redesign of frequently changed shared components, screens, or pages, propose screenshot coverage
  if it is absent.
- For every new rule a screen enforces, such as a length limit, a cool-down, an allowlist, or "once per tap", add a
  test that tries to break it: an empty value, a huge value, the same action twice at once, the wrong order of steps,
  and the failure of the call that follows. Time-based behavior runs on the test clock, never on real delays.
