# Security checks

[Security checks](../.github/workflows/security.yml) run during validation, weekly, and manually. Scheduled scans
never deploy. A failed security check blocks the validation gate and production publication on `master`.
To report a vulnerability, see the [security policy](../SECURITY.md).

## Checks

- **CodeQL:** blocks high and critical findings in Android code, including the shared and core Kotlin that Android
  compiles. Swift and iOS-specific Kotlin coverage is incomplete. CodeQL does not analyze the web app: its TypeScript
  (`webApp/src/app`), its Kotlin/JS facade (`webApp/src/jsMain`), and the core module's browser code
  (`core/src/webMain`, `core/src/jsMain`). Biome's security rules and the source scan test
  (`webApp/src/app/test/sources.test.ts`) reject HTML injection, `eval`, network calls, and browser storage in the
  TypeScript, and the web checks below cover the built page. The backup-query exception is in
  [the config](../.github/codeql-config.yml). The gate
  ([`check-codeql-results.py`](../.github/scripts/check-codeql-results.py)) accepts one reviewed finding: JavaScript
  in the WebView of the in-app YouTube player (`YouTubePlayer.android.kt`), which YouTube's player needs. It applies
  only to that file, and only while the WebView keeps file and content access off, opens no new windows, and has no
  JavaScript interface; the same rule anywhere else still fails. Review a new WebView on its own before extending it.
  The gate also fails on WebView content access (`java/android/websettings-allow-content-access`) at any severity.
  CodeQL checks a WebView's settings on the instance where it is created, so set them there, not in a subclass's
  `init`, as the player does.
  A release-branch push may skip Kotlin CodeQL when every changed path is Markdown under `docs/` or one of
  `README.md`, `CONTRIBUTING.md`, `CHANGELOG.md`, `AGENTS.md`, and `CODE_OF_CONDUCT.md` at the root.
  This requires successful push validation of the preceding revision on the same branch. Contributor PR validation, master
  and hotfix pushes, weekly scans and manual runs still run CodeQL. Dependency review and the workflow audit run either way.
- **Dependency Review:** blocks new high and critical vulnerabilities on pushes and pull requests; incomplete
  snapshots fail.
  - Both revisions resolve with read-only permissions; the privileged snapshot submission never runs pull request
    code.
  - Push reviews wait for the submission. Submission for fork pull requests needs its workflow on the default branch.
  - Snapshots also refresh weekly.
- **Web page policy:** the web build fails unless `index.html`, which every fixed page copies, carries exactly the
  content security policy that `webContentSecurityPolicy` in `webApp/build.gradle.kts` writes: scripts and styles only
  from the site's own files, plus one inline script that applies the theme before the first paint, allowed by the
  hash the build computes from its text and never by `unsafe-inline`, a nonce, or `strict-dynamic`. The policy allows
  requests only to this environment's API, and nothing else is inline. A build with the repository variables for visit
  counting and error reports adds, and only for them, Google's `gtag/js` script by its path (never the host, which also
  serves `gtm.js`), Google Analytics' two collection hosts, and the Sentry project's ingest host. The build also fails unless every page carries
  exactly that one script and the module entry. The validation workflow also fails unless the production page sets
  `script-src 'self'` with one `sha256` source, `style-src 'self'`, `default-src 'self'`,
  `object-src 'none'`, and `base-uri 'self'` (with at most Google's `gtag/js` after the hash, and `connect-src` naming the
  API and the reporting hosts the build's values call for, and nothing else), allows no `unsafe-eval` or wildcard source,
  and `_headers` sends
  `frame-ancestors 'none'`, `X-Frame-Options`, `nosniff`, and HSTS for every page. The web app's npm packages install
  from `webApp/package-lock.json` with `npm ci --ignore-scripts`.
- **Reading a file or list (web):** what a player pastes or picks is read in a worker of its own. `_headers` gives the
  worker's script `default-src 'none'`, so the code that parses that input can load and send nothing. `webE2e` checks
  the header, and that the page starts the worker under it.
- **Trusted Types (web, report only):** every page also carries `Content-Security-Policy-Report-Only:
  require-trusted-types-for 'script'`. It blocks nothing and sends no request: a browser that supports it logs a
  violation in its console where page code hands text to an injection point such as `innerHTML` or a script's `src`.
  The smoke test fails on any violation in its journeys, and the only page code that sets a script's address
  (`analytics/googleAnalytics.ts`) goes through a policy that vouches for Google's `gtag/js` address alone. The limit is
  that a violation only a real visitor's page reaches goes unseen, since error reports drop what has no frame in our
  files, which includes Google's script. Enforcing is a later step, after a release has shipped with the report, the
  journeys show none, a manual pass on staging is clean (signed-in pages, a playing video, and Google's script after
  Allow analytics), and the owner approves.
- **Visit counting and error reports (web):** the page loads Google's `gtag/js` and sends to Google Analytics only
  after someone presses Allow analytics, with ad settings denied, no user ID and no account value, and the policy names
  only that script path and the two collection hosts. Google's script runs on the page of someone who allowed it, which
  may hold a signed-in session whose tokens stay in memory and an HttpOnly cookie. The script could read the page, and
  its content can change without us, which is the cost of the allowance. The only code that writes a cookie is
  `analytics/googleCookies.ts`, which deletes Google's two, and `sources.test.ts` holds it to that. Error reports go to
  Sentry's EU ingest host from a report built from an allowed list, with no address, user, request or typed text.
- **Sessions across tabs:** a browser holds one account, and a request never carries the token of an account other
  than the one it began under. The session manager binds every request to the session that was current when it began,
  hands a token only to that session, and sends a sign-in completion, a sign-out or a refresh only while the signed-in
  flag names no account, or this page's account. The checks run under the session mutex and the cross-tab Web Lock, and
  `SessionGuardTest` and `TwoPagesTest` cover them. One race stays that the web app alone cannot block, and it is an
  accepted exception: a tab that sent a Sign in with Google request as account A while another tab signed in as B can
  have the server switch the browser's refresh cookie to A when Google finishes, after the page last looked. The newer
  sign-in wins. The other tab, the one that was signed in as B, is the one that learns: its next refresh is answered for
  another account, hands that token to nobody, ends that tab's session, and loads the page again as the account the
  cookie now holds. Tabs that are open follow a sign-in at once, through the account message and the browser's storage
  event. Nothing of the first account is shown or sent under the second. Closing this window would need the server to
  bind the provider's callback to the page that started it, which is a backend change that was not chosen.
- **Signing out:** the device ends the session at once and revokes it on the backend afterwards, so no screen waits
  for the network. A record of the revoke is kept and retried a few times in the background, and at every start
  before anything is restored, until the backend confirms the session is over or 30 days pass, which is how long an
  idle session lasts. The record is never a
  session. On Android and iOS it is the refresh token, kept like the session was (Keystore-sealed file or Keychain,
  excluded from backups). In a browser, where the token is the HttpOnly cookie, it is only the time of the sign-out,
  and while it is set no tab restores, refreshes or adopts a session. A new sign-in, in any tab, waits for a revoke on
  the wire and clears the record first, so an old revoke never ends the new session. Starting a provider sign-in also
  ends the browser's previous session on the backend. A store that fails at the tap still signs the person out in
  memory. Limits: until the revoke lands or the session expires, the backend still holds the session. A store that can
  neither remove nor write restores the session at the next start, until its first refresh is refused or for up to 15
  minutes. A sign-out on all devices waits for the backend and shows progress. The mechanics are in `SessionManager`
  and the token stores.
- **Sign-up key:** each email sign-up makes one random key, keeps it in memory only, and sends it with the start, every
  resend, and the verify. A code from someone else's start of the same address cannot finish this sign-up, so their
  password cannot end up on the account. The key is never stored, logged, or put in an address.
- **zizmor:** checks workflows against [the policy](../.github/zizmor.yml); external Actions are pinned to full commit SHAs. Version comments identify the releases.

## Repository settings

Enable Dependency graph, Dependabot alerts, secret scanning, push protection, and private vulnerability reporting.
Require the security and validation checks in branch rulesets; workflow dependencies alone do not prevent direct
pushes.

## Android backups

- Backup and device transfer allow only `filesDir/backup_exports/`, for reviewed, non-sensitive exports; none are
  written yet.
- Keep credentials, private databases, and device-specific state outside it.
- Cloud backup requires client-side encryption on Android 9+; Android 7–8.1 exclude all app data.
- Review the legacy and Android 12+ rules before adding persistent user data.
- The on-device library database (`databases/braindance.db` and its `-wal`, `-shm`, and `-journal` files) is
  outside the allowlist on purpose, so neither cloud backup nor device transfer carries it. `BackupPolicyTest` guards
  the rules, and `PersistenceDeviceTest` checks where the file lives.

## iOS backups

- The iOS app keeps its on-device database in `Application Support/persistence/`. The app creates that directory and
  sets `NSURLIsExcludedFromBackupKey` on it before the first open, so iCloud and iTunes backups leave the database out.
  `IosBackupExclusionTest` reads the mark back.
- File protection stays at the iOS default, which keeps the files unreadable until the device is first unlocked.
  The database holds no tokens or secrets: session storage stays in the Keychain.

See the [development guide](development.md#validation) for local validation commands.
