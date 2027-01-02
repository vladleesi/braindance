# Third-party notices

The root [license](LICENSE) does not cover the components and assets below. Preserve their notices when copying,
converting, bundling, or distributing them. Include the full applicable license texts with distributed copies.

## Agent guidelines

The imported rules in `AGENTS.md` and `docs/agent-guidance/*.md` come from
[vladleesi/agent-guidelines v4.16.0](https://github.com/vladleesi/agent-guidelines/tree/v4.16.0),
commit `ce2f93332ffbe9db3fdee434acf0029cf4e1017b`.
Selected modules in order: agent-workflow, general, product, testing, security, git, ci, release, deployment,
kotlin, compose, python and frontend. The imported rules are reproduced verbatim.
The copyright and permission notice is retained in the
[MIT license](LICENSES/Agent-guidelines-MIT.txt), separate from
first-party instructions, which are all rights reserved. This is a one-time import. Agents may suggest updates under the imported
agent-workflow rules, and updating requires explicit user approval.

The repository skills in [.agents/skills](.agents/skills) (`deliver-change`, `verify-change`, `ship-release`) and
the team delivery profiles in [.claude/agents](.claude/agents) and [.codex/agents](.codex/agents) come from the same
release and commit and use the same [MIT license](LICENSES/Agent-guidelines-MIT.txt). Codex and Claude Code share one
skills folder: `.claude/skills` links to `.agents/skills`. Local changes: both Architect profiles run at xhigh effort
instead of the release's high, and the Claude Code profiles name their models by alias instead of full ID.

[.github/scripts/check-commits.py](.github/scripts/check-commits.py) comes from the same release and commit under the same
[MIT license](LICENSES/Agent-guidelines-MIT.txt). Only its license identifier was added.

## Bundled code and fonts

| Material | Location | License and attribution |
| --- | --- | --- |
| Poppins Latin WOFF2 subsets, Google Fonts CDN v24, weights 400, 500, 600 and 700 | `webApp/src/app/fonts/poppins-v24-*.woff2` | Copyright 2020 The Poppins Project Authors. [SIL OFL 1.1](webApp/src/app/fonts/OFL.txt). The web app serves the [Google Fonts Latin subsets](https://fonts.googleapis.com/css2?family=Poppins:wght@400;500;600;700) without modification. |
| Poppins 4.004, four font weights, modified to keep only the characters of English and Spanish text | `shared/src/commonMain/composeResources/font/poppins_*.ttf` | Copyright 2020 The Poppins Project Authors. [SIL OFL 1.1](LICENSES/Poppins-OFL-1.1.txt), retained for the fonts and their modifications. [Upstream](https://github.com/google/fonts/tree/main/ofl/poppins). Subset with fontTools to Basic Latin, Latin-1 Supplement, and common punctuation and symbols, keeping all layout features and names: `pyftsubset <font> --unicodes="U+0020-007E,U+00A0-00FF,U+2010-2015,U+2018-201F,U+2020-2022,U+2026,U+2030,U+2032-2033,U+2039-203A,U+2044,U+20AC,U+2122" --layout-features='*' --name-IDs='*' --name-languages='*' --glyph-names --notdef-outline`. Other characters use the platform's fallback fonts. |
| Lucide/Feather icon adaptations | `shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/style/icons/Icon*.kt`, except the logos below and the project's own icons identified by their source headers | [Lucide ISC](LICENSES/Lucide-ISC.txt) and [Feather MIT](LICENSES/Feather-MIT.txt); both sets of notices are retained through SPDX `ISC AND MIT`. [Upstream artwork](https://github.com/lucide-icons/lucide/tree/0.468.0/icons). |
| Social platform logos from Simple Icons 14.0.0 | Same directory, `IconBlueskyLogo.kt`, `IconDiscordLogo.kt`, `IconRedditLogo.kt`, `IconSocialLogos.kt`, and `IconThreadsLogo.kt`. | [CC0-1.0](LICENSES/CC0-1.0.txt) covers the artwork. The icons identify outbound links to Bluesky, Discord, Reddit, Threads, and X. The logos remain trademarks of their respective owners, including Bluesky Social, PBC, Discord Inc., Reddit, Inc., Meta Platforms, Inc., and X Corp. The artwork license grants no trademark rights. [Upstream artwork](https://github.com/simple-icons/simple-icons/tree/14.0.0/icons). |
| Unicode Character Database 16.0.0 data: the `Default_Ignorable_Code_Point` and `Extended_Pictographic` ranges | `core/unicode/refused-text-ranges.txt`, and the tables generated from it in `core/src/commonMain/kotlin/dev/vladleesi/braindanceapp/data/text/RefusedText.kt` | Copyright © 1991-2026 Unicode, Inc. [Unicode License v3](LICENSES/Unicode-3.0.txt). [Upstream](https://www.unicode.org/Public/16.0.0/ucd/): `DerivedCoreProperties.txt` and `emoji/emoji-data.txt`, read by `.github/scripts/generate-refused-text.py`, which pins each by SHA-256. |
| Gradle wrapper | `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar` | [Apache-2.0](LICENSES/Apache-2.0.txt). Existing script copyright and license headers are preserved. |

Dependencies and SDKs retain their own terms. Application and container distributors must include the required
copyright, license, and NOTICE material for the exact components shipped, including transitive dependencies,
native libraries, and container base software. The files above do not constitute a complete binary-release notice
bundle. Generated license comments alone may omit required full license texts.

[Compose Rules for Detekt](https://github.com/mrmans0n/compose-rules/tree/v0.4.28) is a build tool under
[Apache-2.0](LICENSES/Apache-2.0.txt).

[Ruff](https://github.com/astral-sh/ruff/tree/0.17.8) lints the Python scripts in `.github/scripts`. It is a build
tool under the [MIT license](https://github.com/astral-sh/ruff/blob/0.17.8/LICENSE), installed from
`.github/ruff-requirements.txt` for checks and not shipped.

The web app's JavaScript bundle includes React and React DOM 19.3.1 and Scheduler 0.28.0 (`react`, `react-dom`,
`scheduler`) under the [MIT license](LICENSES/React-MIT.txt), and `@js-joda/core` 3.2.0, which kotlinx-datetime uses,
under the [BSD-3-Clause license](LICENSES/js-joda-BSD-3-Clause.txt). `webApp/package-lock.json` pins them, and the
bundle keeps their license comments. Its error reporter, which loads only when the page hits an error, includes
`@sentry/browser`, `@sentry/core` and `@sentry/browser-utils` 11.29.0 and `@sentry/conventions` 0.38.0 under the [MIT
license](LICENSES/Sentry-MIT.txt), pinned the same way. `web-vitals` 6.2.3 (Apache-2.0), which `@sentry/browser-utils`
depends on, is installed and left out of the bundle. Its Kotlin part, compiled from the `core` and `webApp` modules,
includes the Kotlin standard library, kotlinx.coroutines, kotlinx.serialization, kotlinx-datetime, kotlinx-io, atomicfu,
kotlinx-browser, the Ktor client, Koin with Stately, Napier, ShareKit, and Lifecycle ViewModel with AndroidX Annotation
and Collection, all under [Apache-2.0](LICENSES/Apache-2.0.txt).

The web app's build and test tools in `webApp/package-lock.json` (Vite, TypeScript, Biome, Vitest, jsdom, Testing
Library, Storybook with its docs and accessibility add-ons, and their dependencies) and Kotlin's JavaScript test tooling
in `kotlin-js-store/yarn.lock` (Karma, webpack, Mocha, and their dependencies) run only during builds and tests and are
not shipped. Besides permissive licenses, they include packages under MPL-2.0 (`lightningcss`, and `axe-core`, which
Storybook's accessibility add-on uses), 0BSD (`tslib`), BlueOak-1.0.0 (`lru-cache`, `graceful-fs`, `minipass`, and
others), PSF-2.0 (`argparse`), and CC-BY-4.0 (the `caniuse-lite` data).

Adaptive navigation uses JetBrains' Compose Multiplatform Material 3 and navigation suite
(`org.jetbrains.compose.material3:material3` and `material3-adaptive-navigation-suite`, `1.13.0`),
with Material 3 Adaptive, WindowManager, Graphics Shapes, and annotation transitive components, under
[Apache-2.0](LICENSES/Apache-2.0.txt).
See the [Compose 1.13.0 component versions](https://kotlinlang.org/docs/multiplatform/whats-new-compose-113.html#dependencies).

Sign-in on Android uses AndroidX Credential Manager (`androidx.credentials:credentials` and
`credentials-play-services-auth` 1.6.0) and DataStore (`androidx.datastore:datastore` 1.3.0) under
[Apache-2.0](LICENSES/Apache-2.0.txt), and Firebase App Check with Play Integrity (`firebase-appcheck-playintegrity`,
from the Firebase BoM) under [Apache-2.0](LICENSES/Apache-2.0.txt). Google Identity Services
(`com.google.android.libraries.identity.googleid:googleid` 1.2.1) and the Google Play services libraries it and App
Check bring are distributed under the
[Android Software Development Kit License](https://developer.android.com/studio/terms), not an open-source license;
they are linked into the Android app only. The App Check debug provider (`firebase-appcheck-debug`) is a debug-build
dependency and never ships.

The Android app opens the Web app's About, changelog, and roadmap pages in a Custom Tab through AndroidX Browser
(`androidx.browser:browser` 1.10.0) under [Apache-2.0](LICENSES/Apache-2.0.txt).

The Android and iOS apps keep the player's library in SQLite through Room (`androidx.room3:room3-runtime` and
`room3-common` 3.0.3, with `androidx.sqlite:sqlite`, `sqlite-async`, `sqlite-framework`, and `sqlite-bundled` 2.7.1),
all under [Apache-2.0](LICENSES/Apache-2.0.txt). `sqlite-bundled` compiles SQLite itself into the app, which its authors
dedicated to the public domain. Room's compiler (`room3-compiler`), its test helper (`room3-testing`, with
`kotlinx-serialization-json-okio` 1.13.0 aligned to the JSON library the app already uses), and the Kotlin Symbol
Processing Gradle plugin (`com.google.devtools.ksp` 2.3.15) run only while building and testing, under
[Apache-2.0](LICENSES/Apache-2.0.txt), and are not shipped.

The Android app includes Google's core library desugaring (`com.android.tools:desugar_jdk_libs` 2.1.5), which brings
`java.time` and other Java APIs to Android versions before 8.0. It contains OpenJDK code under the
[GNU General Public License, version 2, with the Classpath Exception](LICENSES/desugar_jdk_libs-GPL-2.0-with-Classpath-exception.txt)
and is linked into the Android app only.

The iOS app uses Google Sign-In for iOS (`GoogleSignIn-iOS` 10.x, with AppAuth-iOS, GTMAppAuth, and
GTMSessionFetcher) and Firebase App Check (`firebase-ios-sdk`) through Swift Package Manager, all under
[Apache-2.0](LICENSES/Apache-2.0.txt).
Retain the copyright, license, and any NOTICE material in the published artifacts when distributing them.

Sharing uses [ShareKit 0.9.0](https://github.com/vladleesi/kmp-sharekit/tree/v0.9.0)
(`dev.vladleesi:kmp-sharekit`) under [Apache-2.0](LICENSES/Apache-2.0.txt). Its declared runtime dependencies are the
Kotlin standard library and, on Android, AndroidX Core (`androidx.core:core`, Apache-2.0), both already used by the
application. Preserve any notices in the published artifacts.

Crash reporting on Android and iOS uses Firebase Crashlytics; see [Firebase](docs/firebase.md).

- Android: `com.google.firebase:firebase-crashlytics` from the Firebase Android BOM in
  `gradle/libs.versions.toml`, with its Firebase, Data Transport, and `javax.inject` dependencies, under
  [Apache-2.0](LICENSES/Apache-2.0.txt). It also brings Google Play services `play-services-basement` and
  `play-services-tasks`, which are under the
  [Android Software Development Kit License](https://developer.android.com/studio/terms), not an open-source license.
- iOS: `FirebaseCrashlytics` from [firebase-ios-sdk](https://github.com/firebase/firebase-ios-sdk), pinned in
  `iosApp/iosApp.xcodeproj/project.xcworkspace/xcshareddata/swiftpm/Package.resolved`, with Firebase Core,
  Installations, Sessions, GoogleDataTransport, GoogleUtilities, and Promises under
  [Apache-2.0](LICENSES/Apache-2.0.txt), and nanopb under the zlib license.

The Google Services and Crashlytics Gradle plugins run only during builds and are not shipped.

## Artwork and branding

The platform and store logos, Google's "G", and the game covers below belong to others, and the root license claims
nothing about them. Permission to redistribute them remains unverified, and inclusion in Git does not establish it.
Record the original source, permission/license, modifications, and applicable brand guidelines before redistributing
them. The Braindance kit and its copies in the apps, apart from those covers, are the project's own, with all rights
reserved.

- `shared/src/commonMain/composeResources/drawable/ic_platform_logo_*.xml` (Android, iOS, Linux, macOS,
  PlayStation, Switch, Windows, Xbox).
- `shared/src/commonMain/composeResources/drawable/ic_store_logo_*.xml` (Epic Games, GOG, Steam).
- `shared/src/commonMain/composeResources/drawable/ic_google_g.png`: Google's standard "G" logo, from
  <https://developers.google.com/static/identity/images/g-logo.png>, resized to 78 × 80 px with no other change. It is
  a Google trademark, used only in the apps' and the web app's Sign in with Google button as the
  [Sign in with Google branding guidelines](https://developers.google.com/identity/branding-guidelines) allow, which
  forbid changing its colors or proportions. Other uses need Google's permission.
- The Braindance kit in `docs/branding/`, supplied by the repository owner as `braindance-brand.zip`: the "bd" mark,
  the wordmark, and lockups with outlined Poppins Bold lettering (Poppins is listed under bundled fonts above),
  platform icons, and social and marketing images. No separate asset license was supplied. See the
  [brand usage guide](docs/branding/README.md). The cover and banner images in `docs/branding/social/` and
  `docs/branding/marketing/`, the Google Play feature graphic in `docs/branding/android/play-store/`, and the link
  preview in `docs/branding/web/` include game covers from IGDB, which remain the property of their games' rights
  holders.
- BD, the mascot, in `docs/branding/mascot/svg/`: the Braindance project's own character, drawn on the design canvas
  and supplied by the repository owner with the redesign. No separate asset license was supplied. The web app bundles
  its SVGs. See [BD](docs/branding/README.md#bd-the-mascot).
- Copies of that kit in the apps: `androidApp/src/main/ic_launcher-playstore.png`, the launcher icons in
  `androidApp/src/main/res/mipmap-*/`, and `androidApp/src/main/res/values/ic_launcher_background.xml`;
  `iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/*.png`; the icons and `og-image.png` in
  `webApp/src/jsMain/resources/`, `webApp/src/jsMain/resources/email/braindance-wordmark.png` (the wordmark on Ink at
  320 × 92 px, loaded by the API's emails), and the mark and
  wordmark SVGs from `docs/branding/logo/svg/` that the web app bundles;
  `shared/src/commonMain/composeResources/drawable/wordmark_ink.png`; and the outlines of the wordmark and
  the small mark in `shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/style/icons/BraindanceWordmark.kt`
  and `BraindanceMark.kt` there.
- `docs/branding/banner/social-header-cover-wall*.jpg`: social headers made from game covers from IGDB,
  resized and arranged. Each cover remains the property of its game's rights holders.

A copyright license for an icon does not grant general rights to its trademark. Platform software licenses also
do not determine the licenses of platform logos or mascot artwork.

## External data

Game covers, screenshots, giveaway images, descriptions, metadata, and brands supplied by IGDB/Twitch or GamerPower,
and the videos and video thumbnails that YouTube serves for game trailers and for the newest video on Braindance's
channel, remain subject to their rightsholders' and service terms, not this repository's license. API access does
not establish ownership of that content. Follow
[IGDB's commercial and attribution requirements](https://api-docs.igdb.com/#business-related-faq) and
[GamerPower's API terms](https://www.gamerpower.com/api-read), including attribution and the restriction on selling
its data without permission.
