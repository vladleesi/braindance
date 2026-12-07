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
  failures from unrelated interactions.
- Preserve history, reloadable deep links, and URL/base-path contracts; persist
  navigation information needed after reload. Read one-shot URL values (sign-in
  returns, error codes, verification tokens) once at startup, before routing or
  history synchronization rewrites the address, then remove them. Test by
  loading the URL directly, not only by navigating to it.
- Measure production output before optimizing. Reserve media dimensions, size/
  compress assets, and defer noncritical work; avoid speculative preloading/caching.
  Use immutable caching only for URLs whose contents never change. Set HTML
  freshness and asset retention so supported clients can load the URLs they receive.
- For public indexable pages, keep titles, descriptions, canonicals, structured
  data, feeds, and sitemaps accurate and consistent with visible content.

## Braindance

- A screen that needs a one-shot marker from the address (the return from a sign-in provider, `?mfa_required`,
  `?auth_error`) reads it itself when it is first composed. A page opened at that address restores the screen before
  any effect runs, so a handler elsewhere that "takes" the marker later finds the screen already built and nothing
  happens. Test it with the page opened at the return address, not only with a click path that reaches the screen.
- Sign-in and account calls fail as "no connection" when the browser cannot read the response, whatever the server did.
  When a call fails that way but the change happened (it shows after a reload), or a revoked session shows a
  connection error, check the response headers first (`CorsContractTest` in the private backend repository). Map the
  `Network` problem only to real transport failures.
- A change to one item of a loaded page updates that item in place. Other changes reload in the background and keep
  the page on screen, with placeholders only for the first load. Nothing replaces a loaded page with a spinner.
- Codes, passwords, and one-time values live in `remember`, never `rememberSaveable`. Every field has a length limit.
  A link the app follows because an API named it is checked against an allowlist first (`isProviderSignInUrl`), and
  content drawn from an API answer, such as a QR code, is limited to the one scheme it is for and draws nothing when
  it does not fit.
- No screen says whether an address has an account: the first sign-in step goes to the password step for everyone, and
  someone new chooses Create an account there.
- Cached account data lives in memory only (`AccountCache`), is emptied by whatever ends a session (sign-out, expiry,
  another sign-in), and is offered only for the signed-in user's id. The one thing kept on disk is the account's display
  name, inside the encrypted session on Android and iOS and never in browser storage, so it goes with the session. Do not
  persist device lists, addresses, or tokens for a faster first frame.
- Before delivering a changed sign-in or account flow, run it in a browser against the local API or a fake one:
  sign in, reload on the account page, sign out another device, a revoked session, an invalid address, and a failed
  call. Say which of these you could not run.
