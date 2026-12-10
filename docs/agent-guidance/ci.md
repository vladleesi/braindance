# CI workflows

- Distinguish introduced, pre-existing, and infrastructure failures before
  retrying or modifying a check.
- Scope local linters and analyzers to the files CI checks, excluding ignored
  local folders, so local and CI results agree.
- Pin supported toolchains and restore dependencies reproducibly. Key caches by
  relevant inputs; support misses. Set timeouts; cancel obsolete checks without
  interrupting releases requiring serialization.
