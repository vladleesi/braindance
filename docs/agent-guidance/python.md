# Python

- Use the project's supported interpreter/isolated environment; declare runtime/dev
  dependencies. Avoid import-time network, filesystem, and config side effects.
- Annotate public boundaries and non-obvious structures; prefer standard collections
  and small explicit models.
- Catch specific exceptions where possible, preserve causes via chaining, and propagate
  cancellation and process-termination signals.
- Use context managers for files, locks, sessions, and temporary resources. Define
  iterator/async-task lifetimes; avoid mutable defaults and hidden shared request state.
- Keep blocking work out of async handlers; use async dependencies or deliberate
  thread/process boundaries. Do not mark synchronous work `async` without a
  concurrency benefit.
- Specify persistent-format encodings; use filesystem path APIs.
- Reuse project formatters, linters, type checkers, and test runners; justify and
  narrowly scope suppressions.

## Process and startup boundaries

- Validate external values at runtime; annotations do not validate data.
- Invoke executables directly with argument lists by default and handle expected
  exit codes explicitly. Keep untrusted inputs out of shell evaluation, including
  through wrappers or batch files.
- Test real imports and entry points for packaging or startup changes.
