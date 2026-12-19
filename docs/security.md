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
  requests only to this environment's API, and nothing else is inline. The build also fails unless every page carries
  exactly that one script and the module entry. The validation workflow also fails unless the production page sets
  `script-src 'self'` with one `sha256` source, `style-src 'self'`, `default-src 'self'`,
  `object-src 'none'`, and `base-uri 'self'`, allows no `unsafe-eval` or wildcard source, and `_headers` sends
  `frame-ancestors 'none'`, `X-Frame-Options`, `nosniff`, and HSTS for every page. The web app's npm packages install
  from `webApp/package-lock.json` with `npm ci --ignore-scripts`.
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
