# General engineering

- When a lasting decision is made or a direction rejected, record it with the
  reason in the project's decision record, not only in chat; propose one (e.g.,
  `docs/decisions.md`) if none exists. Keep agent instructions to rules and pointers.
  Create no files for trivial preferences.
- Name parameters/properties by content (`snapshotJson`, `gameId`); document
  sources or formats the name does not convey. Use clear control flow; explain
  non-obvious constraints rather than syntax.
- Separate independently changing concerns where it reduces coupling. Make
  consequential dependencies explicit and add layers only for a real boundary
  or substitution.
- Reuse suitable code, standard libraries, and platform APIs. Add or suggest tools,
  dependencies, abstractions, services, or processes only when current needs or
  concrete risks justify them; choose the simplest adequate solution. Do not repeat
  unrelated suggestions.
- Model meaningful states and failures; distinguish absent, empty, invalid, and
  failed results where needed. Never silently replace failures with successful
  defaults or discard error context.
- Give resources an owner and cleanup on success, failure, and cancellation;
  define ordering for shared mutable state and overlapping work.
- Optimize measured bottlenecks with representative workloads. Define cache
  lifetime, keys, and invalidation; avoid speculative complexity.
- Write for the intended audience in the project's established voice. Use concrete,
  supported claims and working examples. State uncertainty that affects decisions.
  Replace stale or repetitive explanations within scope and keep prerequisites
  where readers need them.
- Update affected docs and published content with changes to setup, usage,
  contracts, limitations, descriptions, examples, versions, and compatibility.
  Reuse site architecture, styling, generator, and validation; add no unrelated site.

## Compatibility and optimization

- Identify callers and supported contracts before changing public APIs, commands,
  configuration, events, or persisted formats. Preserve supported old inputs and
  mixed-version behavior, or follow an approved migration with verification and
  user-facing notes.
- For optimization, preserve behavior and prefer the smallest coherent change.
  Measure the affected path under representative conditions. Get approval before
  expanding scope or taking on material architecture, dependency, or operational risk.
- When asked to revert an optimization, restore the prior design and behavior,
  remove additions used solely by it, and validate the restored state.
- Keep the mock API in sync with the real API. When the client's API use or the API's behavior changes, update
  `docs/openapi.yaml`, the client models and `ApiConfig`, and the fixtures in `shared/src/apiFixtures` in the
  same change. Fixtures must match the contract's endpoints, fields, and status codes; `ApiContractTest` checks the
  contract against the client.
