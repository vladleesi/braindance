# Python

- Use the project's supported interpreter and environment tool; declare runtime
  and dev dependencies through it so lockfiles stay current. Avoid import-time
  network, filesystem, and config side effects.
- Catch specific exceptions where possible, preserve causes via chaining, and propagate
  cancellation and process-termination signals.
- Use context managers for files, locks, sessions, and temporary resources. Keep
  references to background tasks and await or cancel them on shutdown; avoid
  hidden shared request state.
- Keep blocking work out of async handlers; use async dependencies or deliberate
  thread/process boundaries. Do not mark synchronous work `async` without a
  concurrency benefit.
- Specify persistent-format encodings; use filesystem path APIs.
- Reuse project formatters, linters, type checkers, and test runners; justify and
  narrowly scope suppressions.
