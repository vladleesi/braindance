# CI workflows

- Distinguish introduced, pre-existing and infrastructure failures before
  retrying or modifying checks.
- Match CI's file scope for local linters and analyzers. Exclude ignored folders.
- Pin supported toolchains and restore dependencies reproducibly. Key caches by
  inputs and handle misses. Set timeouts. Cancel obsolete checks without
  interrupting serialized releases.
- Before pushing, use CI's tool versions to run applicable checks omitted
  locally, including workflow linters. Always rerun applicable advisory and
  image scans. For CI fixes, inspect every failed job log and run skipped
  or cancelled checks locally.
