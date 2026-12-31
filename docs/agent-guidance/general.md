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
- Put protection that every use needs, such as containing a service's failure,
  checking access or retrying, inside the shared type or where it is built.
  Make an unprotected one impossible to pass where the types allow it. Never
  rely on each caller to remember a wrapper.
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
- Write prose for its readers in the project's voice: docs, UI text, errors,
  notifications, landing pages, release notes, commits, PRs and posts. Lead
  with what readers need. Replace buzzwords, hype and vague benefits with
  concrete, supported details. Keep technical precision, trade-offs and
  uncertainty that affects a decision. Leave out task history, who asked for a
  change and other context readers cannot use.
- In articles, posts, landing pages and release highlights, give readers a
  concrete reason to keep reading: real situations, specific observations,
  meaningful results and relevant numbers. Tell a story when it serves the
  content. Never manufacture drama or force a narrative structure. Keep
  reference docs, errors and UI text plain.
- Never invent experiences, emotions, opinions, achievements, quotes or
  numbers, even to make text sound human. Use available evidence and omit
  unsupported details. Ask the author only when missing facts are essential.
- Cut stock openers, filler transitions, artificial contrasts, explanations of
  what readers know and endings that repeat the text. Let content set sentence,
  list and section structure. Avoid forced groups of three, repeated sentence
  patterns and problem-solution-benefit templates. Use em dashes, semicolons,
  emojis, headings and bold only where they help readers.
- Avoid generic enthusiasm, promotional language, unnecessary rhetorical
  questions and exaggerated significance. Not every observation is an insight,
  and not every improvement transforms anything. In conversational writing, use
  natural phrasing and contractions.
- When editing, keep the author's voice. Change what hurts clarity or accuracy
  and leave good text alone, even where its style differs.
- Before delivery, reread new or materially changed prose once as its reader
  and fix what these rules catch. They are editorial signals: a pattern that
  helps readers may stay. Style never proves who wrote a text, so never use an
  AI detection score to accept or reject it.
- Place prerequisites near use. Run examples, edit generated specs at their
  source and check affected links and anchors.

## Braindance

- For Braindance optimizations, retain the design. Get explicit approval before introducing files, architecture,
  configuration schemes, dependencies, surrounding component changes, profiling, tracing, or benchmarks. If correctness
  needs broader scope, explain the smallest alternative first. Reuse approval already granted for that scope.
- Write code comments and KDoc as the code-style section of `docs/development.md` describes. In all project prose,
  join sentences with a period or a conjunction instead of a semicolon.
- Apply the naming rule above with the examples in the code-style section of `docs/development.md`.
- Name an API route `/v1/`, then the thing in the plural, then a short name for the group of them it answers, in
  lowercase with hyphens, as in `/v1/games/top-of-year`. What belongs to the signed-in account is under `/v1/me/`.
  Filters, sorting and paging are query parameters and stay out of the name, as in `/v1/games/popular?platform=pc`. New
  lists page with `cursor` and `limit`. `pageSize` stays on the older game routes, because published apps send it.
- Keep the mock API in sync with the real API. When the client's API use or the API's behavior changes, update
  `docs/openapi.json`, the client models and `ApiConfig`, and the fixtures in `core/src/apiFixtures` in the
  same change. Fixtures must match the contract's endpoints, fields, and status codes; `ApiContractTest` checks the
  contract against the client.
- Apply the file-naming rule above as in `persistence/JsonColumns.kt`, not `LibraryJson.kt`.
- Place Kotlin code by the package rule in the code-style section of `docs/development.md`: feature packages first,
  shared code in `ui.common`, `ui.components`, and the app-wide packages, and no layer packages.
- Apply the shared-protection rule above as in `AnalyticsGate`, which contains a failing counting service for every
  reporter.
