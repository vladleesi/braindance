# Weekly frontend releases

`master` holds production. One `release/X.Y.Z` branch holds the week's work. The maintainer can push to it directly.
Invited contributors open PRs from `feature/*` or `fix/*` into that branch. The draft release PR is the weekly review.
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

Then make the newest published release's API contract the compatibility baseline, alone or in the branch's first
change. That release is the one installed apps run. With `app-vA.B.C` the first dated release in `CHANGELOG.md` below
the new section:

```sh
git show app-vA.B.C:docs/openapi.json > docs/openapi-released.json
shasum -a 256 docs/openapi-released.json
```

In `docs/openapi-accepted-changes.json`, set `baseline` to that tag and hash, and empty `accepted`, whose records
compared the older baseline. Until this is pushed, `ApiContractCompatibilityTest` fails on purpose, so the first
validation run after `prepare` is red. The **Production candidate** check compares the file with the tag's contract
byte for byte.

Throughout the week add user-visible changes to that first changelog section. Group matching platform notes, omit
unchanged platforms, and put notable site or documentation changes under `### Website and documentation`.
Use actual changes as the source. Each candidate keeps one version and build number across Android, iOS, and Web.

The web app's Changelog page reads `CHANGELOG.md` when it builds, so its format is part of the page:

- `## X.Y.Z — YYYY-MM-DD` opens a release. `## Unreleased` and other undated headings never reach the page.
- A big release starts with `**Title.** Lead`: the title becomes the release's heading, and the lead the text under it
  and the release page's description. A line of plain text there is a lead without a title.
- `### Highlights` holds `- **Title.** Text` items that repeat changes listed below them. The page lays them out three
  to a row on desktop, and leaves them out of the change count.
- Each other `###` heading names the platforms it covers, such as `### Android, iOS, and Web`, and the platform filter
  reads those names. `### Website and documentation` belongs to no platform.

The Roadmap page's milestones are in `webApp/src/app/components/about/roadmap.ts`. An item with `shippedIn: "X.Y.Z"`
reads as done once that release is dated in `CHANGELOG.md`, so set it when the work lands on the weekly branch. Move
`current` to the next milestone when one is finished, and keep its `teaser` to one short sentence for the Up next card.

## Weekly review

1. Review changes, contributor PRs, and notes, including the intended API breaks recorded in
   `docs/openapi-accepted-changes.json`.
2. Run **Client Validation → Run workflow** on the candidate for manual testing. A successful full run provides the
   production web distribution and an Android debug APK for one day. Check the SHA before testing. Exercise affected
   journeys on Android, iOS and Web as applicable. Firebase staging builds retain their existing local signing path.
3. Run `python3 .github/scripts/weekly_release.py finalize` on a clean candidate. It verifies the notes and dates
   the version heading in UTC. Review, commit and push the result. The required **Production candidate** check
   appears on finalized candidate pushes; unfinished drafts can have green development CI without becoming mergeable. It requires the current master as an ancestor,
   a matching README link, advancing version and build numbers, and a contract baseline equal to the contract of the
   release it names. Review and test new fixes before merging.
4. Mark the PR ready. When **Validation**, **Staging deployment**, and **Production candidate** pass on the current
   head, manually merge
   using **Create a merge commit**. Confirm the master publication jobs. Delete the merged head through GitHub if
   repository auto-deletion did not remove it. Start the next branch from the updated master. The staging
   deployment's **Live Read-only Journey** job is informational and not a required check.

## Staging

Every validated push to the release branch or a hotfix branch by the maintainer deploys the staging web app; contributor
PRs into it are validated only and never deployed. Staging shows the newest push of either branch, so after a hotfix it
serves the hotfix until the next push to the release branch. Read the branch and commit in the site's `build-info.json`
before testing. Master requires the **Staging deployment** check next to **Validation** and **Production candidate**.

| Environment | Web app | API | Built by |
| --- | --- | --- | --- |
| Production | `https://example.com` | `https://api.example.com` | Master merges: Android `release`, iOS Release, the production web app |
| Staging | `https://staging.example.com` | `https://api-stage.example.com` | Release and hotfix pushes (web), Android `debug`, `staging`, and benchmark types, iOS Debug |

- **Web:** [Staging Web App](../.github/workflows/deploy-web-staging.yml) builds the web app with
  `WEB_ENVIRONMENT=staging` and deploys it to the Cloudflare Pages branch alias `staging`, which the staging host points
  to; no Git branch is involved. Hotfix branches deploy to the same alias, because the staging API answers browsers only
  on the staging host. Only the branch tip deploys. A newer push of either branch cancels an older deployment, and the
  cancelled branch needs its **Staging deployment** check re-run before it can merge. The job then
  checks the alias with [verify_web_deploy.py](../.github/scripts/verify_web_deploy.py): it serves this build's
  `build-info.json` commit, page, entry module, headers, sign-in page, legal pages and email logo, game page through the
  edge worker, 404 page and App Links file, keeps Pages' own files private, sends the staging `noindex` header with a
  `robots.txt` that disallows everything, and Cloudflare Access refuses requests without its service token. The
  deployment then runs the same checks on the staging host, which testers open and which must serve the same build. The
  production web app is built separately on master with production settings, so its content security policy allows only
  the production API.
- **Live journey:** after a deployment, the **Live Read-only Journey** job walks the staging host in headless
  Chrome (`./gradlew :webApp:webE2eLive`): Home and its shelves, a game, the giveaways, one search, an invalid sign-in
  address and the 404 page. The staging API answers browsers only on the staging host, never on a `pages.dev` alias. It
  never signs in, never submits a valid form, and sends only GET requests. The Access service token goes only to the site, never to the API or the image
  hosts. It first reports whether the staging API is at least the contract's `x-min-backend-version`, which reads
  "older" until the backend's release branch is on staging. The job is informational: IGDB or GamerPower being slow can
  fail it, and it is not a required check. A failed journey keeps its screenshot, DOM and log for three days, with the
  site, the API and the token removed.
- **Failure messages:** staging failures are not posted to Discord, since the person who pushed is watching the run.
  Set the repository variable `NOTIFY_STAGING_FAILURES` to `true` to post them as well, for example to rehearse a
  message, and unset it afterwards. A failed staging deployment is fixed by the next push.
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
| Web | Cloudflare Pages receives the checked distribution by artifact ID, including hidden app-link files, with a `build-info.json` that names the commit. Wrangler uses the existing project, production branch and token. A stale run cannot deploy over a newer master tip. Before deploying, the job checks the API version (see [Hotfixes](#hotfixes)). After deploying, it checks the served site against the distribution (see below). |
| Android | CI builds the store build (`release` type, production API) once on the validated revision and signs it with the release key from the master-only `android-release` environment. The upload job downloads that encrypted artifact by ID and sends it to the production Firebase app's testers through workload identity. See [Firebase](firebase.md). iOS distribution stays manual. |
| Source release | Create `app-vX.Y.Z` and its GitHub Release at the validated master SHA. An existing tag at another commit fails verification. Existing releases, tags, and notes are preserved. |
| Discord | Successful creation of a release triggers one announcement. Keep the webhook in the master-only `discord-release` environment. With no webhook configured the step skips posting. Disable any second release webhook targeting that channel. |
| Failure messages | A failed web publication posts one message to the private operations channel through `DISCORD_OPS_WEBHOOK_URL`, never the release channel. A follow-on job reports a publication that was cancelled or timed out. With no webhook configured, nothing is posted and GitHub's failed-run email remains. |

Use **Re-run failed jobs**, or `gh run rerun --job JOB_ID` on the original run for the failed operation. The
distribution jobs use the original artifacts. The download window is one day; an expired artifact requires fresh
validation of the intended revision before publication. Avoid rerunning successful signing or notification jobs.
After an ambiguous Discord timeout, inspect the channel first. If the post is missing, manually dispatch **Frontend
Release** on master with the existing tag to retry the announcement. Webhook delivery has no exactly-once guarantee.

For a product rollback, revert the affected change on a hotfix branch and ship a higher version and build number.
Android testers can receive the corrected build over the installed version. Preserve the original tag and release.
A Pages rollback can restore the previous Web deployment immediately while the corrective hotfix is prepared.

### After a failed web deployment

After the deploy, [verify_web_deploy.py](../.github/scripts/verify_web_deploy.py) checks the production address for up
to five minutes while the edge catches up. The served `build-info.json` commit, page, entry module and headers must
equal the distribution's. A fixed page, the privacy policy, the services list and the terms (200 at their addresses with
a trailing slash, with the distribution's titles, never a redirect), the email logo (the distribution's bytes), a game
page through the edge worker, the 404 page and the App Links file must answer as built, Pages' own files must stay
private, and production must not send `noindex`. It sends only GET requests, never signs in, and uses no account. The
log names failed checks by ID, never an address.

The message in the operations channel names the failed checks, the short commit, and what is live now, then the two
ways to recover. Recover with a hotfix first. Roll back by hand while it is prepared:

1. Wait for a running publication to finish, or cancel it.
2. In the Cloudflare dashboard open **Workers & Pages**, the project, then **Deployments**.
3. On an earlier production deployment, open its menu and choose **Rollback to this deployment**. Only production
   deployments are valid targets, never the `staging` or `hotfix` aliases. Cloudflare deletes deployments older than
   30 days except the 100 most recent.
4. The next master publication goes live as usual. Confirm that on the first use.

If every check fails with HTTP 403, Cloudflare is challenging the checker rather than serving the site. Resolve that
before the next merge, since every later publication would fail the same way.

<!-- [D3] begin -->
### Automatic rollback

When the verification fails, the job makes the production deployment that served before it live again with
[pages_rollback.py](../.github/scripts/pages_rollback.py), checks that the recorded commit, page and entry module serve
again, and stays failed either way. The message then says "Rolled back and healthy", "Rolled back and still failing",
"Rollback failed" or "Not rolled back" with the reason. Before deploying, the job records the commit in the live
`build-info.json`, the newest successful production deployment built from it, and which site checks already fail
(one attempt each). It never rolls back more than once per job, never to a preview or an alias, and declines when:

- The live site named no commit (`previous-unidentified`), which is the case on the first run after this lands.
- The live site already served the commit being deployed, as in a re-run (`same-deployment`).
- No successful production deployment of that commit was found (`no-earlier-production-deployment`), or the
  deployment list could not be read (`deployments-unreadable`).
- Every failed check already failed before the deployment (`not-a-regression`), so a fix shipped during an outage is
  never undone.

It needs the API token's **Cloudflare Pages: Edit** permission, which covers listing and rolling back. A verification
that cannot finish within its five minutes counts as failed, so an edge that takes longer than that to serve a healthy
deployment is rolled back too. The check after a rollback leaves out the legal pages and the logo, since the deployment
it restored can be older than they are. Web staging has no rollback, since the next push replaces the alias.
<!-- [D3] end -->

## Hotfixes

Run `python3 .github/scripts/weekly_release.py prepare X.Y.Z --hotfix` with the next patch above the latest published
app version. The command starts at that tag and includes subsequent master housekeeping of the same version.
Move the contract baseline to that tag as in [Version changes](#version-changes), in the fix's own commit to save a
validation run. Hotfix pushes run full validation. Finalize, review and merge the hotfix PR into master like a weekly release.

Before deploying, the production web job asks the API's `/health` for its version, which must be at least the
`x-min-backend-version` of `docs/openapi.json`. An older version stops the job before anything is deployed, and the
message names the `api-version` check: release the API to production first, then re-run the failed job. An API without
a usable answer after three attempts ten seconds apart stops it too: no connection, a status other than 200 (a
Cloudflare challenge, for example), or no version. To publish during an API outage anyway, set the repository variable
`WEB_API_VERSION_GATE_OVERRIDE` to the full commit hash of the failed run and re-run it. The check then only warns about
the missing answer, for that commit alone, and still stops on an older version. Delete the variable afterwards. A web
fix that must run against an older API lowers `x-min-backend-version` in the fix itself. The validated web distribution
is kept for one day, so an API released later than that needs a fresh validation run of the web revision rather than a
re-run.

After publication, check out the active weekly branch and run `python3 .github/scripts/weekly_release.py sync-hotfix`.
It merges master into the weekly history for review and reconciles ordinary release-only conflicts automatically.
For overlapping edits, resolve the remaining conflicts in the working tree: retain the weekly
version and README link, keep the hotfix changelog entry below the weekly notes, and set the weekly build number
above the shipped hotfix build.
Keep the weekly records in `docs/openapi-accepted-changes.json`, then move the baseline to the hotfix's tag as in
[Version changes](#version-changes), removing only the records the compatibility test reports as stale.
Commit and push the merge, then re-test. If there is no active weekly branch, the next one starts with the fix.

## Repository setup and first transition

Apply these settings only after maintainer approval. The [ruleset guide](release-protections.md) lists the targets,
checks, permissions and order. Initially merge the workflow migration with the current published version intact.
The first numbered release follows the normal prepare command. Verify that master and the retired develop branch
have no unmerged commits before removing its protection and deleting it.

Keep the existing repository secrets `BACKEND_BASE_URL`, `CLOUDFLARE_ACCOUNT_ID`, and `CLOUDFLARE_API_TOKEN`
(an account token scoped to Pages edit), and the variables `CLOUDFLARE_PAGES_PROJECT` and `WEB_APP_URL`, which the
production web job checks the deployed site at. Preserve Firebase signing and workload identity in their existing
environment. Use the existing Pages and Discord environments. Restrict the `release-tags` environment to master before
enabling its optional tag-publisher credentials.

Failure messages need the repository secret `DISCORD_OPS_WEBHOOK_URL`: a webhook of a private channel, never the
release announcement webhook. Optional repository variables, each unset after use: `NOTIFY_STAGING_FAILURES=true`
posts staging failures too, and `WEB_API_VERSION_GATE_OVERRIDE` set to a master commit's full hash lets that commit's
web publication proceed while the API gives no usable answer.

The web app's visit counting and error reports have three optional repository variables, which are public identifiers:
`GA_MEASUREMENT_ID` (production), `STAGING_GA_MEASUREMENT_ID` (staging), and `SENTRY_WEB_DSN` (both). A build without
one has the matching part switched off, and removing a variable and building again is the off switch. Pull request builds
never read them. The production deployment check reads the page policy, which names the matching hosts only when a
variable is set. Set the staging ones first, try the box and the errors on staging, and set the production ID last.

The privacy text and the box describe what the Google Analytics and Sentry projects are set to do, so those settings are
steps of setting an ID, and checking them again is a step of any later change to a property or project. Before an ID is
set, in the Google Analytics property: turn enhanced measurement off, turn Google signals off, set data retention to 2
months for both event data and user data, and register three event-scoped custom dimensions, `status`, `results`, and
`destination` ([Analytics events](analytics.md)). In the Sentry project: turn storing IP addresses off, keep data
scrubbing on, keep event retention at 90 days or less, and keep the project in the EU region. Sentry still stores the
city that an IP address suggests, so add an advanced data scrubbing rule too: method Remove, data type Anything, source
`$user.geo.**`. Then open the staging app, allow analytics and check the Realtime report and one Sentry test error,
which must show no Geography. A property or project created later, or one whose settings are reset, needs the same steps
before its ID is set.
