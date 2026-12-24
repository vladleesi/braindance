# General engineering

- Record user decisions and rejected directions with reasons in the project's
  existing decision record. Create none unasked.
- Minimize security and performance risks. Resolve conflicts against project
  requirements and explain the trade-off.
- Justify new dependencies, services and abstractions with unmet constraints.
  Reuse an existing abstraction before adding one, and extract the third copy
  of the same code.
- Leave no new compiler, linter or IDE warnings in changed code, such as unused
  parameters or conditions that are always true. Prefer enabling a matching rule
  in a tool the project already runs.
- Mark compatibility code, such as old addresses, kept names or legacy formats,
  deprecated with the version and a removal condition. Record its removal in
  the project's plans where it keeps them.
- Keep absent, empty, invalid and failed results distinct where callers rely
  on them. Define cleanup ownership, overlap and cancellation behavior.
- Measure optimizations on the affected workload. Specify cache keys, lifetime
  and invalidation.
- On revert, remove code used only by that change and verify restored behavior.
- Name parameters, properties, locals and test helpers by value, collections by
  element and similar values by role. Keep domain terms distinct. Review new
  and changed names before handoff.
- Name files for their type or shared purpose. Keep feature-independent helpers
  in generically named files at the lowest level using them, outside feature files.
- Explain intent and surprises in comments and API docs. Document public
  functions' results, failures and what null means. Comment non-obvious wiring
  where it happens. Describe mechanics only where the code cannot show them.
- Keep overview docs, such as security docs, to guarantees and limits. Leave
  mechanics to code docs.
- Match project prose to audience and voice. Place prerequisites near use.
  Run examples, edit generated specs at their source and check affected links
  and anchors.

## Braindance

- For Braindance optimizations, retain the design. Get explicit approval before introducing files, architecture,
  configuration schemes, dependencies, surrounding component changes, profiling, tracing, or benchmarks. If correctness
  needs broader scope, explain the smallest alternative first. Reuse approval already granted for that scope.
- Write code comments and KDoc as the code-style section of `docs/development.md` describes. In all project prose,
  join sentences with a period or a conjunction instead of a semicolon, use em dashes sparingly, and leave out
  filler and summaries.
- Apply the naming rule above with the examples in the code-style section of `docs/development.md`.
- Keep the mock API in sync with the real API. When the client's API use or the API's behavior changes, update
  `docs/openapi.json`, the client models and `ApiConfig`, and the fixtures in `core/src/apiFixtures` in the
  same change. Fixtures must match the contract's endpoints, fields, and status codes; `ApiContractTest` checks the
  contract against the client.
- Apply the file-naming rule above as in `persistence/JsonColumns.kt`, not `LibraryJson.kt`.
- Place Kotlin code by the package rule in the code-style section of `docs/development.md`: feature packages first,
  shared code in `ui.common`, `ui.components`, and the app-wide packages, and no layer packages.
