# General engineering

- When the user makes or rejects a project-level decision and the project keeps a
  decision record, add it there with the reason, not only in chat. If none
  exists, mention it once; create no record unasked. Keep agent instructions to
  rules and pointers.
- Separate independently changing concerns where it reduces coupling. Make
  consequential dependencies explicit and add layers only for a real boundary
  or substitution. Comment non-obvious constraints rather than syntax.
- Reuse suitable code, standard libraries, and platform APIs. Add or suggest tools,
  dependencies, abstractions, services, or processes only when current needs or
  concrete risks justify them; choose the simplest adequate solution. Do not repeat
  unrelated suggestions.
- Model meaningful states; distinguish absent, empty, invalid, and failed results
  where callers need to.
- Give resources an owner and cleanup on success, failure, and cancellation;
  define ordering for shared mutable state and overlapping work.
- For optimization, measure the affected path under representative conditions,
  preserve behavior, and prefer the smallest coherent change. Define cache
  lifetime, keys, and invalidation. Get approval before taking on material
  architecture, dependency, or operational risk.
- When asked to revert a change, restore the prior behavior, remove code used
  only by the change, and validate the restored state.
- When writing docs or other project prose, including UI copy and messages, match
  the audience and established voice and lead with what the reader needs. Use
  concrete, supported details instead of hype or vague benefits; never invent
  claims or experiences. Cut stock openers, filler, summaries that repeat the
  text, and forced patterns such as reflexive groups of three. Replace stale or
  repetitive explanations within scope and keep prerequisites where readers need them.
- Keep docs and published content accurate for changed setup, usage, contracts,
  limitations, versions, and compatibility. Use examples you have run and state
  uncertainty that affects decisions. Update generated specifications at their
  source, reuse the existing site tooling, and check affected links, anchors, and
  examples after restructuring.

## Braindance

- For Braindance optimizations, retain the design. Get explicit approval before introducing files, architecture,
  configuration schemes, dependencies, surrounding component changes, profiling, tracing, or benchmarks. If correctness
  needs broader scope, explain the smallest alternative first. Reuse approval already granted for that scope.
- For routine prose or instruction edits, also check affected anchors and examples even without restructuring.
- Keep the mock API in sync with the real API. When the client's API use or the API's behavior changes, update
  `docs/openapi.yaml`, the client models and `ApiConfig`, and the fixtures in `shared/src/apiFixtures` in the
  same change. Fixtures must match the contract's endpoints, fields, and status codes; `ApiContractTest` checks the
  contract against the client.
