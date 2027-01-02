# Braindance
[![Development status: in development](https://img.shields.io/badge/status-in%20development-FFEE0A?style=flat-square&labelColor=0A0D14)](#-platforms) [![Platforms: Android, iOS, and Web](https://img.shields.io/badge/platforms-Android%20%C2%B7%20iOS%20%C2%B7%20Web-22ECFF?style=flat-square&labelColor=0A0D14)](#-platforms) [![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?logo=kotlin&logoColor=white&style=flat-square&labelColor=0A0D14)](https://kotlinlang.org/docs/multiplatform.html) [![App source release](https://img.shields.io/github/v/release/vladleesi/braindance?filter=app-v%2A&label=source&color=22ECFF&labelColor=0A0D14&style=flat-square)](https://github.com/vladleesi/braindance/releases) [![Production CI on master](https://img.shields.io/github/actions/workflow/status/vladleesi/braindance/build-test-push.yml?branch=master&event=push&label=CI&labelColor=0A0D14&style=flat-square)](https://github.com/vladleesi/braindance/actions/workflows/build-test-push.yml?query=branch%3Amaster+event%3Apush) [![Web publication checks on master](https://img.shields.io/github/check-runs/vladleesi/braindance/master?nameFilter=Publish%20Validated%20Master%20Web%20App%20%2F%20Deploy%20Web%20App%20to%20Cloudflare%20Pages&label=Web%20publication&labelColor=0A0D14&style=flat-square)](https://github.com/vladleesi/braindance/actions/workflows/build-test-push.yml?query=branch%3Amaster+event%3Apush) [![License: all rights reserved](https://img.shields.io/badge/license-all%20rights%20reserved-FF2E88?style=flat-square&labelColor=0A0D14)](#-license)

<div align="center">

<a href="https://braindancegg.com/"><img src="docs/branding/marketing/banner-1600x500.png"
  alt="Find what to play next. braindancegg.com, for Android, iOS, and Web" width="100%"></a>

### Find what to play next.

Popular and upcoming games, similar titles and free giveaways — in one place.<br>
For **Android · iOS · Web**.

**[Open the web app](https://braindancegg.com/)**
&nbsp;·&nbsp; [Report a bug](https://github.com/vladleesi/braindance/issues/new?template=bug_report.md)
&nbsp;·&nbsp; [Contribute](CONTRIBUTING.md)

</div>

---

Braindance is a game discovery app in active development. This repository contains the Android, iOS, and Web clients,
built with Kotlin Multiplatform: Compose Multiplatform on Android and iOS, and React with TypeScript on
the web.

## ✨ Features

**Discover what to play**
- **What's hot and what's next.** Home shows Popular Right Now, Releasing This Week, and Most Anticipated, with free
  giveaways and upcoming gaming events alongside. Discover adds the year's top games and Popular of All Time.
- **Search as you type.** Find any game by title in Discover, with results while you type.

**Decide with everything on one page**
- **The whole picture.** Release dates, platforms, scores, credits, play times, trailers, and screenshots, with
  links to stores, websites, and socials when available.
- **The right version.** See every edition and DLC, and jump to similar games.

**Share it, make it yours**
- **Shareable links.** Send any game or list through your device's share sheet, or copy the link.
- **Your look.** Choose Light, Dark, or System appearance.

**Your account**
- **Sign in your way.** Use email and password, a passkey, or Google.
- **Stay in control.** Add two-step verification, review signed-in devices, or delete your account.
- **Your library.** Keep a private library with statuses, a wishlist, and your own lists. On Android and iOS it works
  offline and syncs when you are back online.

Accounts are part of this checkout. The [web app](https://braindancegg.com/) follows published releases.

**Coming next:** store library sync, a release calendar, tag filters, and a news feed you can customize. See the
[roadmap](https://braindancegg.com/roadmap).

## 📱 Platforms

| Platform | Availability |
| --- | --- |
| **Web** | [Open the web app](https://braindancegg.com/) in an up-to-date browser. |
| **Android and iOS** | Store releases are planned. Until then, the Android alpha is on [Discord](https://discord.gg/XawnYAVdzj), and iOS follows Android. |

The version of this checkout is [0.42.0](https://github.com/vladleesi/braindance/releases/tag/app-v0.42.0).
[GitHub releases](https://github.com/vladleesi/braindance/releases) provide source code. See
[CHANGELOG.md](CHANGELOG.md) for changes by version.

## 🧩 Architecture

<img src="docs/architecture.svg"
  alt="Braindance architecture: Android and iOS share Compose Multiplatform UI in shared, the React and TypeScript web app uses a Kotlin/JS facade, and all three build on the Kotlin Multiplatform core module, which calls the Braindance API. A Cloudflare edge worker reads the API for page metadata and link previews."
  width="100%">

| Directory | What it owns |
| --- | --- |
| `core/` | Data, sign-in, ViewModels, and application logic shared by every client, without UI. |
| `shared/` | Compose UI for Android and iOS, built on `core`. |
| `androidApp/`, `iosApp/` | Android and iOS entry points and integration. |
| `webApp/` | The web app at [braindancegg.com](https://braindancegg.com/): a React and TypeScript UI over a Kotlin/JS facade of `core`, with the HTML shell and browser assets. |

The clients use a separately maintained, private Braindance API. The
[OpenAPI contract](docs/openapi.json) documents the endpoints the clients depend on. The API serves game data
from [IGDB](https://www.igdb.com/) and giveaways from [GamerPower](https://www.gamerpower.com/), and keeps provider
credentials on the server.

## 📚 Documentation

| Guide | Covers |
| --- | --- |
| [Development](docs/development.md) | Setup, code style, validation, and distribution. |
| [Product design](docs/design/README.md) | Shared layouts, theme, and interface components. |
| [Brand assets](docs/branding/README.md) | Logos, icons, banners, palette, and usage. |
| [Releases](docs/releases.md) | Versioning, staging, publication, and recovery. |
| [Firebase](docs/firebase.md) | Crash reporting and tester distribution. |
| [Security checks](docs/security.md) | CI security checks, repository settings, and Android backups. |

## 🚀 Quick start

This quick start is for the maintainer and for people with written permission from the copyright holder. The
[license](#-license) does not allow anyone else to copy or use the code.

Use JDK 21 and the checked-in Gradle wrapper. Run commands from the repository root.

```sh
git clone https://github.com/vladleesi/braindance.git
cd braindance
```

To browse with built-in sample data, add the following to the root `local.properties`, creating the file if needed.
The sample data works offline and requires no API credentials.

```properties
API_FIXTURES=true
```

| Platform | Run locally |
| --- | --- |
| Web | Run `./gradlew :webApp:webDev` and open `http://localhost:8080/`. |
| Web design system | Run `./gradlew :webApp:webStorybook` and open `http://localhost:6006/`. |
| Android | Run `androidApp` in Android Studio or build a debug APK with `./gradlew :androidApp:assembleDebug`. |
| iOS | On macOS, open `iosApp/iosApp.xcodeproj` in Xcode and run `iosApp` on an iOS Simulator. |

To exercise account flows, configure a development build with a staging API. The
[development guide](docs/development.md) covers platform requirements, API settings, and validation.

## 🤝 Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for bug reports and ideas. Report vulnerabilities privately using the
[security policy](SECURITY.md).

## 📄 License

[All rights reserved](LICENSE). First-party source, tests, build scripts, configuration, and documentation in this
repository are published to be read. Using, copying, changing, or distributing them needs written permission.

- All rights are reserved from commit 85016ff468d5d0fe912fd020b59815de069efd07 on. The commit before it,
  de511481b69c583ba1513c4a40a0f84c25df5d19, already says 0.41.0 and still carries
  [MPL-2.0](LICENSES/MPL-2.0.txt). Each earlier commit keeps the license in its own LICENSE file: Apache-2.0 from
  89f512ba7609043e6e426d4ce798c9af9bd3ec93 (2023-05-01), GPL-3.0 from 2691a48c2c74efb26ee3ef3f3b6fb832074c41bb
  (2023-05-25), and MPL-2.0 from 56df76993638a9e78d83aae4afeff59fd1684ba3 (2026-10-13). The first app release with
  MPL-2.0 is app-v0.3.3 and the last is app-v0.40.1. Those versions keep the rights they were published with.
- The private backend is not part of this repository. Backend source in earlier Git history keeps the terms it was
  published under and is no longer maintained here.
- Third-party code, fonts, artwork, and external data have separate terms and exclusions in
  [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Game covers are © their respective owners, via
  [IGDB](https://www.igdb.com/).

The same notice applies to first-party files without inline comments. See
[distribution guidance](docs/development.md#distribution) for third-party notices and terms.

---

<div align="center">

<a href="https://braindancegg.com/"><img src="docs/branding/logo/svg/mark-small-on-ink.svg" alt="Braindance mark" width="40"></a>

<sub><b>braindance</b> · Find what to play next.</sub>

</div>
