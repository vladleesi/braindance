# Web application
- Keep the browser target on Kotlin/Wasm with `browser()` and executable binaries. Use `ComposeViewport` with an
  explicitly sized HTML host; do not reintroduce deprecated `CanvasBasedWindow` or global DOM mutations from common
  code.
- Keep HTML metadata, favicons, browser bootstrap files, and web-only static assets in `webApp`. Put reusable fonts,
  images, strings, UI, and business logic in `shared` Compose resources and common source sets.
- Isolate browser APIs and JavaScript interop in `wasmJsMain` or small `webApp` adapters.
- Integrate URL/history, document metadata, external links, clipboard, and storage through browser-specific code.
- Keep `WebAppHost` around the Web app's content: it supplies resource loading, lazy-layout prefetching, and link
  handling that Compose's Web host lacks. Give every element that opens a screen `Modifier.routeLink(route)` (cards get
  it through `cardClickable`). See `docs/development.md#web-app-runtime`.
- Give every screen a browser tab title with `PageTitle(route, title)` once its title is known. Call it inside the
  screen's composable, next to the title the screen shows, never in its route's `Content`. Home keeps "Braindance".
- Avoid hard-coded mobile widths, user-agent branching, and assumptions about filesystem, threading, or process
  lifetime in browser code.
- Keep browser route serialization deterministic.
- Give every fixed Web address a page in `webPages` (`webApp/build.gradle.kts`) and every ID address a route in
  `_worker.js`, `_routes.json`, and `_redirects`; other addresses answer 404. Keep the link-preview worker free of
  dependencies, never cache HTML in it, and test it with `node --test webApp/src/edgeTest/*.test.mjs`. See
  `docs/development.md#search-and-link-previews`.
- Kotlin/Wasm requires modern browsers with WasmGC. Add a Kotlin/JS compatibility target only when supported-browser
  requirements demand it; if added, share web code through the default `webMain` hierarchy instead of duplicating it.
- Treat Compose web and Kotlin/Wasm as Beta platform surfaces: check release notes before upgrades and avoid
  depending on undocumented generated output.

## Web performance and delivery
- Measure Web startup and bundles from a production browser distribution; development bundles and hot-reload
  timing are not representative.
- Keep initial dependencies and assets small. Inspect production output before accepting a material dependency,
  large font, or image; remove unused variants.
- Preload only measured, startup-critical fonts or images. Prefer browser `<link rel="preload">` for fetching and the
  Compose resource preload APIs when decoding also causes visible first-render flicker; do not preload entire screens.
- In Web recomposition, use `derivedStateOf` only for rapidly changing state with coarser UI needs; defer state reads.
- Add Web caches, stability annotations, or custom Webpack tuning only with profiling evidence and a clear
  invalidation or rollback strategy.
- Use suspend APIs for browser network and decoding work.
- Keep verbose HTTP logging and development diagnostics out of production builds. Preserve source maps only according
  to the deployment's debugging and exposure policy.
- Deploy the generated production distribution as static files with HTTPS, compression, and the correct
  `application/wasm` MIME type.
- `_headers` serves `composeResources/` as immutable because the app requests those files with a content
  fingerprint in the `v` query (`WebResourcesFingerprint` in the root build script, applied by
  `configureVersionedWebResources()` and the page's preloads). An unfingerprinted request would keep a stale file for
  a year. So whenever you upgrade Compose Multiplatform, Kotlin, Coil, Koin, or any other library that serves Compose
  resources, or change how resources are loaded, preloaded, or served, check the production distribution in a
  browser: every `composeResources/` request ends in the same `?v=` as the preloads, each file loads once, and the
  console reports no unused preload. If not, stop and fix the mapping first. Any new input that changes resource
  contents must feed the fingerprint; if a cached copy must be replaced without a content change, bump its salt.
