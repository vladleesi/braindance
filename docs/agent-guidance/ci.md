# CI workflows

- Distinguish introduced, pre-existing, and infrastructure failures before
  retrying or modifying a check.
- Run local linters and analyzers on the same files as CI. Exclude ignored
  local folders.
- Pin supported toolchains and restore dependencies reproducibly. Key caches by
  relevant inputs; support misses. Set timeouts; cancel obsolete checks without
  interrupting releases requiring serialization.
- Before pushing a fix, read every failed job's log and locally run the checks
  from jobs cancelled or skipped because of the failure.
- Before pushing, use CI's tool versions to run any applicable CI checks the
  local build skips. Include workflow linters, advisory lookups, and image scans
  when applicable. Rerun advisory and image scans even if their inputs are unchanged.
