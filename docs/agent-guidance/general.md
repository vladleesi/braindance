# General engineering

- When the user makes or rejects a project-level decision and the project keeps a
  decision record, add it there with the reason. Create no record unasked.
- When approaches differ, choose the one with fewer security and performance
  risks. State the trade-off.
- Before adding a dependency, service, or abstraction, identify the concrete
  constraint the existing implementation cannot meet.
- Preserve distinctions callers rely on between absent, empty, invalid, and
  failed results. Give shared resources a cleanup owner and define what happens
  when operations overlap or are cancelled.
- Measure optimizations on the affected workload. Define cache lifetime, keys
  and invalidation. Get approval for material architecture, dependency, or
  operational risk.
- When reverting a change, remove code used only by that change and validate
  the restored behavior.
- Name parameters, properties, locals, and test helpers for their values.
  Name collections for their elements. Distinguish values of the same kind
  in one scope by role. Never reuse a domain term for a different kind of
  value. Review every new or changed name before handoff.
- Name source files for the declared type or the shared purpose of their
  functions. Put helpers that no feature depends on in a generically named
  file at the lowest level that uses them. Never put them in a feature's file.
- In code comments and API docs, explain why the code exists or departs from
  the obvious. Describe how it works only when the code cannot show it.
- Match project prose to its audience and established voice. Keep prerequisites
  near the steps that need them and use examples you have run. Update generated
  specifications at their source and check affected links, anchors, and examples.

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
