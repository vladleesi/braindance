# Deployment safeguards
- Preserve approved capacity, billing, and security settings. Verify shared upstream rate limiting across all active
  revisions before adding replicas.
- Requests to optimize performance, reduce cold starts, investigate, or deploy do not authorize higher costs.
  Treat unknown billing impact as a potential increase. Any increase or new paid service must be necessary for the
  task, explicitly requested as that specific change, and explained before application.
- Keep live settings, resource identifiers, capacity values, secret references, and operational runbooks in ignored
  private files. Public documentation uses generic examples.
- The private runbook for existing deployments in this checkout is `.local-docs/backend/README.md` (ignored).
  Request missing required instructions or settings from the deployment owner.

## Rollout and recovery

- Before infrastructure/deployment changes, inspect setup and current settings;
  for existing deployments, read applicable operational guidance. If required
  guidance or settings are unavailable, stop the affected change and report gaps.
- Reuse resources and choose the smallest safe change. Preserve hosting, domains,
  and deployment configuration unless the task requires otherwise. Assess security,
  availability, compatibility, data preservation, and financial impact.
  Before high-impact rollouts, identify the checked artifact or configuration,
  exposure plan, health signals, stop criteria, and verified recovery or roll-forward
  steps. Account for changed data and configuration. Use protected environments
  and staged exposure where supported and appropriate.
- Deploy validated revisions/artifacts. Deployment (including production), website
  publication, and infrastructure provisioning require existing authorization or
  explicit approval. Explain material cost and operational consequences first.
