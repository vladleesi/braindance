# Deployment safeguards
- Preserve approved capacity, billing, and security settings. Verify shared upstream rate limiting across all active
  revisions before adding replicas.
- A performance, cold-start, investigation, or deployment request alone authorizes no higher spend. Explain why
  any increase is necessary and obtain the owner's approval for that specific change.
- Keep live settings, resource identifiers, capacity values, secret references, and operational runbooks in ignored
  private files. Public documentation uses generic examples.
- The private runbook for existing deployments in this checkout is `.local-docs/backend/README.md` (ignored).
  Request missing required instructions or settings from the deployment owner.
