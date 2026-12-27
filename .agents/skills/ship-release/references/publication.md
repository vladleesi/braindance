# Publish, verify or recover

Before retrying, reconcile each destination, including timed-out uploads
and announcements. Use the project's recovery procedure only for the
unfinished operation on the intended revision and artifact. Revalidate
expired artifacts. Stop on identity mismatch, unresolved gates or missing
authority.

Before shipping, confirm that the version's entry had the [changelog](changelog.md)
rewrite. If it did not, stop and do it first.

Immediately before shipping, refresh candidate, target, approvals and gates.
If either revision moved, compare the delta, retire resolved findings and
renew affected checks or sign-offs, including any the host invalidates.
Reuse evidence that still applies. With shipment authorized and gates
satisfied, merge or promote by the required method using an expected
revision guard where supported.

Follow the resulting revision through the existing pipeline. Verify each
intended destination against its tag, digest, deployed version or delivery
receipt. A successful merge alone cannot establish delivery. Report completed,
failed, pending, skipped and manual outcomes separately with links or identifiers.
