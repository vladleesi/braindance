# Weekly release protection settings

Apply these in **Settings → Rules → Rulesets** after approval. Separate rulesets matter: an exception for a direct
maintainer push or tag creation must not bypass a force-push, tag mutation, or master validation rule.

| Target | Rules and bypass |
| --- | --- |
| `master` | Require a pull request, zero additional approvals, merge commits only, branch up to date, and both **Validation** and **Production candidate** from GitHub Actions. Keep the current code-quality errors gate. Block deletion and force pushes. No bypass. Remove the incompatible linear-history requirement. |
| `master` writers | Separate **Restrict updates** ruleset. Allow only the sole maintainer (repository admin role while there is exactly one admin) to bypass **for pull requests only**. The preceding PR and validation rules still apply. |
| `release/*`, `hotfix/*` ownership | Restrict creation, updates and deletion. Allow the maintainer to bypass this ownership ruleset. Block force pushes in a separate ruleset without bypass. Leave completed branch deletion available to the maintainer. |
| `release/*`, `hotfix/*` contributions | Require PRs with one approval, dismiss stale approvals, and require **Validation** from GitHub Actions. Permit the maintainer to bypass this ruleset for direct development. For contributor PRs the maintainer reviews and merges only after Validation passes. Do not configure a required pre-push check for the maintainer. |
| `feature/*`, `fix/*` | Ordinary development refs, normally in contributors' forks. Apply checks on PRs into the candidate branch. Allow merged heads to be deleted. |
| `app-v*` history | Tag ruleset restricting updates and deletion with no bypass. Preserve all published tags, including versions predating this flow. |
| `app-v*` creation | Separate tag ruleset restricting creation with only the release-publisher GitHub App installed on this repository as bypass actor. Scope that installation to repository contents write. Store its client ID in `RELEASE_APP_CLIENT_ID` and private key in `RELEASE_APP_PRIVATE_KEY` in a master-only `release-tags` environment. The release job mints a short-lived installation token. Until enabled, it uses the existing job token. |

Keep master as default. Enable merge commits and disable squash, rebase and auto-merge. Enable automatic deletion
of merged branches if desired; protected heads may require maintainer deletion. Leave default workflow permissions
read-only and workflow approval of PRs off. Keep signing, Discord and Pages credentials outside contributor workflows.
Keep the existing repository security settings and code-quality checks. If more admins are added, revisit the writer
bypass to retain sole-maintainer control.

The [ruleset payloads](../.github/release-rulesets.json) are an offline template. Replace the `RELEASE_APP_ID`
marker with the installed publisher’s numeric App ID before importing the tag-creation rule. The other objects are
individual REST ruleset payloads. Update the existing default-branch ruleset with the Production payload at
cutover; creating an additional ruleset leaves the old linear-history and required-check rules in effect.

## Cutover order

1. Check current master/develop tips, open PRs, environments, tag history and existing rulesets. Export live rules
   privately before editing. Confirm agent pushes and the migration PR separately with the maintainer.
2. Run the migration on a temporary `release/*` integration branch. **Client Validation** runs the existing
   platform checks under the reusable **Client checks** job. The migration keeps the current version, so its
   **Production candidate** readiness check is intentionally inapplicable. Verify the full matrix and review the diff.
3. With approval, change master to require a PR and a merge commit, remove linear history, and require the new
   **Validation** result plus the existing code-quality gate for this migration merge. The old platform check
   contexts have acquired a reusable-workflow prefix. Verify their actual results before replacing the old list.
   Merge the validated migration PR and confirm the master run.
   Do not push the migration through the old develop workflow: its deployed definition can still promote.
4. Delete the merged migration head to free the weekly slot. Configure the weekly/hotfix and tag rules,
   prepare the first numbered branch, and observe the two new check names on its finalized head. Switch master to those exact required contexts before merging the first release.
   Master release PRs reuse checks on the head commit; strict up-to-date enforcement requires new checks after a
   base change. Contributor PRs run against the candidate merge result. Use GitHub Actions as the expected check source.
5. Restrict the Firebase and Discord production environments to master, keeping the Pages environment master-only.
   Verify the publisher App and environment before enabling tag creation restriction. Retarget any open contributor
   PRs, confirm `git rev-list origin/master..origin/develop` is empty, remove the obsolete develop ruleset,
   then delete develop with maintainer approval. A staging environment is optional and has no required check yet.

GitHub documents how rulesets compose and how required checks apply to branches.
[Available rules](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/available-rules-for-rulesets)
