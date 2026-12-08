# Weekly frontend releases

`master` holds production. One `release/X.Y.Z` branch holds the week's work. The maintainer can push to it directly.
Contributors open PRs from `feature/*` or `fix/*` into that branch. The draft release PR is the weekly review.
Merging it with a merge commit authorizes publication after CI checks the resulting master SHA.

## Version changes

From a clean maintainer checkout with Git and an authenticated GitHub CLI, choose the version and run:

```sh
python3 .github/scripts/weekly_release.py prepare X.Y.Z
```

Use a minor version for a feature iteration, a patch for fixes, and a major for a breaking product change.
Reserving the next minor for the weekly branch leaves patch numbers available for production hotfixes.
The command fetches production, checks for an active weekly branch, creates the branch, and increments
`MARKETING_VERSION` and `CURRENT_PROJECT_VERSION` in `version.xcconfig`, which holds those two lines and nothing else
(other iOS build settings belong in `iosApp/Config.xcconfig`). It updates the README release link,
opens `## Unreleased` in the changelog, commits the metadata, pushes once, and opens a draft PR into master using
your Git identity and GitHub login. The README link on the candidate resolves when the release is published.
If the push succeeds and PR creation fails, run `gh pr create --base master --head release/X.Y.Z --draft --fill`.

Throughout the week add user-visible changes to that first changelog section. Group matching platform notes, omit
unchanged platforms, and put notable site or documentation changes under `### Website and documentation`.
Use actual changes as the source. Each candidate keeps one version and build number across Android, iOS, and Web.

## Weekly review

1. Review changes, contributor PRs, and notes. Update the player-facing landing updates for notable shipped features.
2. Run **Client Validation → Run workflow** on the candidate for manual testing. A successful full run provides the
   production web distribution and an Android debug APK for one day. Check the SHA before testing. Exercise affected
   journeys on Android, iOS and Web as applicable. Firebase staging builds retain their existing local signing path.
3. Run `python3 .github/scripts/weekly_release.py finalize` on a clean candidate. It verifies the notes and dates
   the version heading in UTC. Review, commit and push the result. The required **Production candidate** check
   appears on finalized candidate pushes; unfinished drafts can have green development CI without becoming mergeable. It requires the current master as an ancestor,
   a matching README link, and advancing version and build numbers. Review and test new fixes before merging.
4. Mark the PR ready. When **Validation**, **Staging deployment**, and **Production candidate** pass on the current
   head, manually merge
   using **Create a merge commit**. Confirm the master publication jobs. Delete the merged head through GitHub if
   repository auto-deletion did not remove it. Start the next branch from the updated master.

## Staging

Every validated push to the release branch by the maintainer deploys the staging web app; contributor PRs into it are
validated only and never deployed. Manual testing therefore always covers the latest release revision, and master
requires the **Staging deployment** check next to **Validation** and **Production candidate**.

| Environment | Web app | API | Built by |
| --- | --- | --- | --- |
| Production | `https://app.example.com` | `https://api.example.com` | Master merges: Android `release`, iOS Release, the production web app |
| Staging | `https://app-stage.example.com` | `https://api-stage.example.com` | Release pushes (web), Android `debug`, `staging`, and benchmark types, iOS Debug |

- **Web:** [Staging Web App](../.github/workflows/deploy-web-staging.yml) builds the web app with
  `WEB_ENVIRONMENT=staging` and deploys it to the Cloudflare Pages branch alias `staging`, which the staging host
  points to; no Git branch is involved. Hotfix branches deploy to the alias `hotfix` instead, so they never replace
  the release's staging build. Only the branch tip deploys, a newer push cancels an older deployment, and the job
  then checks the served `build-info.json` commit, the staging `noindex` header, and that Cloudflare Access refuses
  requests without its service token. The production web app is built separately on master with production
  settings, so its content security policy allows only the production API.
- **Apps:** only the store builds use production. Every other build uses the staging API, and Profile → About shows
  `Staging · version X.Y.Z · <commit>`. Staging and debug Android builds open staging web links and verify them
  against the staging web app's association file.
- **Testers:** run **Tester Distribution → Run workflow** on the release branch for a final candidate (or whenever
  needed). It builds the signed `staging` APK for the staging API; each run gets build number
  `CURRENT_PROJECT_VERSION × 1000 + run number`, so testers can always update.
- **Access:** the staging web app and its `pages.dev` aliases are behind Cloudflare Access; the staging API is
  public like production but holds only test accounts and data, never production users.
- **Settings:** the `staging` GitHub environment accepts only `release/*` and `hotfix/*` and holds
  `STAGING_BACKEND_BASE_URL`, `CLOUDFLARE_ACCESS_CLIENT_ID`, and `CLOUDFLARE_ACCESS_CLIENT_SECRET`; the repository
  also needs `STAGING_BACKEND_BASE_URL` as a secret for validation builds. `firebase-app-distribution` accepts the
  same branches.

## Production and recovery

Every master push runs the full client and security matrix. When the shared version and build advance together, CI
verifies the dated notes and tag ownership, then runs the following jobs for that exact revision. Documentation-only
master updates do not start an application release. The private API has its own repository and release lifecycle.

| Operation | Artifact and recovery |
| --- | --- |
| Web | Cloudflare Pages receives the checked distribution by artifact ID, including hidden app-link files. Wrangler uses the existing project, production branch and token. A stale run cannot deploy over a newer master tip. Use the Cloudflare Pages deployment history for an explicit rollback. |
| Android | CI builds the store build (`release` type, production API) once on the validated revision and signs it with the release key from the master-only `android-release` environment. The upload job downloads that encrypted artifact by ID and sends it to the production Firebase app's testers through workload identity. See [Firebase](firebase.md). iOS distribution stays manual. |
| Source release | Create `app-vX.Y.Z` and its GitHub Release at the validated master SHA. An existing tag at another commit fails verification. Existing releases, tags, and notes are preserved. |
| Discord | Successful creation of a release triggers one announcement. Keep the webhook in the master-only `discord-release` environment. With no webhook configured the step skips posting. Disable any second release webhook targeting that channel. |
| Landing | After master validation, changes to `landing/` trigger a separate GitHub Pages job independently of all app publication jobs. To redeploy only the site, select **Client Validation → Run workflow** on master and enable **Redeploy the validated landing site**. |

Use **Re-run failed jobs**, or `gh run rerun --job JOB_ID` on the original run for the failed operation. The
distribution jobs use the original artifacts. The download window is one day; an expired artifact requires fresh
validation of the intended revision before publication. Avoid rerunning successful signing or notification jobs.
After an ambiguous Discord timeout, inspect the channel first. If the post is missing, manually dispatch **Frontend
Release** on master with the existing tag to retry the announcement. Webhook delivery has no exactly-once guarantee.

For a product rollback, revert the affected change on a hotfix branch and ship a higher version and build number.
Android testers can receive the corrected build over the installed version. Preserve the original tag and release.
A Pages rollback can restore the previous Web deployment immediately while the corrective hotfix is prepared.

## Hotfixes

Run `python3 .github/scripts/weekly_release.py prepare X.Y.Z --hotfix` with the next patch above the latest published
app version. The command starts at that tag and includes subsequent master housekeeping of the same version.
Hotfix pushes run full validation. Finalize, review and merge the hotfix PR into master like a weekly release.

After publication, check out the active weekly branch and run `python3 .github/scripts/weekly_release.py sync-hotfix`.
It merges master into the weekly history for review and reconciles ordinary release-only conflicts automatically.
For overlapping edits, resolve the remaining conflicts in the working tree: retain the weekly
version and README link, keep the hotfix changelog entry below the weekly notes, and set the weekly build number
above the shipped hotfix build.
Commit and push the merge, then re-test. If there is no active weekly branch, the next one starts with the fix.

## Repository setup and first transition

Apply these settings only after maintainer approval. The [ruleset guide](release-protections.md) lists the targets,
checks, permissions and order. Initially merge the workflow migration with the current published version intact.
The first numbered release follows the normal prepare command. Verify that master and the retired develop branch
have no unmerged commits before removing its protection and deleting it.

Keep the existing repository secrets `BACKEND_BASE_URL`, `CLOUDFLARE_ACCOUNT_ID`, and `CLOUDFLARE_API_TOKEN`
(an account token scoped to Pages edit), and the variable `CLOUDFLARE_PAGES_PROJECT`. Preserve Firebase signing and
workload identity in their existing environment. Use the existing Pages and Discord environments. Restrict the
`release-tags` environment to master before enabling its optional tag-publisher credentials.
