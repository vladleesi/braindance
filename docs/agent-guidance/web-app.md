# Web application
- Put logic that more than one platform runs in Kotlin, in `core`, `persistence` and `shared`: requests, sign-in and
  session storage, view models, the validation rules the API relies on, and library sync. The facade in
  `webApp/src/jsMain` only exports that logic to the web and holds none of its own. Put logic only the web needs in
  TypeScript in `webApp/src/app`, with Vitest tests: the page-cache guard, browser preferences, routing (history and
  page mapping), share links, and web-only formatting. Ask of each piece whether Android or iOS runs it too. TypeScript
  never makes API requests, reads or writes sign-in or session storage, or builds an API address. Its one storage module
  (`bridge/preferences.ts`) saves only the theme, the library view, the version whose What's new page was opened last,
  the stage whose development note on Home was closed, and the answer to whether visits may be counted, and a test
  proves it never names a session key. A new key
  needs its words in both privacy pages, which a test checks. See `docs/development.md#web-app-runtime`.
- Keep a component, hook, or helper in the app file that uses it until a second one needs it. Only a page's section, or
  logic that has its own test, may get a file sooner, in its feature's folder, `components/<area>/`.
- Then move it to the closest folder both files share: the owning feature's for a feature's part, and `components/ui/`
  only for a part no feature owns. Give a hook that moves its own `useName.ts`, as in `components/ui/useDismiss.ts` and
  not as `usePhoneLayout` in `components/browse/PageParts.tsx`, unless it serves the context or component beside it.
- Create nothing for a caller that does not exist yet. Split an older file only when a change next rewrites it.
- Treat the generated typings (`braindance.d.mts`) as the facade's API and read them rather than guessing. Export only
  strings, numbers, booleans, arrays, nullable forms, listener functions, and the facade's own classes and enums. No
  `Long`, Kotlin collections, flows, jobs, or Ktor and kotlinx types, and no token, password, code, or nonce in any
  view. `:webApp:checkWebTypings` and the facade's warnings-as-errors compilation enforce this.
- Start Kotlin once per page with `startBraindance`. Read state with `useObservable` and rely on `subscribe`, never on
  a change right after a command. The router owns screen holders and disposes them: never dispose one in an effect.
- Review bridge code with extra care: `Observable`, `DerivedView`, `HolderScope`, `useObservable`, `bridge/start.ts`,
  and anything else that passes values, listeners, or disposers between Kotlin and TypeScript. A bug there breaks
  every page, and the React tests' fakes hide it. Check each change line by line against what React's
  `useSyncExternalStore` needs. `get` returns the same instance until the value changes. A listener runs once after
  each change and never during `subscribe`. Unsubscribing twice is harmless. A disposed holder never changes state
  again. Test both sides: the Kotlin rules in `BridgeTest` (`:webApp:jsBrowserTest`), and the compiled library through
  React in `kotlinBridge.test.tsx` (`:webApp:webTest`), never only against `FakeObservable`. Prove each new test fails
  under a named deliberate bug in a disposable copy.
- Keep HTML metadata, favicons, the inline theme script, and the site's static files in `webApp` (`index.html`,
  `src/jsMain/resources`). Put logic and rules that Android and iOS also need in `core`.
- Give every element that opens a page a real link through `Link` or `ButtonLink` with a path from Kotlin, so
  modified and middle clicks reach the browser.
- Give every page a browser tab title with `usePageTitle(name)` once its name is known. Home keeps "Braindance".
- Keep the content security policy strict: scripts and styles only from the site's files, with one inline script, the
  theme script of `index.html`, allowed by a hash the build computes (nothing else inline, no inline `<style>` or
  `style=""` in HTML, and never `unsafe-inline`), requests only to this environment's API, images only from the API,
  IGDB, and YouTube's thumbnails, and YouTube's privacy-enhanced player only after a click. The build adds Google's
  `gtag/js` script (by its path alone), Google Analytics' two hosts and a Sentry ingest host only when its repository
  variable is set. Change
  `webContentSecurityPolicy` and the CI policy check together.
- Keep visit counting's rules in Kotlin, in `core`'s `analytics` package: the event names, their parameters, when each is
  reported, the page names, and what a stored answer means. TypeScript (`analytics/`) holds only what a page has: the
  box, Google's script and its cookies, the order of its commands, and the states of loading it. Never name a shared
  event in TypeScript, never send a search text, a list or user ID, an address with a query, or an account value, and
  change `AnalyticsChoice.TEXT_VERSION`, the box's words and the privacy policy together.
- Pin npm packages exactly in `package-lock.json` and install them only through Gradle (`npm ci --ignore-scripts`).
  Never add `ws`: Ktor imports it only in Node, and Vite replaces it with an empty module. Keep `@js-joda/core` at the
  version kotlinx-datetime declares.
- Avoid hard-coded mobile widths, user-agent branching, and assumptions about filesystem, threading, or process
  lifetime in browser code. Lay out with `em` breakpoints and `rem` font sizes.
- Keep browser route serialization deterministic: Kotlin's route table is the only parser and path builder.
- Give every fixed Web address a page in `webPages` (`webApp/build.gradle.kts`) and every ID address a route in
  `_worker.js`, `_routes.json`, and `_redirects`. Other addresses answer 404. Keep the link-preview worker free of
  dependencies, never cache HTML in it, and test it with `node --test webApp/src/edgeTest/*.test.mjs`. See
  `docs/development.md#search-and-link-previews`.
- Kotlin/JS export, Vite, and Biome change between releases: check release notes and the generated typings before
  upgrades, and avoid depending on undocumented generated output.

## Web performance and delivery
- Measure Web startup and bundles from a production distribution (`:webApp:webDistribution`).
- Keep initial dependencies and assets small. `:webApp:webBudget` checks the initial load, the Kotlin chunk, each page
  chunk, the reader's worker, all CSS, and the fonts. Inspect production output before accepting a material dependency,
  large font, or image, and remove unused variants. Never raise a limit to make a change fit without the owner's
  approval.
- Add no hand-written `preload`, `modulepreload`, `preconnect`, or `dns-prefetch` links. Preload only measured,
  startup-critical fonts or images. The one exception is what `webDistribution` generates: a `modulepreload` of a fixed
  page's own lazy chunk and its static imports, between that page's `page-code` markers. The worker removes them from
  game, giveaway, and event pages. Never name another page's code, and keep sign-in and account code to their pages.
- Home's page file carries its banner (`webApp/home-frame.html`), so the headline shows before any code arrives. When
  `HomeHero`'s words or markup change, change that file with it, or `homeFrame.test.tsx` fails.
- Keep each page in its own chunk, loaded when it first opens, and keep sign-in and account code out of the initial
  load.
- Keep verbose HTTP logging and development diagnostics out of production builds. Preserve source maps only according
  to the deployment's debugging and exposure policy.
- Deploy the generated production distribution as static files with HTTPS and compression.
- `_headers` serves `assets/` as immutable because Vite names every file there by its content. Nothing else may be
  cached that way, because other files keep their names when they change. If the page ever loads a file from outside
  `assets/` that changes between builds, or a file in `assets/` without a content hash in its name, fix the build
  before deploying.

## Runtime evidence
- For console, network, performance, Lighthouse, or memory evidence, use the isolated Chrome DevTools browser when the
  agent has it. Point it at a fixture production distribution (`./gradlew -PAPI_FIXTURES=true :webApp:webDistribution`,
  then `node webApp/src/e2eTest/serve.mjs webApp/build/dist/web <port>`), at `:webApp:webDev` on port 8080 with a
  locally run API on port 8081 (see `docs/development.md#configure-client-builds`), or at public pages. Never point it
  at production with a sign-in.
- Use Claude in Chrome only when the owner asks for work in their signed-in browser.
- Without DevTools, use `webE2e`, `webShots`, or a CDP script, and name the evidence that is missing.
- State headless mode, throttling, and the number of runs with every performance claim.
