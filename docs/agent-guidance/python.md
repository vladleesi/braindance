# Python

- Use the supported interpreter and project tools for environments, runtime
  and dev dependencies and lockfiles. Avoid network, file and config work on import.
- Catch specific exceptions where possible, chain causes and propagate
  cancellation and termination signals.
- Use context managers for files, locks, sessions and temporary resources.
  Retain background tasks and await or cancel on shutdown. Avoid hidden shared
  request state.
- Keep blocking work out of async handlers. Use async dependencies or explicit
  thread or process boundaries. Require a concurrency benefit for `async`.
- Specify persisted text encodings. Justify and narrowly scope suppressions.
