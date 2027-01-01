# Developing Braindance

This guide covers building, running, and validating the Android, iOS, and Web clients. Run commands from the
repository root and install only the tooling you need. To send feedback, see
[CONTRIBUTING.md](../CONTRIBUTING.md).

## Requirements

- JDK 21 and the checked-in Gradle wrapper. Detekt 1.23.8 cannot run on JDK 25.
- Android: Android Studio Rabbit 2 (2026.2.2) or newer with AGP 9.5 support and SDK Platform 37.1;
  minimum supported device API 24.
- iOS: macOS, Xcode, and an iOS Simulator; minimum iOS 15.0. Device builds need your own signing configuration.
- Web: no further tooling. Gradle downloads Node.js 24 and installs the web app's npm packages exactly as
  `webApp/package-lock.json` lists them, without install scripts. The app needs an up-to-date browser: the build
  targets ES2022 and its styles use `:has()`.

`core` owns the data, sign-in, and ViewModel logic without Compose, with the browser implementations of its platform
code. `shared` builds the Compose UI for Android and iOS on top of it. `androidApp` and `iosApp` are the mobile hosts.
`webApp` is the web app: a Kotlin/JS facade that exports `core`'s logic (`src/jsMain`), a React and TypeScript UI
(`src/app`), the HTML shell, and the site's static files. `persistence` keeps the player's library on the device for the
Android and iOS apps, in a Room database with the sync that keeps it in step with the server, and the web never uses it.
Keep platform APIs in platform source sets or hosts, and never put API credentials in client code or builds.

## Configure client builds

Add this line to the ignored root `local.properties`, creating it if needed:

```properties
API_FIXTURES=true
```

- **`API_FIXTURES=true`** serves invented games, giveaways, and plain-color images from the app itself, on every
  platform, with no API or network. Builds without the flag contain no fixture code.
- **Environments.** Only three builds use production: Android `release` (the store app), iOS Release (the App Store
  app), and the production web app (`WEB_ENVIRONMENT=production`, set by CI on master). Every other build (Android
  `debug`, `staging`, and benchmark types, iOS Debug, the staging web app, and every local web build) uses staging,
  and no such build contains a production address: Android writes each build type's own values into its BuildConfig,
  the web module reads only its own environment's values, and the shared module receives production values only for
  iOS Release. The settings are
  deployment values, never code; maintainers keep them in `local.properties`, CI in repository secrets and variables:

  | Setting | Production | Staging |
  | --- | --- | --- |
  | API | `BACKEND_BASE_URL` (secret) | `STAGING_BACKEND_BASE_URL` (secret) |
  | Web app | `WEB_APP_URL` (variable) | `STAGING_WEB_APP_URL` (variable) |
  | Google web client | `GOOGLE_WEB_CLIENT_ID` (variable) | `STAGING_GOOGLE_WEB_CLIENT_ID` (variable) |
  | Google Analytics measurement ID (web only, optional) | `GA_MEASUREMENT_ID` (variable) | `STAGING_GA_MEASUREMENT_ID` (variable) |
  | Sentry DSN (web only, optional) | `SENTRY_WEB_DSN` (variable) | the same variable |

  A build without a web app opens no app links. A web build without an API (fixtures aside) starts, makes no
  requests, and shows each page's usual message that it could not load. Android and iOS builds need an API. Setting
  fixtures and an API fails the build. The API is maintained privately
  and is not part of this repository; [openapi.json](openapi.json) describes what the clients use.
- **A locally run API**, for maintainers with access to it, takes `STAGING_BACKEND_BASE_URL=http://localhost:8081`
  (any port): development builds use the staging slot. Plain HTTP is accepted only for `localhost` and `127.0.0.1`,
  and never for a production build. To try the Web app against it, start the API on port 8081 with
  `CORS_ALLOWED_ORIGINS=http://localhost:8080`, then run
  `./gradlew -PAPI_FIXTURES=false -PSTAGING_BACKEND_BASE_URL=http://localhost:8081 :webApp:webDev` and open
  `http://localhost:8080/`. The development server handles direct app links and serves the static 404 for unmatched
  browser URLs. React changes apply at once. Restart it after a Kotlin change.

The last two rows are public identifiers, since the page's source holds them, and a build without them has no visit
counting and no error reports: no box, no link, no script, and none of their hosts in the page policy. A malformed value
fails `viteBuild` and `webDev` with a message that names the property, never its value. Pull requests and local builds
leave them out, so keep them out of `local.properties` too. See
[Visit counting and error reports](#visit-counting-and-error-reports).

Android Studio adds `sdk.dir` to this file itself; command-line builds without it need `ANDROID_HOME` or `sdk.dir`.
Gradle properties (`-PAPI_FIXTURES=true`, or `ORG_GRADLE_PROJECT_*` variables) override `local.properties`.
Rebuild after changing either.

Crash reporting and signed Android staging builds for testers need local Firebase configuration and signing
files; builds work without them. See [Firebase](firebase.md).

### Sign-in settings

Sign-in works without any setting: email and password, and passkeys where the platform supports them. The providers
need their public client IDs from the API owner, which belong in ignored files:

- **Android:** `GOOGLE_WEB_CLIENT_ID` and `STAGING_GOOGLE_WEB_CLIENT_ID` (above). Credential Manager asks Google for
  an ID token with that audience. Without it, Continue with Google is hidden.
- **iOS:** an ignored `iosApp/auth.xcconfig` with each configuration's values (the tracked `iosApp/Config.xcconfig`
  includes it, after `version.xcconfig`, and holds the empty defaults), for example
  `GOOGLE_IOS_CLIENT_ID = <production iOS client>`, `GOOGLE_IOS_CLIENT_ID[config=Debug] = <staging iOS client>`, the
  matching `GOOGLE_IOS_REVERSED_CLIENT_ID` (Google Sign-In's callback scheme), and `PASSKEY_DOMAIN` (the API's
  `WEBAUTHN_RP_ID`, with the staging web host for Debug). Without them the app hides Google and passkeys. Sign in with
  Apple and passkeys need the app's Apple capabilities and the domain's `apple-app-site-association`.
- **Web:** nothing. Google runs through the API's redirect flow and returns to `/sign-in`. Connecting Google in Sign-in
  and security uses the same flow and returns to `/settings/security`. Apple is hidden on the web and on iOS until the
  Apple Developer account exists, because the API has no Apple sign-in configured yet. Account lists no Apple method on
  any platform for the same reason, even for an Apple identity that is connected (`showApple = false` in
  `AccountActions.kt` and the web's `AccountScreen.kt`).
- **App Check:** release builds with the Firebase configuration attest with Play Integrity or App Attest. Android
  debug builds with it use the debug provider, whose token is registered in the Firebase console; iOS debug builds
  run without Firebase and send no token.

Sessions stay on the device: Android encrypts them under an Android Keystore key, iOS keeps them in the Keychain
(this device only), and the web app holds its access token in memory with the refresh token in an HttpOnly cookie.

## Run a client

| Platform | Start |
| --- | --- |
| Android | Run `androidApp` in Android Studio or `./gradlew :androidApp:assembleDebug`. |
| iOS | Open `iosApp/iosApp.xcodeproj` in Xcode and run `iosApp` on an iOS Simulator. |
| Web | Run `./gradlew :webApp:webDev` and open `http://localhost:8080/`. |

Android APKs are in `androidApp/build/outputs/apk/debug/`. Xcode invokes
`:shared:embedAndSignAppleFrameworkForXcode`; configure your own development team and bundle identifier for devices
or distribution.

## Code style

- Follow `.editorconfig`: four-space indentation, 120-character lines, and trailing commas. `./gradlew ktlintFormat
  detekt` applies and checks most rules. ktlint does not join a call's only argument with its line, so do it by hand.
- Use explicit imports and short names instead of fully qualified ones; use import aliases for name conflicts.
- Name every parameter, property, local, and lambda parameter for the value it holds, so a reader can tell its type
  and role from the name alone. A view model parameter is `viewModel` when a function takes one. When it takes several,
  name each for its type, such as `searchViewModel` and `discoverViewModel`. Name a collection for what it holds, such
  as `jobs` for a list of `Job`s. Never give a value a domain word that names something else, such as `sections` for a
  view model, and avoid stutter such as `topOfYearYear`. Booleans read as a statement (`isLoaded`, `showRank`), and
  test helpers follow the same rules.
- Group Kotlin code by feature, not by layer. A feature's view models, their state and rules, its screens, and the
  components only it uses go in `ui.<feature>`, such as `ui.library` or `ui.game`, in `core` and `shared` alike. The
  data a feature reads goes in `data.<feature>`, its models, remote source, and repository together. Code that several
  features use goes in `ui.common` (view model bases, `SectionState`, card models) or `ui.components` (generic
  composables), and app-wide code stays in `navigation`, `koin`, `system`, `logger`, and `utils`. Add no layer
  packages such as `viewmodels`, `screens`, `models`, `repository`, or `domain`. A test lives in its subject's package.
  Never move `navigation.routes`, `data.auth`, or `persistence`, whose class names devices store, or the web facade's
  `web` package.
- Declare one top-level class, interface, or object per file, named after it. A private type only that file uses may
  stay. Name a file for its type or for what its functions have in common, and keep helpers no feature depends on out
  of a feature's file (`persistence/JsonColumns.kt`, not `LibraryJson.kt`).
- Place the web app's components, hooks, and helpers by the rule in [web-app.md](agent-guidance/web-app.md).
- Use `kotlin.time.Duration` and its overloads (`delay(350.milliseconds)`), not `Long` milliseconds. Convert only for an
  API that takes a number, such as `tween(durationMillis)`, and put the unit in that constant's name.
- Declare dependency and plugin versions only in `gradle/libs.versions.toml` and use its aliases in build files.
- Keep a type that only carries a request or an answer of the API a plain `@Serializable class` when nothing compares,
  copies, or prints it. A data class adds `copy`, `equals`, `hashCode`, and `toString` to the web app's first download.
  Make it a data class again when code needs one of them: `==` on a plain class compiles and compares identity.
- Pass business dependencies through constructors. In suspending code, catch `CancellationException` in its own clause
  before any broad `catch` and rethrow it.
- Name a composable's root `Modifier` parameter `modifier`. Detekt's `ComposableParamOrder` rule checks that
  required parameters come first, followed by `modifier: Modifier = Modifier` and other optional parameters.
  A trailing lambda can come last.
- Use `Dimens.space*` for general spacing, `CornerShapes` for corners, and shared buttons from `Buttons.kt`. Follow the
  [product design guide](design/README.md). Give each new UI component an `internal fun <Name>Preview()` with
  `@Preview` in the same file. Wrap sample data and no-op callbacks in `BraindanceTheme` so it previews without a
  ViewModel.
- Write KDoc and comments for the next person who changes the code. Say why it exists or does something unusual,
  such as the platform behavior it works around or the failure it prevents. Explain how only where the code cannot
  show it, and skip comments that repeat the code. Keep them short and plain.
- Start new source files with `SPDX-License-Identifier: LicenseRef-All-Rights-Reserved`; see
  [licensing](../CONTRIBUTING.md#licensing).

## Design system

The rules are in the [product design guide](design/README.md). Every screen shows the canvas color, which
`NavigationScaffold` paints once, so screens add no background of their own. The bottom bar and rail use the darker
chrome color. Build new screens from these shared pieces in
`shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui` before adding new ones:

### Theme colors

Components read the active palette through the roles in `ui/style/Colors.kt`. The roles include `navBar` (chrome),
`background` (canvas), `surface`, `secondary`, `secondaryVariant`, `tonal` (tonal buttons), `shimmer`, `divider`,
`foreground` (text and icons), `secondaryText`, `mutedText`, `disabledText`, `disabledFill`, `accent`, `danger`
(`error`), and `success` (`positive`), with `onDanger` and `onSuccess` for labels on their fills. `BraindanceTheme` provides the palette
(`AppColors`) as `LocalAppColors`, builds the typography and Material's colors from it, and sets `foreground` as the
default content color.

- Read roles in composition. Code that draws or builds a brush outside composition takes the colors as parameters, or
  `remember`s the brush keyed by them. A `Modifier.Node` reads `currentValueOf(LocalAppColors)` while drawing, as
  `focusRing` does. The roles come from a static composition local, so reading them costs no tracking.
- Fixed colors are for two cases only: brand artwork (the logo, its trail, the score rings, the avatar), and what sits
  on photos and video, which stay dark in any theme (`onMedia`, `black`, the overlay scrims).
- Error uses the design's red, `#FF7A7A` on dark and `#C42B3A` on light, and success digital green `#009F6B` in both
  themes. Read them as `danger` and `success`, and see the color table in `docs/design/README.md`.
- Do not add color literals in components. A new color is a new role in `AppColors`, with a value in every palette.
- Settings' Appearance controls on Android and iOS and the web app's theme picker offer Light, System, and Dark.
  System is the default and follows changes to device or browser appearance. The app stores the choice locally and
  the platform hosts apply it to browser chrome and native system bars.
  The web app has its own copy of the palette in `webApp/src/app/styles/tokens.css`. Keep it, the colors and storage
  key in the inline theme script of `webApp/index.html`, and `THEME_KEY` in `core` in step with `Colors.kt` and the
  preference.
- The Library's grid or list choice is a device setting kept beside the theme (`braindance.libraryView`, `grid` or
  `list`, in the apps' preferences, with `LibraryViewMode` and `LibraryViewChoice` in `core` and `shared`). A missing or
  unknown value reads as the grid, and signing out leaves it alone. The list is one column of rows on every window
  size. On Android the backup rules leave the file out, as they do the theme. On iOS the choice is in the app's
  `NSUserDefaults`, which iCloud and computer backups include, as they do the theme.
- The version whose What's new was last opened is kept the same way (`braindance.changelogSeen`, a version such as
  `0.40.0`, with `ChangelogSeen` in `shared`, and in the web app's preferences). Settings shows the New tag on What's
  new while it differs from this build's version. A missing, unknown, or non-text value reads as never opened.
- The web app also remembers the stage whose development note on Home was closed (`braindance.developmentNoteHidden`,
  a short word such as `android-alpha`, in the web app's preferences only). The note shows unless the stored word is the
  build's stage (`developmentStage`), so a missing or odd value shows it, and a new stage brings it back once. It is not
  synced with the account. The privacy policy names it, and `privacyStorage.test.ts` fails when a stored key has no
  words there.
- The web app keeps the answer to whether visits may be counted (`braindance.analyticsChoice`, such as
  `allow-2026-12-26-1`: the answer, the UTC day it was given, and the version of the box's text, in the web app's
  preferences only). `AnalyticsChoice` in `core` says what the word means: a No holds for 6 months and an Allow for 12,
  both counted in calendar months from the day, and an answer given under another text version, from a day to come, or
  malformed asks again. Unlike the other keys it follows the browser's other tabs.

| Piece | Where | Use |
| --- | --- | --- |
| Colors, `CornerShapes`, `Dimens`, typography | `style/` | Tokens: color roles, the three corner shapes, spacing, text styles |
| `pageColumn`, `pageWidth`, `pageGutter` | `components/PageColumn.kt` | Page layout; see [page layout](#page-layout) |
| `SupportingPaneLayout` | `components/SupportingPane.kt` | One item's main content with its facts in a pane beside it when both fit, as on a tablet's giveaway page |
| `TopLevelTopAppBar`, `TopAppBar`, `ProfileButton` | `components/TopAppBar.kt` | A screen's own title, back button, and actions, and the account button. See [top bars](#top-bars) |
| `TopBarLayout` | `components/TopBarLayout.kt` | A screen's own bar above its scrolling content, for title and list screens |
| `DataCredits` | `components/DataCredits.kt` | Linked data credits in Settings |
| `PrimaryButton`, `TonalButton`, `OutlineButton` | `components/Buttons.kt` | The main action, secondary actions, and links inside cards |
| `TonalLabelButton`, `TonalIconButton`, `ButtonSize` | `components/Buttons.kt` | A tonal pill with an icon and a label, and an icon-only tile, in the wishlist toggle's proportions. `ButtonSize.Regular` is 48 dp tall with 20 dp side padding and icon. `Compact` is 40 dp with 16 dp and an 18 dp icon, for dense groups of links such as a game's; keep 8 dp between compact buttons, as they are under the touch-target guideline |
| `SurfaceCard`, `SurfaceTile` | `components/Surfaces.kt` | Containers: cards and panels, and compact tiles |
| `LinkRow`, `LinkDivider` | `components/LinkRow.kt` | Rows of links on a card, such as Profile's links |
| `GameLinks` | `game/GameLinks.kt` | A compact panel for a game's stores, websites, and social links |
| `Tag` | `components/Tag.kt` | The slanted label for every state, kind and rank, in a `TagTone` and a `TagSize` |
| `RunningHead`, `PageHead`, `PageAbove` | `components/` | The strap line over a page: a kicker, or the way back to the page above |
| `CountHeading`, `CountText` | `components/` | A number as an italic numeral beside its title or its word |
| `PlannedPage`, `PlannedPanel`, `ComingSoonAction` | `components/PlannedPage.kt`, `PlannedPanel.kt`, `ComingSoon.kt` | Placeholders for planned features |
| `PosterHeading`, `LastScene`, `Mascot` | `components/` | Home's headline, its closing panel, and BD |
| `MorePill` | `components/MorePill.kt` | The outlined "+N more" and "Show less" pill of a game hero's lists line (24 dp) and editions (40 dp on phones, 36 dp from a tablet up). Platforms draw their own inline pill in `PlatformFact` |
| `CardCover`, `CarouselSection` | `components/` | Game covers and horizontal rows of them |
| `MediaGallery`, `MediaViewer`, `MediaGalleryState` | `components/media/` | A game's videos and screenshots: a preview, thumbnails, and the full-screen viewer |
| `ShareButton` | `components/Share.kt` | Sharing a game, giveaway, event, or list; see [sharing](#sharing) |
| `BraindanceWordmark`, `BraindanceMark` | `style/icons/` | The logo and the small mark |

### Page layout

Every screen lays out its content in the same page column, at most `Dimens.pageMaxWidth` (1920 dp) wide and centered
beside the navigation, so the content's edges stay in place when you switch screens. Its side margin,
`pageGutter()`, is 16 dp at every window size. The navigation stays at the window's edge at every width.

- Pages are mostly grids of covers, so a wider window shows more of them instead of empty space, as in other media
  catalogs. Paged grids fit as many columns as their minimum card width allows. Only windows wider than about
  2200 dp leave spare width, split evenly on both sides of the column.

- The top bar takes the page's width as `maxContentWidth`, so its back button, title, and actions line up with the
  content. Backgrounds and full-bleed artwork, such as the game details hero, still span the whole width.
- Inside the column, running text, the search field, and placeholder cards keep their readable width
  (`Dimens.readableTextWidth`, 720 dp), aligned to its start.
- Scrolling containers span the whole width so the wheel also works over the margins: apply `pageColumn` after
  `verticalScroll`, inset lazy grids and lists with `pageSidePadding`, and let carousels take `pageWidth` and inset
  their cards by the gutter.

### Window sizes

Android and iOS have phone and tablet layouts, chosen by the window's width rather than the device, so they follow
rotation, split screen, and foldables. The breakpoints, with the [Material window size classes][window-size-classes]
they fall in:

| Width | Material class | What changes |
| --- | --- | --- |
| Below 600 dp | Compact | Phone layouts and the bottom navigation bar |
| 600 dp | Medium | Tablet layouts and the navigation rail (`isLargeWindow()`) |
| 1600 dp | Extra-large | The game gallery's thumbnails move into a rail beside the preview (`isExtraLargeWindow()`) |
| About 2200 dp | Extra-large | The page column reaches 1920 dp, and wider windows add equal margins around it |

- Text keeps a readable line length: paragraphs, the search field, and forms stay at most
  `Dimens.readableTextWidth` (720 dp), at the start of their column.
- Media grow with their column. The game gallery's preview is at most 1440 dp wide and 75% of the window's height,
  so the whole gallery still fits on a landscape phone. Its rail waits for an extra-large window, because in a
  narrower one the preview beside it would be too small.
- A supporting pane (`SupportingPaneLayout`) is `SupportingPaneWidth` wide at the column's end, top-aligned with the
  main content. Where the main content would get narrower than its minimum, the pane moves below it.
- A layout whose width can change while it shows, through rotation or a resized window, must follow at once.
  `animateContentSize` animates the width too, so fix the width before it (`fillMaxWidth()`) when only the height
  should ease.

The web app is built with React in `webApp/src/app` (see [Web app runtime](#web-app-runtime)), and its header,
footer, and phone bars follow the [product design guide](design/README.md). The Compose app has no desktop layout.

#### A game's page before its details

A card hands nothing over when it opens a game. `KnownGames` in `core` remembers the top of the page for the newest 500
games that any list, search, profile, library page, or details answer named, in memory only. `GameDetailsViewModel`
starts with what it knows as the `preview` of `Loading`, and keeps it in `Error`. Both UIs draw the preview with the
components of the loaded page, so the cover and the title are the same elements before and after, and nothing moves.
Placeholders keep the places of the rest and show after 150 ms. `expectsBackdrop` keeps the picture's place unless the
API said that the game has none (`has_backdrop`). A new source of game cards must fill `KnownGames` too.

#### Top bars

- Top-level bars are 64 dp. Use `TopAppBar(showBackButton = true)` for screen navigation. Game Details sets the
  position for all Back buttons: the 44 dp button starts at `pageGutter()` and sits 12 dp below the status bar.
  `Dimens.backTopBarHeight` reserves the full 68 dp bar, and `Dimens.backTopBarHeightWithInsets` adds the status bar
  for hero content.
- Title and list screens keep their bar on screen above the content (`TopBarLayout`), or put it inside the scrolling
  column, as Home, Library, and Settings do. Game, giveaway, and event pages keep their bar over the hero. It starts
  clear and fills with the page title as the content scrolls under it. Loading and error states use the same Back
  position. On dark backgrounds, Back uses a stronger light ripple clipped to the circle.
- The status bar has no background on Android or iOS: every screen draws under it, and a hero's art reaches the top
  of the screen. Its icons follow the theme, except over a picture. `HeroTopAppBar` asks for light icons with
  `LightStatusBarIcons` until its bar is half full, and the hosts color the icons as `BraindanceApp` tells them.
- The game's picture is the smallest IGDB size that fills its band in the screen's own
  pixels, up to 1080p (`BackdropImage.urlFor`, `heroPictureWidth`), on phones too, where it shows in full color. The
  artwork moves with a parallax as the page scrolls (`GameHeroPicture`), shifted while drawing, so scrolling never
  recomposes. Decorative motion like this stays still when the system asks for less motion (`prefersReducedMotion()`).
- Discover's search (`SearchQueryState`) is held by `NavigationScaffold` and provided as `LocalSearchQuery`, so the
  typed text outlives Discover's screen. `Navigator.openSearch`, which every search button calls, opens Discover and
  focuses its field.
- The Compose app has no footer bar. A bar that stays on screen takes height from every page for links people rarely
  open. Add a status bar only for live state worth watching, such as being offline. Legal links, support, and the
  data credits are in Settings' About.

[window-size-classes]: https://developer.android.com/develop/adaptive-apps/guides/use-window-size-classes

## Validation

Run checks relevant to the change. The [validation workflow](../.github/workflows/build-test-push.yml) defines
the full CI environment. Shared code, Gradle, dependencies and unknown inputs select the whole KMP matrix.
Only a narrow set of prose changes can skip client builds. Hotfix and production pushes run the full matrix. See [security checks](security.md) for coverage and limitations.

| Check | Command |
| --- | --- |
| Android build | `./gradlew :androidApp:build` |
| Android unit tests | `./gradlew :androidApp:testDebugUnitTest :shared:testAndroidHostTest :core:testAndroidHostTest` |
| Android device/emulator | `./gradlew -PAPI_FIXTURES=true -PSTAGING_WEB_APP_URL=https://app.example.test :androidApp:connectedCheck :persistence:connectedAndroidDeviceTest` (the journeys read the fixture data and open links to that placeholder web app, and the persistence test opens the real database with the bundled SQLite, whose native code only a device or emulator can load) |
| Android baseline profile | `./gradlew :androidApp:generateReleaseBaselineProfile` (rooted emulator or API 33+ device, backend reachable); commit the regenerated `androidApp/src/release/generated/baselineProfiles/` |
| Web logic and facade tests | `./gradlew :core:jsBrowserTest :webApp:jsBrowserTest` (headless Chrome) |
| Web app checks | `./gradlew :webApp:webCheck` (TypeScript, including the stories, Biome, Vitest, and the size budget of a production build) |
| Production Web distribution | `./gradlew :webApp:webDistribution`, written to `webApp/build/dist/web` |
| Link-preview worker | `node --test webApp/src/edgeTest/*.test.mjs` |
| Web browser smoke test | `./gradlew -PAPI_FIXTURES=true -PSTAGING_WEB_APP_URL=https://app.example.test :webApp:webE2e` walks the main journeys on the fixture data (a list page offers Share only on a build with a web origin, here a placeholder), and `./gradlew :webApp:webE2e` checks the build with an API that cannot be reached, or with none (headless Chrome, or `CHROME_BIN`) |
| Web app in iPhone Safari | Serve a fixture distribution with `node webApp/src/e2eTest/serve.mjs webApp/build/dist/web 8090`, then `TEST_RUNNER_SITE=http://localhost:8090 xcodebuild test -project webApp/src/safariTest/SafariTest.xcodeproj -scheme SafariTest -destination 'platform=iOS Simulator,name=iPhone 17'` (real touches in Safari: the page is not enlarged at a field, pinch and double tap, the bottom bar, sheets). It needs macOS with Xcode and runs only by hand, not in CI. Run it after a change to touch, fields, sheets or the phone's bars. Safari keeps the built files of an address for good, so give a build with an edited file a port not used before |
| iOS Simulator framework | `./gradlew :shared:linkDebugFrameworkIosSimulatorArm64` |
| iOS Simulator tests | `./gradlew :shared:iosSimulatorArm64Test :core:iosSimulatorArm64Test :persistence:iosSimulatorArm64Test` (the persistence tests run only here: its common tests have no Android target) |
| Common metadata of `persistence` | `./gradlew :persistence:compileCommonMainKotlinMetadata :persistence:compileIosMainKotlinMetadata` (the platform compilations each see their own actual declarations, so only these compile the code every target shares) |
| Formatting and static analysis | `./gradlew ktlintFormat detekt` |
| License notices | `python3 .github/scripts/check-licenses.py` |
| Commit messages | `python3 -B .github/scripts/check-commits.py --range origin/master..HEAD` (needs Python 3.11 or later: every subject is `type(scope): summary`, and no commit credits an AI tool) |
| Generated web strings | `python3 -I .github/scripts/generate-web-strings.py --check` and `python3 -B -m unittest discover -s .github/scripts -p 'test_generate_web_strings.py'` (the web app's shared words come from `strings.xml`. `webCheck` runs the check too, and `python3 -I .github/scripts/generate-web-strings.py` writes them again after you change a string or `webApp/web-strings.json`. It needs Python 3.9 or newer and says so when it is older, such as 3.8. `/usr/bin/python3` on macOS is 3.9, and the check and the tests run with it too) |
| Refused-text tables | `python3 -I .github/scripts/generate-refused-text.py --check` and `python3 -B -m unittest discover -s .github/scripts -p 'test_generate_refused_text.py'` (offline: the Unicode ranges in `core/unicode/refused-text-ranges.txt` against the tables in `RefusedText.kt`. Moving to a new Unicode version is in the script's own text) |
| Library recordings | `python3 .github/scripts/sync-library-recordings.py --check` and `python3 -B -m unittest discover -s .github/scripts -p 'test_sync_library_recordings.py'` (offline: the recorded answers of the library API that the persistence tests replay, against their lock and the contract) |
| Deployment scripts | `python3 -B -m unittest discover -s .github/scripts -p 'test_deploy_*.py'` (local fakes of the site, the API, Cloudflare and Discord) |
| Python scripts lint | `python3 -m venv build/ruff && build/ruff/bin/python -m pip install --no-deps --only-binary=:all: --require-hashes -r .github/ruff-requirements.txt && build/ruff/bin/ruff check --no-cache` (Ruff's blind-exception and exception-chaining rules over `.github/scripts`, set in `ruff.toml`. Reinstall only after the pinned version changes. CI installs the same hashed wheels) |
| Live journey self-test | `WEB_E2E_DIST=webApp/build/dist/web node --test webApp/src/e2eTest/live.selftest.mjs` (a production-form distribution, local servers only) |

Android connected checks need a device/emulator. CI covers API 24, 28, 31, 34, 35, 36 and 37.0, including packaged
backup rules. Use an emulator of your own for them (`ANDROID_SERIAL` picks one), because they install the debug app over
the one on the device. Fixture builds cannot also name an API: with API URLs in `local.properties`, add
`-PBACKEND_BASE_URL= -PSTAGING_BACKEND_BASE_URL=` to the fixture commands.

The app packages native code for `arm64-v8a`, `armeabi-v7a`, and `x86_64` only (`abiFilters` in
`androidApp/build.gradle.kts`). It no longer installs on a 32-bit `x86` emulator image or device: use an `x86_64` or
`arm64-v8a` image. CI's emulators are `x86_64`.

The persistence tests check their fake of the library API against answers the real API gave
(`persistence/src/commonTest/recordings/library-sync`, synthetic data only). When the API's behavior changes, its
maintainers record the answers again and `python3 .github/scripts/sync-library-recordings.py --source DIR` copies them
in with their lock. The `--check` run in CI needs no access to the API's repository. A fake that disagrees with a
recording is wrong, not the recording.

iOS checks need macOS/Xcode and target the ARM64 Simulator. Some test tasks have no test sources, so success alone
does not establish behavior coverage. Review ktlint formatting changes and report unavailable checks.
Documentation-only changes need link and accuracy checks, not an app build.

`webE2e` builds the distribution, serves it on this computer through its own `_worker.js` and `_headers`, and lets no
request leave the computer. After every step it checks for policy violations, uncaught errors, unexpected status codes,
one `h1`, alt text, named links and buttons, and sideways scrolling. Beyond the journeys, it loads Home with every file
in `assets/` blocked to prove that the inline theme script alone applies the stored theme, checks that every page
carries the script that its policy's hash allows and its own page code, and that a direct load of a fixed page requests
only scripts its HTML names. It also opens the privacy policy, the services list, and the terms at 1440 and 390 pixels
under their own policy, follows every address they name, and compares the email logo's bytes. The run without fixtures
takes the build's API URL (`STAGING_BACKEND_BASE_URL`, or `BACKEND_BASE_URL` for `WEB_ENVIRONMENT=production`), which it
never reaches, or none, as in pull request builds. It also opens two tabs of one browser context
(`newPage({ sameContextAs })`) to check that a page showing an account loads again when the other tab signs out. A
failed journey leaves its screenshot, DOM, and log in `webApp/build/e2e/`. The same test's live mode
(`:webApp:webE2eLive`), which CI runs after a staging deployment, walks a deployed site read-only instead: it reaches
only the site and the hosts the served page's policy names, sends only GET requests, adds the Access service token to
the site's requests alone, and removes the site, the API and the token from its output and artefacts.
`live.selftest.mjs` proves those rules on this computer with three local servers.
`webApp/src/edgeTest/route-vectors.json` lists the addresses every route source must read alike. The worker tests,
`RouteSourcesTest` in `core`, and `webE2e` read it.

For a visual change to the web app, `./gradlew -PAPI_FIXTURES=true :webApp:webShots` captures the main pages at seven
widths (320 to 1920) in both themes into `webApp/build/e2e/shots/`. Add `-PwebShotsCompare=<directory>` to list the
screens that differ from earlier captures, with diff images. Captures compare only with ones from the same machine. Keep
the approved set in the ignored `.local-docs/visual/web/approved/` and update it only after reviewing the change. It is an
aid for review, not a check.

Detekt runs syntax rules from `config/detekt-config.yml`. The core, persistence and shared `detektAndroidMain` tasks add
deprecation, nullable-call and dispatcher checks (`InjectDispatcher` flags `Dispatchers.IO` used in a body, and passes it
as a parameter's default) for common and Android sources using `config/detekt-type-resolution.yml` and the Android
classpath. Keep this pass focused while Detekt uses an older Kotlin compiler than the app. The Kotlin compiler
rejects unsafe nullable calls and treats deprecation warnings as errors in app code on Android, iOS, and Web.
Each Detekt task writes its HTML report under its project's `build/reports/detekt/` directory.

The API contract is [openapi.json](openapi.json), OpenAPI 3.1 as JSON. When the client's API use or the API's
behavior changes, update it, the models and `ApiConfig`, and the fixtures in `core/src/apiFixtures` together, and raise
its `info.version`. Its `info.x-min-backend-version` names the oldest API version the clients built from it work with.
Raise it in the change that makes a client depend on newer API behavior: the production web job then refuses to deploy
until the API reports that version (see [releases.md](releases.md#hotfixes)). The core module's Android unit tests
(which the shared unit task runs) check it without an OpenAPI library:

- `ApiContractTest`: the paths equal the client's endpoints, each schema has exactly its model's fields, the game
  kinds and sign-in providers equal the contract's lists, the list name and description limits equal the contract's
  `maxLength`, and the minimum API version is `MAJOR.MINOR.PATCH`.
- `ApiClientConformanceTest`: every request the app's remotes send fits its operation, its body within
  `x-max-body-bytes`, and the app reads each success answer with only the required fields, with every field, and with
  nullable fields null and unknown values in open lists (`x-extensible-enum`).
- `ApiFixtureContractTest`: every answer of the offline fixtures fits the contract, and every error status they use
  is documented.
  The fixtures hold no library or list answers: a fixture build has no sign-in routes, so it is always signed out. The
  library's remote (`LibraryRemote`) is checked by the conformance test above and by `LibraryRemoteTest`.
- `ApiContractCompatibilityTest`: nothing an installed app relies on changed since
  [openapi-released.json](openapi-released.json), the contract of the newest release published before this version,
  and the baseline names that release as `CHANGELOG.md` and `version.xcconfig` give it.
- `ContractValidatorTest`: the checks in `ContractSupport.kt` themselves. They know only the keywords the contract
  uses and refuse any other when the contract loads. Add support there, and in the API's copy of that file, before
  the contract uses a new keyword.

Size limits are machine-readable: `maxItems` and `maxLength` in the schemas, with text lengths in UTF-16 code units, and
`x-max-body-bytes`, the largest request body in bytes. It is set at the document's root for every operation, and on a
`requestBody` that allows more, such as sync's 256 KiB. The API's tests check that each limit equals what it enforces,
and the persistence tests check that a sync batch with its envelope stays within them.

A change that could break an installed app, such as a removed field or status, a field that can now be null, a new
required request field, or a lower body limit, fails the compatibility test, which prints the change's ID. If the break
is intended, add that ID with a reason to [openapi-accepted-changes.json](openapi-accepted-changes.json). The release
pull request shows these records, and reviewing it approves them. A new value in an open list needs no record. Request
bodies are compared only where the baseline lists their properties. Contracts before 0.39.0 describe bodies in prose, so
while the baseline is `app-v0.38.1`, a changed request body passes every check and needs review by eye. The API's tests
check a pinned copy of this file, so deploy a changed API before the clients that need it. The first change on each new
branch moves the baseline ([releases.md](releases.md#version-changes)).

Version and changelog rules are in [releases.md](releases.md#version-changes).

## Links

Every screen a link can open has one address on the Web app, `https://braindancegg.com`. `webPathToPage` in
`core/.../navigation/AppPage.kt` is the only parser, so the browser, Android, and iOS open the same screen for the
same link. The web app reads addresses through it, and on Android and iOS `appLinkRoute` in `shared` maps its result
to a route (`toRoute` in `RoutePages.kt`):

| Path | Screen |
| --- | --- |
| `/`, `/discover`, `/releases`, `/news`, `/library` | A tab, at its root |
| `/games/{id}` (also the earlier `/game/{id}`), `/giveaway/{id}`, `/events/{id}` | Game, giveaway, or event details |
| `/popular`, `/anticipated`, `/giveaways`, `/all-time`, `/events` | The full list behind a See all on Home or Discover |
| `/profile`, `/settings`, `/settings/{part}` | Settings, or one part of it (`profile`, `security`, `appearance`) |
| `/u/{handle}` | Someone's public profile, with its parts `/games`, `/wishlist`, and `/lists`, and one of their lists at `/lists/{id}`, where `{id}` is the whole ID or its first 8 characters |

About (`/about`), Changelog (`/changelog`, `/changelog/{version}`), Roadmap (`/roadmap`), and Links (`/links`) are drawn
only by the Web app. Android and iOS open them in an in-app browser (`rememberInAppBrowser` in `shared`: Custom Tabs on Android,
`SFSafariViewController` on iOS), so `toRoute` gives null for them and the app links claim none of them.

`/profile` is the address of the page Settings replaced, and it opens Settings. So does `/account`, at Sign-in and
security. The Android and iOS apps show Settings as a list with Public profile and Sign-in and security as screens of
their own (`ProfileRoute`, `SettingsProfileRoute`, and `AccountRoute`, whose class names are the earlier pages' so that
a saved back stack opens the right screen). Appearance is in the list, so `/settings/appearance` opens the list. The
Android manifest claims `/settings` as a path and `/settings/` as a prefix, which `RouteSourcesTest` checks against this
table. The Web app rewrites `/profile` and `/account` to their new addresses in place of the history entry, and a
connect that started before the change still returns to `/account`, where its marker is read once.

The library's other addresses (`/library/playing` and the rest of its parts, and `/lists/{id}`) are Web only. The Web
app opens a list's page from `/lists/{id}`. The Android manifest claims only `/library` of them, so Android sends a
link to a list to the browser. iOS claims no addresses yet: it has no associated-domains entitlement (`applinks:`) and
the site serves no apple-app-site-association file. `appLinkRoute` would still map `/lists/{id}` if a link reached the
app. Claiming list addresses is a later decision that needs a manifest prefix, a row in this table, and a sample ID per
prefix in `RouteSourcesTest`.

A public profile is at `/u/{handle}` with `/games`, `/wishlist`, and `/lists` after it, and one of its lists at
`/lists/{id}`. The handle matches in any letter case, and `webPathToPage` accepts only a handle the backend does (3 to
30 of `A-Z`, `a-z`, `0-9`, and `_`), so `/u`, `/u/`, and anything longer or odder is no page. The Android manifest
claims `/u/` as a prefix (`RouteSourcesTest` checks it against the table), so a profile link opens the app. iOS claims
nothing, as for every address. The signed-in row of the account menu and Settings' account card open `/u/{your handle}`,
and Settings' Public profile until you have chosen one (`OwnProfileViewModel`). The row's name is the public profile's
display name, else its username, else the account's first address, else "Signed in". It is never the name from sign-up
(`display_name` in `GET /v1/me`), which no screen shows. A save of the profile form tells `AuthRepository.profileSaved`
the new names, so the menu follows without reading the account again. The web menu's row also shows the account's first
address, which `ProfileAccountViewModel` takes from the last full account read of the same user and leaves out when it
is the shown name. It is never stored.

A public list's address ends in the whole list ID or its first 8 characters (`LibraryRules.isPublicListAddress`). Only
that address takes 8 characters: a player's own `/lists/{id}` and every API route of their own lists stay whole
(`LibraryRules.isListId`). The pattern is one with an optional tail, not a choice between two, because Kotlin/JS's
`matches` can stop at the first choice that matches. The API opens 8 characters only while exactly one public list of
the player starts with them, and a short address is the same not-found page as an unknown one otherwise. The page reads
the API with the address as it was opened and keeps that address in the browser. Its later pages ask with the whole ID
that the first page named, so a cursor never meets another list. Share builds the short address only when it knows it
will open that list. The owner's Share uses `LibrarySummary.linkId`, which gives 8 characters unless any other list of
the player, public or private, starts with them, and the whole ID without an overview. A visitor's Share uses the
`short_id` of the list's first page when it is the start of its ID, and the whole ID otherwise, and gives no link
before that page has answered. The API's `short_id` is left out while another public list starts with the same 8
characters. The app's own links to a list still use its whole ID. Analytics counts the address as
`/u/:handle/lists/:id` and no part of an ID leaves. An Android app older than the release that adds this cannot open a
short link, because its route table reads only whole IDs. The backend must be 0.27.0 or newer
(`x-min-backend-version`), because 0.26.0 answers a short address with 404.

A link opens its screen on top of the current tab, and a tab's link switches to that tab, so Back returns to where
the user was; at launch, the screen opens on top of Home. Mobile apps accept only `https` links to that exact host
(`appLinkRoute` in `AppLinks.kt`) and only turn them into routes; an unknown or invalid path opens nothing new.
Without the app, or before the platform has verified the domain, links open in the browser.

- **Android App Links:** the intent filter in `androidApp/src/main/AndroidManifest.xml` lists the paths above; keep
  it in step with the parser. Android verifies the domain against
  `webApp/src/jsMain/resources/.well-known/assetlinks.json`, which names each package and the SHA-256 fingerprint
  of its signing certificate (`apksigner verify --print-certs <apk>`). The staging web app names the staging build;
  production names the store build and its release certificate (`defaultReleaseCertificate` in
  `webApp/build.gradle.kts`). Each file grants both permissions: opening links (`handle_all_urls`) and signing in with
  passkeys (`get_login_creds`, which Android reads from the passkey domain).
  `validate-clients.yml` checks the production file with `jq`. If Play App Signing ever uses a different key, add that
  certificate too. Debug builds are not verified: test them with
  `adb shell am start -a android.intent.action.VIEW -d "https://app-stage.braindancegg.com/games/1942"
  dev.vladleesi.braindanceapp`.
- **iOS Universal Links:** `ContentView.swift` forwards links to the shared code, but iOS hands them to the app only
  once a paid Apple Developer team signs it with the Associated Domains entitlement
  (`applinks:braindancegg.com`, set through `CODE_SIGN_ENTITLEMENTS`). The Web app must then also serve
  `.well-known/apple-app-site-association` with the team's app ID and `Content-Type: application/json`, through a
  `_headers` rule.

### Sharing

Content is shared as a short message with its link on the Web app. `ShareTarget` in
`shared/.../navigation/ShareTarget.kt` names what can be shared (a game, a giveaway, an event, or a Home section's
full list) and builds each link from the paths above. It shares only a link that opens the same screen again, so an ID no
screen accepts gets no share button. A giveaway links to its Braindance page, which shows its details and the claim
link, not to GamerPower or the store.

Use `ShareButton` (`ui/components/Share.kt`) in the top bar of a full list, giveaway, event, or game. It opens the
system share sheet through ShareKit:
Android's chooser or iOS's activity sheet. Where there is no sheet,
or it cannot open, the button copies the message and shows a check mark for two seconds; cancelling the sheet is not
an error. UI tests provide their own `ShareSheet` through `LocalShareSheet`, because the real sheet needs a running
app. The web app's `ShareButton.tsx` shares the same link, which Kotlin builds (`shareUrl` in `core`), and opens the
system share sheet through ShareKit too (`ShareLinks.openSheet` in the web facade). It calls it from the click itself,
since browsers open the sheet only during that gesture. Where the browser has no sheet, phones copy the link and a toast
confirms it, and larger screens open a menu with Copy link and the places `ShareLinks.targets` gives. A cancelled share
says nothing.

A public profile or one of its public lists shares its own address (`AppPage.User`). The web app's Share and the apps'
share the profile page they are on, and the Share on one of the player's own public lists gives the list's public
address when their profile is on (`LibraryListState.publicHandle`) and the private one, which only the owner opens,
otherwise. On someone else's profile, More has Report: an email to support with the profile's link in its body, and no
block, since a report goes to a person who can hide the profile.

### Search and link previews

The web app renders its pages in the browser, so link previews and search engines that do not run scripts read only
each page's HTML head. Every address therefore gets its own title, description, canonical link, and preview image:

| Pages | Served by | Indexed |
| --- | --- | --- |
| `/`, `/popular`, `/anticipated`, `/giveaways`, `/all-time`, `/events` | Files written by the build (`popular.html` is served at `/popular`) | Yes, and listed in `sitemap.xml` |
| `/discover`, `/releases`, `/news`, `/settings`, `/settings/profile`, `/settings/security`, `/settings/appearance`, `/profile`, `/account` | Files written by the build (the last two are the earlier addresses, which the app rewrites to the new ones) | No: placeholders or personal pages |
| `/about`, `/changelog`, `/roadmap`, `/links` | Files written by the build | Yes, and listed in `sitemap.xml` |
| `/changelog/{version}` | Files written by the build, one for each dated release in `CHANGELOG.md` (`changelog/0.39.0.html` is served at `/changelog/0.39.0`) | No: the changelog stands for them in search results |
| `/library`, `/library/playing`, `/library/completed`, `/library/backlog`, `/library/paused`, `/library/dropped`, `/library/wishlist`, `/library/lists` | Files written by the build, in `library/` (`library/playing.html` is served at `/library/playing`) | No: personal pages |
| `/games/{id}`, `/game/{id}`, `/giveaway/{id}`, `/events/{id}` | `_worker.js`, a Cloudflare Pages Function, from the API | No: previews for shared links |
| `/lists/{id}` | `_worker.js`, with a generic preview and no API request | No: a private page |
| `/u/{handle}` and its parts (`/games`, `/wishlist`, `/lists`, `/lists/{id}`) | `_worker.js`, with a generic preview, no API request, and no canonical address | No: a profile's address is never in a tag or the sitemap |
| `/privacy/` and `/terms/` | Static files in `src/jsMain/resources` (`privacy/index.html` is served at `/privacy/`, and `/privacy` redirects to it with 308) | Yes, with a canonical link on `https://braindancegg.com` in every build. Listed in `sitemap.xml` only when the site is served at `https://braindancegg.com` |
| `/privacy/services/` | A static file in the same folder | No: `noindex`, no canonical link, and never in `sitemap.xml` or `robots.txt` |
| Any other address, or an unknown game or giveaway ID | `404.html` or `_worker.js`, with status 404 | No |

- **Fixed pages:** `webPages` in `webApp/build.gradle.kts` holds their titles and descriptions, and the module of the
  page code each opens (`pageModule`). The build copies the final `index.html` for each, replacing the tags between its
  `page-meta` markers, and writes `sitemap.xml`. `WEB_PUBLIC_URL` (default `https://braindancegg.com`) sets the
  canonical and image addresses.
- **Page code:** each fixed page also names its own code. `webDistribution` reads Vite's manifest, which it does not
  deploy, and writes `<link rel="modulepreload">` links between `page-code` markers right before the end of the head:
  the page's lazy chunk first, then every chunk it imports statically that the entry does not already load. The browser
  fetches them with the entry instead of after it starts, and Vite's loader finds them already there. No other kind of
  hint, CSS, or other page's code goes in a block, and sign-in and account code appears only on those two pages.
  `webBudget` checks that each page's block starts with its own page's chunk and holds no other page's code, and
  `webE2e` checks the pages as served. Home's page file also carries its banner (`webApp/home-frame.html`) between
  `home-frame` markers in `#root`, so the headline shows before the code arrives. The first draw replaces it, and
  `main.tsx` waits for Home's code before that draw. The banner's styles are in the first style sheet for the same
  reason. Game, giveaway, and event pages open other code, so the worker empties both blocks of the copy it serves,
  and Pages' `Link` header made from it. The degraded paths serve Home's page as it is, with Home's code and banner:
  the worker's own failure and `_redirects` when the Function does not run. Those visitors download one small file
  more and see Home's headline until their page draws. Nothing breaks, so it is accepted. A visit to
  `/settings/security` without a session moves on to Settings, which a guest sees with only Appearance. Sign-in and
  security is its own chunk, loaded when that part first opens, so no page file names its code.
- **Theme script:** the one inline script every app page carries applies the stored theme before the first paint,
  without a request of its own. It also marks the return of an unfinished sign-in, which comes back to Home's address,
  so Home's banner stays hidden until Sign in draws. The page's policy allows it by the hash of its text, which the build computes from
  `index.html` (`webContentSecurityPolicy`). Edit it only in `index.html`, keep it ASCII, restart `webDev` to pick up
  the new hash, and note that `webDistribution` fails unless every page carries exactly that script.
- **Legal pages and the email logo:** the privacy policy, the services list, and the terms are static files that load
  nothing from the app. Each carries a policy of its own (`default-src 'none'; img-src 'self'; style-src 'self'`, with
  no script and no inline style) and one stylesheet, `legal.css`, as `404.html` does.
  `email/braindance-wordmark.png` is the logo that every account email loads, kept byte for byte. `webBudget` holds
  these pages to a stricter rule than the app's pages (no script and no preload, modulepreload, prefetch, or preconnect
  link), `validate-clients.yml` and `publish-web-app.yml` require the files, and `verify_web_deploy.py` checks their
  titles and the logo's bytes on the served site (`legal`).
- **Missing pages:** The standalone `404.html` links to Home and Discover and loads no app bundle. Pages serves it
  for unmatched addresses. The worker serves it with a specific heading for a confirmed missing game or giveaway.
- **Game, giveaway, and event pages:** `_routes.json` runs `_worker.js` only on their paths; every other request stays a free
  static file. It serves the same app page with the item's title, description, and image, read from
  the API through its edge cache and kept per data center for a day (games) or an hour (events, giveaways, and unknown IDs).
  Events outside the current feed keep a generic preview so older links can still open their games.
  `/events` itself matches `/events/*`, so the worker hands it to the static file instead of answering 404.
  An edition's or update's page keeps its own preview but names its game's address as canonical, since the app shows
  it as a version of that game, selected among the game's versions. It never caches the page itself, which names the current deployment's
  bundle. When the API fails, the page keeps a
  generic preview. If the Function does not run, for example after the free daily allowance (100,000 requests) is
  used up, `_redirects` still serves the app on those paths.
- **Tab titles while browsing:** the HTML title covers the address the page was opened at. As the app moves between
  pages, each page names itself with `usePageTitle(name)` (`webApp/src/app/router/title.ts`) once its name is known,
  such as "Discover | Braindance" or a game's name once it has loaded, so the tab and its history entries say where
  they lead. A page that has not named itself shows "Braindance". Home keeps the title it is served with.
- **Abuse:** the zone's per-IP rate limit covers game and giveaway preview paths with the API's per-game routes and search. Event previews use the shared events feed.
- **Checks:** `node --test webApp/src/edgeTest/*.test.mjs` tests the worker. To try the whole site locally, serve
  the production distribution with `npx wrangler@4.177.0 pages dev webApp/build/dist/web`; the app's own API requests
  then fail CORS, but the HTML, statuses, and previews are the same as on Cloudflare.

- **Library addresses:** one page module, `LibraryPage.tsx`, draws every library address and a list. The library is
  personal, so none of these pages is indexed. `/lists/{id}` is a list's page, where the ID is one the app made when the
  list was created. The worker serves the app's page with the generic preview and its own address as canonical, never
  asks the API, and answers 404 for an ID that is not a lowercase UUID, for the nil UUID, and for `/lists` and
  `/lists/`. The route table accepts the same IDs (`LibraryRules.isListId`). Mobile apps claim none of these addresses
  (see [Links](#links)).

- **Profile addresses:** `UserPage.tsx` draws `/u/{handle}` and its parts, in its own chunk. The worker serves the app's
  page for them with the generic preview and `noindex`, and puts no handle in a tag, a cache key, or a request: it never
  asks the API, so a profile cannot be found through it and the preview of a private profile is the same as a missing
  one. It answers 404 for a handle that is not 3 to 30 of `A-Z`, `a-z`, `0-9`, and `_` (`ProfileRules.cleanHandle`), for
  a list that is neither a lowercase UUID nor its first 8 characters, and for `/u` and `/u/`. The page itself reads the
  API in the browser with no token and no credentials (`ApiConfig.ProfileEndpoints`), and draws every name and bio as
  text.

A new fixed path needs an entry in `webPages`; a new ID path needs the worker's routes, `_routes.json`, and
`_redirects`. Otherwise the address answers 404.

## Videos and the media viewer on Android and iOS

Videos play only in the game gallery's preview (`MediaGallery`); the full-screen viewer (`MediaViewer`) shows
screenshots only and shares its `MediaGalleryState`. It is drawn above the app through `FullWindowOverlay`, not as a
route, and it handles Android's Back key itself, because Compose would spend the key on clearing focus.

- YouTube's privacy-enhanced player loads only after the user presses play: the player page from `YouTubeEmbed.kt` in
  a WebView or WKWebView (`YouTubePlayer.*.kt`). The page reports a failure by navigating to `PLAYER_ERROR_URL`, which
  the web view intercepts.
- The preview keeps one web view from the first play until it leaves: another video loads into it, and stopping
  unloads, hides, and shrinks it. Never remove a platform view on its own while its parent layout stays; Compose on
  Android can then crash with "LayoutNode should be attached to an owner". A WebView in Compose needs `MATCH_PARENT`
  layout parameters and is destroyed only after Compose has detached it.
- `MainActivity` handles rotation and resizing itself (`configChanges`), so a playing video survives them. Read the
  window size through `windowSize()` (`system/WindowSize.kt`): on Android, `LocalWindowInfo.containerSize` trails one
  rotation behind.

## Mobile library

The Android and iOS apps keep the player's library on the device so it opens and changes offline. It lives in
`persistence` (`dev.vladleesi.braindanceapp.persistence`), and the web app, which holds the library in memory only
(see the Library item of the [web app runtime](#web-app-runtime)), never uses it.

- **Storage:** one Room database (`BraindanceDatabase`, with the bundled SQLite) holds one account's library, its
  lists, the changes not yet sent, and the sync's own state, with the owner's user ID. A different account never reads
  it: signing in as another account first wipes the database. The Android file is `databases/braindance.db`, the iOS
  files are under `Application Support/persistence/`.
- **Wipe:** the database and its `-wal`, `-shm`, and `-journal` files are deleted when the player signs out and when the
  session ends for another reason, such as a revoked one. Sign-out first saves what is waiting and asks when it cannot
  (`SignOutDialogs.kt`). The memory the screens read is emptied in the same moment.
- **Lists' visibility:** a list's `is_public` is stored with the list (`lists.is_public` and `lists.server_is_public`,
  Room schema 2, an automatic migration of version 1 that adds the two columns at false), queued as its own field of the
  list's change, and merged with a rename. A change that sets what the server already has is dropped, and the feed's
  value shows unless a choice of this device is waiting.
- **Game log:** an entry's optional fields are one JSON column, so the log's copy, edition, and achievements need no
  new column. Room schema 3, an automatic migration of version 2, makes the next run read the whole library again
  (`ResyncForLogFields`): an older app dropped those three from every answer, and the feed sends an entry again only
  when it changes. A change to one of them that a server older than backend 0.28.0 refuses with `unknown_field` waits
  and is sent again.
- **A time for each field:** the server keeps a time for each field of an entry, and the later one wins. A waiting
  change keeps those times too (`pending_changes.field_times`, also schema 3) and is sent as one change for each time,
  in one request (`PendingParts.kt`). The part with the status goes first, and the start and finish dates go together
  at the newer time. Lists keep one time for a waiting change.
- **Undo of a removal:** while the server has not heard of the removal, the entry and its waiting change come back as
  they were, and nothing new is queued. The same change goes back over another device's copy where the server never held
  the game and a pull has since brought that copy. Otherwise the entry's fields are sent again, with the clears that
  were waiting. The HTTP client may still resend the removal after the Undo. Where that lands after a newer status from
  another device, the server refuses the restored log with `status_required`, and it goes out once more, dated now.
- **Said when not saved:** the server ignores what is older than a removal and says nothing more. The phone tells the
  player when fields it wrote are ignored and the server holds nothing for them in an entry that was removed, whether or
  not a newer part of the same change brought the game back. A field that lost to a newer value is not told about.
- **Sync:** changes are sent two seconds after the last edit, and the library is read again when the app comes to the
  foreground, at most once a minute, and on pull to refresh. Runs keep six seconds apart. A failed run waits 5 s, 15 s,
  1 min, 5 min, and then 15 min, and the wait for a failure that did not reach the server is cut to one to three seconds
  when the network returns (`SyncController`, `NetworkSignal`). A wait the server asked for is always kept.
- **Backups:** the database is outside both platforms' backups. Android's rules allow only an allowlisted path, which
  the database is not in (`BackupPolicyTest`), and iOS marks the directory `NSURLIsExcludedFromBackupKey`
  (`IosBackupExclusionTest`). See [Android backups](security.md#android-backups) and
  [iOS backups](security.md#ios-backups).
- **Tests:** the sync and the store are tested against recorded answers of the library API (see the validation
  section) and on a device (`persistence:connectedAndroidDeviceTest`, which opens the real database and runs the
  migration from the exported schema).

## Web app runtime

The web app is a React and TypeScript UI (`webApp/src/app`) over a Kotlin/JS facade
(`webApp/src/jsMain/kotlin/dev/vladleesi/braindanceapp/web`), which exports `core`'s logic with generated typings
(`webApp/build/dist/js/productionLibrary/braindance.d.mts`, the authoritative API). Vite bundles both. Gradle runs every
web command with the Node.js the Kotlin plugin downloads (`webApp/build.gradle.kts`): `npmCi`, `webTypecheck`,
`webLint` (Biome), `webTest` (Vitest), `webBudget`, `webTypecheckStorybook`, `checkWebStrings`, `webCheck` (those six),
`webDistribution`, `webDev`, `webStorybook`, `webStorybookBuild`, and `webStorybookCheck`.

- **Boundary:** Kotlin, in `core` and `shared`, holds the logic more than one platform runs: every request, sign-in and
  the session's storage, validation, the rules for when an action is available, everything computed from API data, the
  route table, and the library's sync. The facade (`webApp/src/jsMain`) only exports it, and holds no logic of its own.
  TypeScript lays out, styles, and animates, handles focus, scrolling, the keyboard, history, the clipboard, and the tab
  title, and holds what only the web needs: the back and forward cache guard (`bridge/pageCacheGuard.ts`), the look
  preferences (`bridge/preferences.ts`), sharing (`components/browse/share.ts`), the release week, the avatar's
  initial, and the hero's covers. TypeScript never makes a request, reads or writes sign-in or session storage, or
  builds an API address. Biome and the source scan test (`src/app/test/sources.test.ts`) reject network calls, session
  storage, cookies, HTML injection, and `eval` in `src/app`, and allow `localStorage` in `bridge/preferences.ts` alone,
  which saves `braindance.theme`, `braindance.libraryView`, `braindance.changelogSeen`,
  `braindance.developmentNoteHidden`, and `braindance.analyticsChoice` (it also reads `braindance.lightTheme` and
  removes `braindance.sidebarCollapsed`, which earlier versions wrote) and a test proves it never names a sign-in key.
  The one cookie exception is `analytics/googleCookies.ts`, which deletes Google Analytics' two cookies and nothing
  else: `sources.test.ts` compares its code with the function it must be, so any other name, value or read fails.
- **Words:** the words the web app shares with Android and iOS come from `shared/.../values/strings.xml`.
  `.github/scripts/generate-web-strings.py` writes them into `src/app/generated`, checked in, from the keys of
  `webApp/web-strings.json`, one module for the first download and one each for the detail, sign-in, library and
  settings pages and Home's Releasing this week, so those words load with their pages. Never edit a generated file. A
  web-only word stays in `strings.ts` or beside its pages: `components/detail/detailStrings.ts`,
  `components/auth/authStrings.ts`, `components/library/libraryStrings.ts`, `components/settings/settingsStrings.ts`,
  `components/browse/releasingThisWeekStrings.ts`, or the module that uses it, as the cards' words in
  `components/browse/formatting.ts`. Only words the shell shows belong in `strings.ts`, since every visit loads it. Take
  a key from the surface the web shows it on, not by its words: a key whose words another string also has needs a `note`
  in the manifest saying which surface it is for, and a generic word with no key of its own, such as Close or Loading,
  is recorded under `webOnly` with the reason.
- **Startup:** `startBraindance` runs once per page (`bridge/start.ts`). It checks the build's settings, starts the
  Kotlin graph, and takes a sign-in return marker from the address before the router reads it. A second start would
  share the first one's HTTP client, so hot reload keeps the started app on the page.
- **State:** each page gets a screen holder from Kotlin and reads it with `useObservable(holder.state)`. A view changes
  only through `subscribe`, which can run after the command that caused it has returned. The router keeps the holders
  of the last 10 history entries, so Back shows a loaded page at its scroll position without new requests, and
  disposes the others. Never dispose a holder in an effect.
- **Links and history:** every link is a real `<a href>` built from a Kotlin path (`router/Link.tsx`). A plain click
  opens the page in place, and modified or middle clicks stay with the browser. The router (`router/router.ts`) reads
  addresses only through Kotlin's route table, never pushes an entry while it handles Back or Forward, and moves focus
  to the page's heading. The media viewer has its own history entry, so Back closes it.
- **Zoom in the media viewer:** a screenshot zooms with two fingers, a double tap or double click, the Zoom button, +
  and − (0 shows all of it), and the wheel with Ctrl. One finger, the mouse or the arrow keys then move it. The limits
  are the apps' (`components/media/zoom.ts` and `ZoomMath` in `shared`), and `useZoom.ts` holds the gestures.
- **Public profiles:** `ProfileRepository` (`core/.../data/profile`) reads anyone's public profile and the player's own
  settings. Nothing of another person's profile is kept: a page reads again whenever it opens, so a switch turned off
  shows on the next read, and no profile data reaches storage on any platform (`PublicProfileViewModel`). The public
  routes carry no token and no credentials, so an answer is the same whoever asks (`ProfileEndpoints`, with a test that
  watches every request). Settings' Public profile (`ProfileSettingsViewModel`) saves its three switches at once, one
  field each with the last choice winning, and the text form on Save changes with only the fields that changed. A switch
  that fails goes back and says why, and a failure that leaves the truth open (offline, a server error) reads the
  settings again. An answer after another account signed in changes nothing. A list's visibility
  (`OfflineLibrary.setListPublic`) is saved like its name on the phones. The web saves a list's form differently (see
  the Library item).
- **Library:** `RemoteLibraryRepository` (`core/.../data/library`) keeps the player's library in the open page's
  memory only, never in browser storage, and has no storage dependency. The one thing the web app remembers about it is
  whether pages show a grid or a list (`braindance.libraryView` in `localStorage`, one of two words, read defensively,
  in `bridge/preferences.ts`). Whatever ends a session empties the repository, through `SessionEndListener`, which the
  session manager calls before it publishes the new state, also for a sign-in by cookie (a return from a provider) and
  for a refresh the cookie answers for another account. A change shows at once, saves in the background with the newest
  intent per item winning, and is taken back with a notice when the server refuses it. A notice's Undo works only for
  the latest notice. The picker's status radios are native, so the arrow keys check each radio as they pass and the
  choice is saved once the keys rest for 600 ms, at once for a click, Space, or Enter, and always when the picker closes
  or the page is hidden (`useStatusCommit`). The desktop popover sits under its button and keeps its heading, statuses,
  and footer in view, so only the lists scroll inside it. It flips above the button when that side holds more, and keeps
  clear of the toast only while one shows, placing itself again when a toast comes or goes (`usePopoverPlacement`, with
  the decision in `popoverPlacement.ts`, which reads the popover's own width because 20rem is wider than 320 px when the
  root font size is larger). In a window too short for the pinned part and a little of the lists, its rows tighten to 44
  px apart, and then the whole popover scrolls. Where the pinned part and 96 px of the lists fit neither above nor below
  the button, the picker opens as a centred dialog instead (`Modal`, with the page inert and toasts waiting). That is
  decided once, as it opens, from the five statuses it shows disabled while the choices load, and never changes while it
  is open. The popover follows its button as the page scrolls by keeping its density and only moving and capping again
  (`keepPlacement`), and measures every tier again only on a resize, a size change, or a toast. A press on the toast,
  such as Undo, does not close it. Deleting a list is permanent: the apps ask first, and there is no restore. The
  library's words are in `components/library/libraryStrings.ts` and, for notices, in `strings.ts`. A save names what the
  tab knew of the game, so a change another device made since stays, and neither a save nor an Undo overwrites or
  deletes it.

  An open Library or list page asks what changed when the player comes back to its tab or window, with the same
  conditional read of the overview as opening it, at most once in 15 seconds and never while hidden (`useShown` in
  `pages/LibraryPage.tsx`). The overview's validator alone says that something changed, whoever changed it: a different
  one, or none at all, makes the loaded games stale, and a page reads its games once, when it shows. Games read again
  behind the shown ones are asked for as many as show, up to the server's 100, so the place in a long shelf or list
  stays. An overview read while a change of the account was on its way may or may not count it, so no sum moves those
  counts and the overview is read once more when the last such change ended. The same holds after a write that was
  refused or whose answer was lost, and after a removal that found its game gone: what the server says then may be
  another device's change.

  The web's Edit list form stays open until the server answers, and what was typed is never lost. The form keeps the
  list as it opened on it and the fields the player touched, and `RemoteLibraryRepository.saveList` does the rest,
  one save of a list at a time. A switch moved to private goes first, alone and without a version. Then it reads the
  list (`GET /v1/me/lists/{id}/games?limit=1`) and compares it with what the form showed: a list that differs in any
  field is reported as changed and nothing more is sent. Otherwise only the touched fields that differ go, with the
  version just read in `If-Match`. A refused version (412) is read once and ends the save, saved when the list holds
  what was typed and changed otherwise, so there is no loop. The page changes only when the server answers, except
  that a list whose publish was sent shows as public. While that request is on its way nothing but its answer settles
  the page. When it ends without an answer, the overview and list reads that started before are dropped, unless the
  session ended. A new overview read is made, unless the list was deleted or gone or the session ended, and only a read
  that started after the end settles it. A request the server refused for what it carries settles the page as it was. A
  private answer after a publish without an answer is repeated once after about 5 seconds when its version is not above
  the publish's, whatever was read meanwhile, because the publish may still land. What is owed stays owed until such an
  answer is above the publish's or the repeat goes out, so a second press of private before that gets a repeat of its
  own. The repeat is a save of its own: it waits its turn, it is dropped when the player moved the switch again or its
  session, account or list is gone, and it is never told to a form. If it fails, the page shows public until a new read
  settles it. That gap closes only with a backend change. A save sends nothing once its session, account or list is not
  the one it was made for, also when the same account signs in again, and a list that turns out gone ends it as gone. A
  save goes on after its form is closed and tells a toast how it ended. Kotlin decides how a save ended (`ListSave`,
  shown to the page as `ListSaveView`), and the form shows it. The phones' requests are unchanged. `LibraryRepository`
  has only what the web and the apps both do, so editing a list is not in it. The apps keep the library on the device
  and save an edit there at once, also without a connection. `OfflineLibrary` adds that to the shared interface for
  them, and their form uses it through `OfflineListForm`. The web keeps nothing on the device, so an edit exists only
  once the server answered (`saveList`). Calling the wrong one does not compile. A list made public from the start
  carries the choice in `createList` on both.
- **Back and forward cache:** a browser can restore a page exactly as it was left, with the previous account's library
  and details still in memory, after the session ended on another page. Chrome paints that page before any of its code
  runs, so `PageCacheGuard` (`bridge/pageCacheGuard.ts`, TypeScript) hides a signed-in page as it goes into the cache
  (`pagehide` with `persisted`, through `document.documentElement.style.visibility`, which the content security policy
  allows, unlike a `style` attribute, in `bridge/browserPageCache.ts`). Kotlin answers three questions for it
  (`PageCacheAccess`): who is signed in, what the browser's signed-in flag (`braindance.signedIn`) says, and, when told,
  to forget the session in memory (`SessionManager.dropFromMemory`, which touches neither storage nor the backend). On
  the `pageshow` that restores the page, it is shown again when the flag still names its account. When the flag is gone
  or names another account, the page stays hidden while the session is dropped and the page is reloaded, which leaves
  nothing of the old account behind. That path fails closed: the page stays hidden and the reload is tried even when
  dropping the session throws, and so does an error while reading the session or the flag of a page the guard hid, which
  cannot be told from a gone account. Nothing that began before the drop, such as a refresh, a sign-in, a read of the
  stored session, or a write of the label or the passkey IDs, stores or publishes afterwards (`SessionManager` counts
  drops). Guest pages, pages whose session is not known yet, and browsers with blocked storage are never hidden, so Back
  stays instant. A page is never left hidden for good: any other `pageshow` and a reload that has not replaced the page
  after ten seconds show it. A browser that keeps the page but sends no `pageshow` afterwards, as WebKit may on a tab or
  app switch, is covered by running the same check when the page becomes visible or takes focus while it is hidden. The
  guard starts with the app, in `bridge/start.ts`. Vitest covers each case with a fake cache, and `startGuard.test.ts`
  covers the wiring of Kotlin's answers into the guard.

  Hiding is not what keeps the old account off the screen. Chrome shows a restored page's last frame, and a style
  change made in `pagehide` only reaches it if a frame is drawn before the page freezes. Probes of Chrome 159 over
  CDP, with screencast frames compared to a screenshot of the library, showed the old library on screen for two to
  three frames (about 40 ms) after Back, in every run, although the page was hidden when read. So the pages of this
  origin tell each other when the account changes (`bridge/accountBroadcast.ts`): after the session is known, any
  change of the signed-in account, to none, to another, or from none, posts a message with no data on a
  `BroadcastChannel`, and every page listens on it. Chrome does not restore a cached page that is sent a message on a
  channel it listens to (the reason it reports is `BroadcastChannelOnMessage`), so Back loads it again and nothing of
  the old account is painted, while a page whose account did not change stays instant. The guard stays for browsers that
  restore the page anyway.

  Pages that are open follow the account too. The same message reaches them, and a page that shows an account which is
  no longer the signed-in one leaves (`PageCacheGuard.accountChanged`) the way a restored page does: hidden, its session
  dropped from memory, reloaded, and shown again after ten seconds only if the reload never came. It loads again as a
  guest or as the new account. Three signals tell a page to look, because none is enough alone. The message comes first
  and is the only signal where the browser's storage is blocked. In a probe of Chrome 159 with two tabs in separate
  processes it reached the page before the flag it announces in about 1 of 40 deliveries, so the page also looks when
  the browser reports that another page changed its storage, which it does only once the change can be read. The
  listener reads nothing from that event, and Kotlin reads the flag again. A tab the browser froze while the change
  happened hears neither, so the page looks again when it becomes visible or takes focus. A page compares the account it
  shows (`signedInUserId`) with the flag. It leaves when the flag is gone or names another account, and when either read
  throws. A flag that cannot be read counts as a change after a message, which says that an account changed and not
  whose, and does not after the other two signals, so a page in a browser with blocked storage is not reloaded each time
  it takes focus. Pages whose session is not known yet never react (`PageCacheAccess.sessionKnown`, since Kotlin's
  `signedInUserId` is null for them and for a guest). A guest page whose session is known follows a sign-in made in
  another tab: when the flag names an account, it reloads and shows it (one account per browser). A guest whose flag is
  gone, or cannot be read, stays. The page that made the change does not react to it: a channel does not hear its own
  post, and the browser sends no storage event to the page that wrote. A page that is already leaving ignores every
  further signal, so one change is one reload per page. With several tabs signed in as the old account, a change makes
  one reload in each, and when another account signs in their refreshes take turns through the `braindance-refresh` Web
  Lock. Chrome cancels a reload under way when the page moves through its history (a probe that went Back 2 to 50 ms
  after the reload cancelled it in 9 of 9 runs, while `pushState` and `replaceState` did not), and Sign-in and security
  leaves by going back when its session ends, so a page that is leaving loads again on `popstate`, and only then. Text
  typed on a page that leaves is not kept. It belongs to the account that ended, and none of it may be stored or reach
  the next account. Firefox refuses to build a channel when cookies are blocked, so `browserAccountChannel` returns null
  there and the page starts without one. The tests are `pageCacheGuard.test.ts` for every case with a fake cache,
  `startAccountBroadcast.test.ts` for the wiring, and journey 5 of the offline browser test for two tabs of one browser.

  A fourth signal comes from Kotlin and not from the browser. The session manager tells the page, synchronously and
  before it publishes anything, that its account was replaced (`SessionReplacedListener`, relayed to
  `PageCacheAccess.onAccountReplaced` and `PageCacheGuard.accountReplaced`). That happens when a refresh was answered
  for another account, when the flag named another account as the page was about to refresh, sign in or sign out, and
  when a command was refused for that reason. The page leaves at once, unless the flag, read back, still names the
  replaced account: a page whose storage cannot be written stays signed out and is not reloaded in a loop.

- **One account per browser, and no token handover:** the browser holds one account, and a request never carries the
  token of an account other than the one it began under. `SessionManager` keeps a generation (`SessionKey`) that
  changes on every sign-in, sign-out, refusal, drop and replacement. The auth plugin reads it first, before any
  waiting, and a token is handed only to a caller whose key is still current. A refresh whose answer names another
  account hands its token to nobody and ends the page's session. Every request that sets or clears the refresh cookie
  runs under the session mutex and the cross-tab lock and first checks, inside them, what the signed-in flag names
  (`TokenStore.sharedAccount`): a sign-in completion is sent only while the flag names nobody, and a refresh, a
  sign-out and an ending only while it names this page's account. A Google or passkey sign-in checks before it starts.
  Nothing inside the lock needs an access token, because Web Locks are not reentrant. The sign-in screen waits for the
  session, offers nothing while an account is signed in, and leaves in place of itself (`SignInViewModel`). A provider
  that finishes in another window after this page checked can still switch the cookie before the page can step in:
  the newer sign-in wins, and the pages follow it (documented in `docs/security.md`). The cases are in
  `SessionGuardTest` and `TwoPagesTest`, with two tabs standing for two `SessionManager`s over one flag, one cookie and
  one lock, the latter over the real `localStorage` and Web Locks.
- **Sign-in fields:** password, code, and recovery-code fields are uncontrolled inputs, read once on submit and then
  cleared, because React copies a controlled value into the `value` attribute. Every field takes its length limit
  from Kotlin (`AuthRules`). The sign-in and account wording is in `components/auth/authStrings.ts`, outside the
  initial load. The sign-up form's username is public, so unlike a password it is an ordinary input that Kotlin keeps
  between the form and the code step. Kotlin checks it with `ProfileRules`, sends nothing about it with the start of the
  sign-up, and claims it with `PATCH /v1/me/profile` once the code is accepted for a new account
  (`SignInViewModel`). A claim that fails leaves the account signed in on a step that asks again.
- **Media:** a video is a still with a play button until the user presses it. Only then does the privacy-enhanced
  YouTube player load, from the address Kotlin built (`components/media/MediaViewer.tsx`).
- **Cover sizes:** Kotlin checks an image address and derives its sizes, and gives an IGDB cover as `ImageSources`
  with its address and a list of `ImageVariant`s, one per IGDB size. TypeScript only formats them
  (`components/ui/images.ts`): the widths (180, 264, and 540 px for a cover) and the `srcset` lists, with a compact
  list of the 180 and 264 px sizes. It never builds or changes an address. `CoverPicture`
  (`components/ui/CoverCard.tsx`) draws a `<picture>` whose source takes the compact list below 37.5em, so a phone
  downloads the 264 px cover where its density would ask for the 540 px one, which looks slightly softer on the
  sharpest screens. Only covers carry the compact list. A cover drawn large on phones, such as the event page's games,
  opts out with `fullSizeOnPhones`. The `bd-picture` element adds no box.
- **Fixture images:** a fixtures build draws each sample image as a solid colour in a `data:` URL, since the fixtures'
  addresses never resolve (`fixtures/fixtureImages.ts`, used by `images.ts`). A build without fixtures bundles
  `fixtures/noFixtureImages.ts` in its place (`vite.config.ts`), and `webDistribution` fails if the output names the
  fixtures' address, source maps included.
- **Failures:** each page's code, and the media viewer's, loads when it first opens (`router/retryableLazy.ts`). When
  it cannot load, because the connection dropped or a new deployment replaced the file, the header and navigation stay
  and the page's place offers Try again and Reload page. The viewer closes through history and says so instead.
  Anything else that fails to draw shows a message with Reload page. Nothing reloads on its own.
- **Styles:** the tokens are CSS custom properties in `styles/tokens.css`. Font sizes are in `rem`, every transition
  uses `var(--bd-motion)` so reduced motion can stop it, and windows narrower than 37.5em (600 px at the default text
  size) get the phone layout.
- **Development:** `./gradlew :webApp:webDev` serves the development library on port 8080 and reloads React code as
  you edit it. Restart it after a Kotlin change or an edit of the theme script in `index.html`, whose hash the
  policy carries. Only the development page's policy allows the inline scripts and styles of hot reload and its
  WebSocket. The production build carries the strict policy, and `:webApp:webDistribution` fails unless every page has
  exactly that policy and the one inline script whose hash it names.
- **Design system:** `./gradlew :webApp:webStorybook` serves Storybook on `http://localhost:6006/`. It shows the tokens,
  read from `styles/tokens.css`, the type and the trail, the logo, and the shared components, in either theme from the
  toolbar, with the accessibility panel. Stories sit next to their components (`*.stories.tsx`), and the token pages are
  in `src/app/design`. Storybook has its own configuration in `webApp/.storybook` and never reads `vite.config.ts`, and
  the app imports none of its files, so the web app's build and bundle are the same with or without it. Pages draw their
  controls with the components in `src/app/components/ui`, as the [product design guide](design/README.md#components)
  describes, so the stories show what users see. `:webApp:webStorybookBuild` writes the static Storybook to
  `webApp/build/storybook`. Stories use the app's components and strings, never copies, and a link in a story only logs
  where it would go. The stories have their own type check (`tsconfig.storybook.json`), which skips library declaration
  files because Storybook 11.0.4's do not compile under `exactOptionalPropertyTypes`. Prop tables are off, since they
  need TypeScript's compiler API, which TypeScript 7 does not have. `:webApp:webStorybookCheck` builds Storybook and
  opens every story in headless Chrome (`src/e2eTest/stories.test.mjs`), and fails on any story that shows Storybook's
  error panel or throws after it rendered, so a story that lacks something its component reads from the app is found by
  the build. Each story is watched for a second after Storybook says it has rendered, by four pages at a time. The home
  hero's four stories (desktop, phone, without giveaways, and loading), which predate the check, are named in the test
  as known to fail, and the check fails when one renders so its name comes out. A component reads the app through
  `StoryApp` (`src/app/design/storyApp.tsx`), which gives it the routes, the profile form's rules and the router entry,
  and a page's own stories add what that page reads.

### Coding-agent tools (optional)

[Chrome DevTools MCP](https://github.com/ChromeDevTools/chrome-devtools-mcp) gives a coding agent an isolated Chrome
for console, network, performance, and Lighthouse evidence. No build, test, or CI step needs it. Before installing it,
write the config to `$XDG_CONFIG_HOME/cd4a/config.json` if that variable is set to an absolute path and otherwise to
`~/.config/cd4a/config.json`, because a session that starts without it runs with the defaults. It keeps the browser
headless and private, and unable to run scripts the agent supplies or open `file:` URLs, which is deliberate. Page
scripts still run.

```json
{
  "isolated": true,
  "headless": true,
  "usageStatistics": false,
  "performanceCrux": false,
  "javascriptEvaluation": false,
  "fileNavigations": false
}
```

The server uses the first of `$PLUGIN_DATA/cd4a.config.json` and that file, without merging, so a file in the plugin
data folder replaces these settings. Then install the plugin per user from its own marketplace, and update or remove it
the same way:

```sh
# Install
claude plugin marketplace add ChromeDevTools/chrome-devtools-mcp
claude plugin install chrome-devtools-mcp@chrome-devtools-plugins
codex plugin marketplace add ChromeDevTools/chrome-devtools-mcp
codex plugin add chrome-devtools-mcp@chrome-devtools-plugins
# Update
claude plugin marketplace update && claude plugin update chrome-devtools-mcp@chrome-devtools-plugins
codex plugin marketplace upgrade && codex plugin add chrome-devtools-mcp@chrome-devtools-plugins
# Remove
claude plugin uninstall chrome-devtools-mcp@chrome-devtools-plugins
claude plugin marketplace remove chrome-devtools-plugins
codex plugin remove chrome-devtools-mcp@chrome-devtools-plugins
codex plugin marketplace remove chrome-devtools-plugins
```

Removal leaves the config file and any Claude Code tool approvals you added, which are the
`mcp__plugin_chrome-devtools-mcp_chrome-devtools__*` entries in `permissions.allow` of `~/.claude/settings.json`. Delete
them by hand. `codex plugin remove` deletes the plugin's tool approvals in `~/.codex/config.toml` together with the
plugin.

If an update misbehaves, go back to a release tag such as `chrome-devtools-mcp-v1.16.0`. The installed plugin decides
the server version, so remove both the plugin and its marketplace, add the marketplace pinned, and install again.
Because `codex plugin remove` deletes the Codex tool approvals, copy the plugin's `tools` tables out of
`~/.codex/config.toml` first and restore them after `codex plugin add`. Without them Codex asks before each tool, and
`codex exec` cancels those calls.

```sh
claude plugin uninstall chrome-devtools-mcp@chrome-devtools-plugins
claude plugin marketplace remove chrome-devtools-plugins
claude plugin marketplace add ChromeDevTools/chrome-devtools-mcp#chrome-devtools-mcp-v1.16.0
claude plugin install chrome-devtools-mcp@chrome-devtools-plugins
codex plugin remove chrome-devtools-mcp@chrome-devtools-plugins
codex plugin marketplace remove chrome-devtools-plugins
codex plugin marketplace add ChromeDevTools/chrome-devtools-mcp --ref chrome-devtools-mcp-v1.16.0
codex plugin add chrome-devtools-mcp@chrome-devtools-plugins
```

These steps were exercised only in scratch homes, by adding the pinned marketplaces and, for Codex, removing and adding
the plugin and restoring a copied approval. No real downgrade was run.

## Visit counting and error reports

The web app counts visits with Google Analytics for the people who allow it, and reports its own errors to Sentry. Both
are off in a build without their repository variables (see Configure client builds), which is also the off switch: remove
`GA_MEASUREMENT_ID` or `SENTRY_WEB_DSN`, run the production pipeline again for the same commit, and the new artifact has
no box, no link, no script, and no host for it in the policy.

- **Counting.** Nothing from Google loads, is stored or is sent until someone presses Allow analytics in the box
  (`components/cookies/`, loaded as a chunk of its own with its stylesheet). The answer is kept with its day and the
  version of the box's text (`AnalyticsChoice`), and asks again after 6 months for a No and 12 for an Allow, or when the
  text changes. Raise `AnalyticsChoice.TEXT_VERSION` in the same change as any change to what is collected, sent or
  stored, and change the lines in `cookieBoxStrings.ts` and the privacy policy with it: `cookieBoxStrings.test.ts`
  holds their numbers to the code. Google's script (`analytics/googleAnalytics.ts`) loads after the page has loaded, with
  every consent type denied first, and then analytics storage granted. The ad settings stay denied, Google signals are
  off, no user ID or account value is ever passed, and the cookies are host-only and last 13 months
  (`analytics/cookieLife.ts`). Turn off, No thanks and Undo stop counting at once and delete `_ga` and `_ga_<ID>`.
  Google's tag batches the events after the first and sends them within 5 seconds or when the page is hidden, and
  `ga-disable-<ID>` does not call them back, so what was collected in the few seconds before a withdrawal can still
  arrive (measured with its script, 2026-12-25). The privacy policy says so.
- **What is sent.** [Analytics events](analytics.md) lists every event, its values, and when it is sent, and how to add
  one. The shared Kotlin code in `core` (`analytics/`) defines them, and the web facade hands them to the page's
  counting.
- **One gate.** `coreModules` registers one `AnalyticsGate` for the app on every platform. It is closed until the
  platform opens it, and a closed gate drops every event. What reports takes `Analytics` as a required argument, so
  leaving it out does not compile. Only the code that opens and closes the gate asks for `AnalyticsGate`. The gate keeps
  a service that throws away from what it counts, so no reporter protects itself, and it may be called from any thread.
  Start a counting service before opening the gate to it, and leave the gate closed when the service does not start.
- **Phones.** Android and iOS still send nothing, because nothing opens their gate
  (`InitKoinTest.thePhonesHaveOneGateAndNothingOpensIt`). Sign-in, search and the public profile are the web's classes,
  built by the graph (`PhoneCountingTest`). The offline library reports `library_add`, `list_create` and `make_public`
  from `SyncEngine`, after the transaction that applied the server's answer committed (`OfflineLibraryAnalyticsTest`,
  `OfflineLibraryCountingRulesTest` for Undo, restarts and games another device added, `SyncEngineAnalyticsTest`, and
  `AnalyticsWiringTest` for the graph's own wiring). To count they still need an adapter from `Analytics` to their SDK
  that opens the gate, a stored answer through `AnalyticsChoice`, their own row to change it, `page_view` with
  `countedName`, `open_link` and `share` from the screens, and the store disclosures. `CountedScenarios.kt` in `core`'s
  test support holds the web and the phones to one table of scenarios: add the actions of a new report there, and its
  rows, and both paths are tested against them.
- **Errors.** `errors/errorReports.ts` listens for uncaught errors and unhandled rejections, and `report` is for the
  errors React catches. The first error loads Sentry's client (`errors/sentry.ts`, about 19 KB compressed), so a page
  without an error never downloads it. At most 5 reports leave one page load. A report is built new from an allowed
  list (the kind of error, frames in the site's own files, the release, the environment, the commit and the kind of
  page), and an error without a frame in the site's own files is not sent. Messages are left out. A
  `TypeError`, `ReferenceError` or `RangeError` whose message has a known form is reported as a fixed text for that
  form, and React's errors keep their number.
  Reports do not depend on the answer about counting and store nothing in the browser. Source maps are not uploaded: the
  public ones in `assets/` stay, and a staging error behind Cloudflare Access stays minified.
- **Tests** run with made-up IDs and answered hosts, never with Google or Sentry: `smoke.test.mjs` answers
  `googletagmanager.com` with a script that does what Google's does for the page, and keeps every hit and report. Every
  hit is also checked against the tables of [Analytics events](analytics.md). See
  [Checking analytics and error reports](analytics-qa.md), and the `analytics-qa` skill that follows it.

## Optional independent hosting

Hosting Braindance yourself needs written permission from the copyright holder. Older versions keep the licenses
they were published with (MPL-2.0 for app-v0.3.3 to app-v0.40.1) and need none. Your own Web build needs your own API
that implements [openapi.json](openapi.json), which this repository does not include. Set its HTTPS URL as
`BACKEND_BASE_URL`, run `./gradlew -PWEB_ENVIRONMENT=production :webApp:webDistribution`, and serve
`webApp/build/dist/web` over HTTPS with compression. The API's CORS allowlist must include the site's exact origin.

Serve the fixed pages' files at their paths without the extension (`popular.html` at `/popular`), `index.html` for
`/games/*`, `/game/*`, `/events/*`, and `/giveaway/*`, and `404.html` with status 404 for anything else; `_worker.js`,
`_routes.json`, and `_redirects` do this on Cloudflare Pages only. Set `WEB_PUBLIC_URL` to the site's own origin, so
canonical links and the sitemap do not point to the Braindance Web app. Cache `assets/`, whose file names carry a
hash of their content, immutably, and keep HTML and every other file revalidatable. The distribution's
`_headers` file sets these lifetimes and the security headers on Cloudflare Pages; mirror them on other hosts.

Before enabling publication workflows for your own infrastructure, replace or disable their existing deployment
steps; they do not configure a new host automatically.

## Distribution

Ship the required third-party notices with apps and browser executables, including transitive and native components.
External data, trademarks, and excluded assets have separate terms: see
[THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md). Verify API commercial and attribution permissions before
monetization and review the final package's notices.
