# Checking analytics and error reports

How to know that events, consent and error reports are right. [Analytics events](analytics.md) says what they are. The
`analytics-qa` skill (`/analytics-qa` in Claude Code) follows this page and writes the report.

There are two layers, and they answer different questions:

1. **Tests** prove that the right event leaves, once, with the right values, and only after a yes. They use sample data
   and made-up IDs, answer Google and Sentry on this computer, and run in CI.
2. **The services themselves**, read by hand or through an MCP server, show that events arrived. They are late, leave
   things out, and never replace a test. CI does not use them.

## Tests

| What | Command |
| --- | --- |
| Events, parameters, values, consent, masked addresses, error reports, in a real browser | `./gradlew -PAPI_FIXTURES=true -PSTAGING_WEB_APP_URL=https://app.example.test -PSTAGING_GA_MEASUREMENT_ID=G-E2E0000000 -PSENTRY_WEB_DSN=<made-up DSN from validate-clients.yml> :webApp:webE2e` |
| When shared code reports an event, and that `docs/analytics.md` lists exactly the events in the code | `./gradlew :core:testAndroidHostTest` |
| The page's counting and error reports, part by part | `./gradlew :webApp:webCheck` |
| The checker itself | `node --test webApp/src/e2eTest/analyticsCheck.test.mjs` |

If your `local.properties` names an API or a web app, empty those for the first command with `-PBACKEND_BASE_URL=
-PSTAGING_BACKEND_BASE_URL= -PWEB_APP_URL=`, since sample data never mixes with a real API.

`analyticsCheck.mjs` reads the tables of `docs/analytics.md`, so the document is the contract. `webE2e` runs it on every
event of every journey. It fails on an unknown event, a missing or extra parameter, a value outside the list, a username,
list ID, query or fragment in an address, an email address, a UUID, a long token, a user ID, and one action counted twice
within half a second.

To check a capture from staging or from an app, write one JSON object per line and run the checker:

```sh
node webApp/src/e2eTest/analyticsCheck.mjs capture.ndjson
node webApp/src/e2eTest/analyticsCheck.mjs web.ndjson --same-as android.ndjson
```

To check the import on staging, pick a few games by their covers and import them. Expect one `library_import` when the
result shows, and no `library_add`. Then paste a short list of titles and import it. Expect one more, with
`import_source` as `paste`, and no title in any event. An import from a file says `file`.

A line is an event, `{"name":"search","parameters":{"results":"1-9"},"at":1766900000000}`, or a request to Google
Analytics, `{"url":"…/g/collect?…","body":"…","at":1766900000000}`. `at` is the time in milliseconds, and repeats are found
only with it. Add `"tab":1` when the capture has several tabs. The checker prints no value from a capture. Requests hold a visitor number, so keep captures in a temporary
folder and delete them afterwards.

## What can be checked

| Subject | Web | Android and iOS |
| --- | --- | --- |
| Events and consent | Tests, then the staging property | Nothing is counted yet |
| Errors | Tests, then Sentry's `staging` environment | Crashlytics, for staging and release builds with the Firebase file |
| Metrics and logs | None are sent from the page | None are sent from the apps |
| Traces | None. An API error's `request_id` finds its log lines | The same |

The API's own logs and metrics are checked with its private repository.

## MCP servers

All are optional, and none is in the repository's configuration. Add one for yourself, with a pinned version, an account
that can only read, and staging data where the service separates it. Checked against the vendors' documentation on
2026-12-28, not by connecting them.

| Server | Use it? | What it can show | What it cannot, and its risks |
| --- | --- | --- | --- |
| [Google Analytics](https://github.com/googleanalytics/google-analytics-mcp) 1.1.1, official | Yes, for arrival | Event totals: `run_realtime_report` within minutes, `run_report` later | Realtime has no event parameters and no page address. Reports take up to 24 to 48 hours, and show our parameters only as registered custom dimensions. Write tools are off without `--allow-write`. Its setup also asks for the broad `cloud-platform` scope |
| [Sentry](https://docs.sentry.io/product/sentry-mcp/), official, hosted | Yes, for errors | Issues and events, limited to one project by its address | It can also change issues. Narrow it with `?access=inspect`, and read its tool list first |
| [Firebase](https://firebase.google.com/docs/ai-assistance/mcp-server) (`firebase-tools` 16.0.1), official | Only for a crash in the apps | Crashlytics issues, events and reports | Its documented tools have none for Analytics. It can write notes and close issues, and I found no read-only switch, so the account must be read only |
| [Grafana](https://github.com/grafana/mcp-grafana), official | Not now | Dashboards, Loki, Prometheus, with `--disable-write` | Braindance has no Grafana to read |
| [Microsoft Clarity](https://github.com/microsoft/clarity-mcp-server), official | Not now | Session recordings and page statistics | Braindance does not use Clarity. Recording sessions needs its own consent and privacy text. Its export API allows 10 requests a day and 3 days back |
| [Playwright](https://github.com/microsoft/playwright-mcp) 0.0.88, official | Only to look around | Walks a page and lists its requests, `--isolated` keeps no profile | Not repeatable, so never a test: `webE2e` already drives Chrome. Its README says it is not a security boundary. A connected Chrome DevTools server does the same |
| [Mobile MCP](https://github.com/mobile-next/mobile-mcp) 1.0.24, from Mobile Next | Later, when the apps count | Walks a simulator, emulator or phone, and reads its logs | Not repeatable. It reports its own usage unless `MOBILEMCP_DISABLE_TELEMETRY=1` is set. Leave its cloud devices off |

The servers that run on your computer are free to run. Google's quotas count tokens per property and hour. I found no price
for the hosted Sentry server itself, and your Sentry plan still applies.

### Adding Google Analytics

1. In Google Cloud, use a service account with no roles in any project. In Google Analytics, give it **Viewer** on the
   staging property only. Then the broad scope opens nothing else.
2. Follow the server's README to sign in as that account without downloading a key.
3. Add it for yourself only:

   ```sh
   claude mcp add analytics-mcp --scope local -e GOOGLE_CLOUD_PROJECT=<project> \
     -e GOOGLE_APPLICATION_CREDENTIALS=<file outside the repository> \
     -- pipx run --spec analytics-mcp==1.1.1 analytics-mcp
   ```

### Adding Sentry

```sh
claude mcp add --transport http --scope local sentry \
  "https://mcp.sentry.dev/mcp/<organization>/<project>?access=inspect"
```

Sign in when it asks, then check in `/mcp` that no tool can change an issue. Web errors of staging and production share a
project, so always filter by environment.

## Known limits

- The browser tests use a stand-in for Google's script, so they prove what the page asks for and not how Google's real
  script groups or repeats requests. A capture from staging shows that.
- Two lists, or two profiles, have the same counted address. The checker cannot tell one such page counted twice from two
  pages opened quickly, so it does not look for repeats of those page views.
- The checker's request format follows Google's web tag. It has not yet been tried on a real capture.
- People who block Google Analytics or say no are never counted, so totals never match the API's.
- One person on two devices is two visitors, because no user ID is sent.
- Staging is behind a sign-in, so the staging walk is by hand and not in CI.
