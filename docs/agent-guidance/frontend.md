# Web frontend

- Prefer semantic HTML and native controls. Verify accessible names, focus,
  keyboard use, and relevant loading, empty, invalid, and failure states.
  Exercise assistive technology when semantics or announcements change. Run the
  project's accessibility checks when configured; they find only some barriers.
- Lay out by available space and content; check text zoom, contrast, reduced motion,
  themes, and input methods. Preserve essential content/links without JavaScript
  where progressive enhancement is supported. Reuse existing design tokens and
  components.
- Where visual regression tests exist, cover the supported themes, viewport
  widths, and zoom levels for changed shared components or pages. Update
  baselines only for intended changes after reviewing the image diffs.
- Clean up listeners, observers, timers, and obsolete requests; prevent duplicate
  subscriptions and stale responses overwriting new state. Isolate storage/network
  failures from unrelated interactions. Register scroll, touch, and wheel listeners
  as passive unless they call `preventDefault()`.
- Derive values from component inputs and shared state while rendering instead of
  copying them into local state, where they go stale. Run what a user action
  causes in its handler. Keep effects and watchers for external systems.
- Define components at module scope. A component defined during render is new on
  each render, so it remounts and loses focus and typed input.
- Preserve history, reloadable deep links, and URL/base-path contracts; persist
  navigation information needed after reload. Read one-shot URL values (sign-in
  returns, error codes, verification tokens) once at startup, before routing or
  history synchronization rewrites the address, then remove them. Test by
  loading the URL directly, not only by navigating to it.
- Measure production output before optimizing. Reserve media dimensions, size/
  compress assets, and defer noncritical work; avoid speculative preloading/caching.
  Use immutable caching only for URLs whose contents never change. Set HTML
  freshness and asset retention so supported clients can load the URLs they receive.
- Verify generated hosting rules (headers, redirects, routes) as the deployed host
  serves them; local servers can merge or accept what the host ignores. Never rely
  on a host merging duplicate rules for one path pattern.
- For public indexable pages, keep titles, descriptions, canonicals, structured
  data, feeds, and sitemaps accurate and consistent with visible content.

## Braindance

- The router rewrites the address as soon as it starts, so "at startup" means inside `startBraindance`, before React
  mounts. Kotlin reads the sign-in markers (`?complete`, `?mfa_required` with its `mfa_methods`, `?auth_error`) there,
  through `consumeBrowserAuthReturn`, and hands each to the screen holder that uses it, which takes it once. The
  connect markers (`?linked`, `?link_error`) are read only on `/account`, go to Account without opening sign-in, and
  are taken once there.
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
