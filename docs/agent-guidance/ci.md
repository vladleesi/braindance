# CI workflows

- Distinguish introduced, pre-existing, and infrastructure failures before
  retrying or modifying a check.
- Scope local linters and analyzers to the files CI checks, excluding ignored
  local folders, so local and CI results agree.
- Pin supported toolchains and restore dependencies reproducibly. Key caches by
  relevant inputs; support misses. Set timeouts; cancel obsolete checks without
  interrupting releases requiring serialization.
- Before pushing a fix, read every failed job's log, and run locally the checks
  of the jobs it cancelled or skipped.
- Before pushing, run locally the checks CI will run on the change that a local
  build skips, such as workflow linters, advisory lookups, and image scans, with
  CI's tool versions. Rerun advisory and image scans even when their inputs are
  unchanged; new advisories change their results.
