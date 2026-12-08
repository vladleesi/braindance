# CI workflows

- Distinguish introduced, pre-existing, and infrastructure failures before
  retrying or modifying a check.
- Pin supported toolchains and restore dependencies reproducibly. Key caches by
  relevant inputs; support misses. Set timeouts; cancel obsolete checks without
  interrupting releases requiring serialization.
