# Web frontend

- Prefer semantic HTML and native controls. Check accessible names, focus,
  keyboard use and applicable loading, empty, invalid and error states. Test
  changed semantics or announcements with assistive technology. Run configured
  accessibility checks.
- Size layouts to space and content. Reuse design tokens and components.
  Check text zoom, contrast, reduced motion, themes and input methods. Preserve
  essential content and links without JavaScript under progressive enhancement.
- With visual tests, cover supported themes, widths and zoom for changed shared
  components or pages. Review diffs before updating baselines for intended changes.
- Prevent duplicate subscriptions and stale overwrites. Isolate storage and
  network failures.
- In render-driven frameworks, derive values from inputs and shared state
  without copying into local state. Handle actions in event handlers. Reserve
  effects for external systems. Define components at module scope where
  definitions determine identity.
- Preserve history, deep links, base paths and navigation state across reloads.
  Read one-shot URL values once before startup routing rewrites the address,
  then remove them. Test direct entry.
- Measure production output before optimizing. Reserve media space, size and
  compress assets, defer noncritical work and avoid speculative preloads or
  caching. Cache immutably only at unchanging URLs. Align HTML freshness and
  asset retention so supported clients can load referenced assets.
- Verify deployed headers, redirects and routes. Never assume hosts merge
  duplicate patterns.
- Match public page titles, descriptions, canonicals, structured data, feeds
  and sitemaps to visible content.
- When using external agent guidance for the web, such as Modern Web Guidance,
  run a reviewed, pinned version with usage reporting off, and treat its advice
  as input: the design, project rules and supported browsers win. Check for a
  newer version when the last check is absent or 30 days old, review what
  changed, and update only with approval.

## Braindance

- Modern Web Guidance is at the reviewed version 1.0.5 (`modern-web-guidance@googlechrome` in Claude Code). Before
  changing browser UI, search it for the pattern at hand, and run that version where its skill says `@latest`:
  `npx -y modern-web-guidance@1.0.5 search "<2 to 5 words>" --telemetry=false`, then `retrieve "<id>"`.
- Its update check is due when local Git `modernWebGuidance.lastCheck` is absent or 30 days old. After web work, only the
  top-level agent runs it: save today's UTC date there, then compare `npm view modern-web-guidance version` with the
  version above. For a newer one, read the changed guides, name those that affect our pages, and ask the owner once.
  On approval, update the plugin and the versions here. Skip quietly when the registry does not answer.
- The router rewrites the address as soon as it starts, so "at startup" means inside `startBraindance`, before React
  mounts. Kotlin reads the sign-in markers (`?complete`, `?mfa_required` with its `mfa_methods`, `?auth_error`) there,
  through `consumeBrowserAuthReturn`, and hands each to the screen holder that uses it, which takes it once. The
  connect markers (`?linked`, `?link_error`) are read only on `/settings/security` and the earlier `/account`, go to
  Sign-in and security without opening sign-in, and are taken once there.
- Sign-in and account calls fail as "no connection" when the browser cannot read the response, whatever the server did.
  When a call fails that way but the change happened (it shows after a reload), or a revoked session shows a
  connection error, check the response headers first (`CorsContractTest` in the private backend repository). Map the
  `Network` problem only to real transport failures.
- A change to one item of a loaded page updates that item in place. Other changes reload in the background and keep
  the page on screen, with placeholders only for the first load. Nothing replaces a loaded page with a spinner.
- Codes, passwords, and one-time values never reach storage, the address, `history.state`, or a view from Kotlin.
  Password, code, and recovery-code fields are uncontrolled inputs, read once on submit and then cleared, because React
  copies a controlled value into the `value` attribute. Every field has a length limit from `AuthRules`, and Kotlin
  shortens the value again. A link the app follows because an API named it is checked against an allowlist first
  (`isProviderSignInUrl`), and content drawn from an API answer, such as a QR code, is limited to the one scheme it is
  for and draws nothing when it does not fit.
- No screen says whether an address has an account: the first sign-in step goes to the password step for everyone, and
  someone new chooses Create an account there.
- Cached account data lives in memory only (`AccountCache`), is emptied by whatever ends a session (sign-out, expiry,
  another sign-in), and is offered only for the signed-in user's id. Kept on disk are only the account's display
  name, inside the encrypted session on Android and iOS and never in browser storage, and the backend's opaque IDs of
  the passkeys this device holds (`StoredSession.passkeyIds`, at most 20, checked on every read). The IDs are a hint for
  the Add row and nothing else, never sent or used to allow anything, and live in the encrypted session or, on the web,
  in the one `braindance.passkeys` key beside the signed-in key, which every end of the session removes. Do not persist
  device lists, addresses, or tokens for a faster first frame.
- Before delivering a changed sign-in or account flow, run it in a browser against the local API or a fake one:
  sign in, reload on the account page, sign out another device, a revoked session, an invalid address, and a failed
  call. Say which of these you could not run.
