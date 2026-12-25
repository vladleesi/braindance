# Braindance
[![Development status: in development](https://img.shields.io/badge/status-in%20development-FFEE0A?style=flat-square&labelColor=0A0D14)](#-platforms) [![Platforms: Android, iOS, and Web](https://img.shields.io/badge/platforms-Android%20%C2%B7%20iOS%20%C2%B7%20Web-22ECFF?style=flat-square&labelColor=0A0D14)](#-platforms) [![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?logo=kotlin&logoColor=white&style=flat-square&labelColor=0A0D14)](https://kotlinlang.org/docs/multiplatform.html) [![App source release](https://img.shields.io/github/v/release/vladleesi/braindance?filter=app-v%2A&label=source&color=22ECFF&labelColor=0A0D14&style=flat-square)](https://github.com/vladleesi/braindance/releases) [![Production CI on master](https://img.shields.io/github/actions/workflow/status/vladleesi/braindance/build-test-push.yml?branch=master&event=push&label=CI&labelColor=0A0D14&style=flat-square)](https://github.com/vladleesi/braindance/actions/workflows/build-test-push.yml?query=branch%3Amaster+event%3Apush) [![Web publication checks on master](https://img.shields.io/github/check-runs/vladleesi/braindance/master?nameFilter=Publish%20Validated%20Master%20Web%20App%20%2F%20Deploy%20Web%20App%20to%20Cloudflare%20Pages&label=Web%20publication&labelColor=0A0D14&style=flat-square)](https://github.com/vladleesi/braindance/actions/workflows/build-test-push.yml?query=branch%3Amaster+event%3Apush) [![License: MPL-2.0](https://img.shields.io/badge/license-MPL--2.0-FF2E88?style=flat-square&labelColor=0A0D14)](#-license)

<div align="center">

<a href="https://braindancegg.com/"><img src="docs/branding/marketing/banner-1600x500.png"
  alt="braindance — Find what to play next. Android · iOS · Web" width="100%"></a>

### Find what to play next.

Popular and upcoming games, similar titles and free giveaways — in one place.<br>
Open-source clients for **Android · iOS · Web**.

**[braindancegg.com](https://braindancegg.com/)** &nbsp;·&nbsp; **[Open the web app](https://app.braindancegg.com/)**
&nbsp;·&nbsp; [Report a bug](https://github.com/vladleesi/braindance/issues/new?template=bug_report.md)
&nbsp;·&nbsp; [Contribute](CONTRIBUTING.md)

</div>

---

Braindance is a game discovery app in active development. This repository contains the open-source Android, iOS, and
Web clients, built with Kotlin Multiplatform: Compose Multiplatform on Android and iOS, and React with TypeScript on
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

Accounts are part of this checkout. The [web app](https://app.braindancegg.com/) follows published releases.

**Coming next:** store library sync, a release calendar, tag filters, and a news feed you can customize. See the
[roadmap](https://braindancegg.com/#roadmap).

## 📱 Platforms

| Platform | Availability |
| --- | --- |
| **Web** | [Open the web app](https://app.braindancegg.com/) in an up-to-date browser. |
| **Android and iOS** | Build from source. Store releases are planned. |

The version of this checkout is [0.40.1](https://github.com/vladleesi/braindance/releases/tag/app-v0.40.1).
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
| `webApp/` | The web app: a React and TypeScript UI over a Kotlin/JS facade of `core`, with the HTML shell and browser assets. |
| `landing/` | The public website at [braindancegg.com](https://braindancegg.com/). |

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

See [CONTRIBUTING.md](CONTRIBUTING.md) for bug reports, ideas, and pull requests. Report vulnerabilities privately
using the [security policy](SECURITY.md).

## 📄 License

First-party source, tests, build scripts, configuration, and documentation in this repository use
[MPL-2.0](LICENSE). Modification, redistribution, commercial use, and forks are permitted under its terms; preserve
notices and MPL source rights.

- Previously published GPL versions retain their rights.
- The private backend is not part of this repository. Backend source in earlier Git history keeps the terms it was
  published under and is no longer maintained here.
- Third-party code, fonts, artwork, and external data have separate terms and exclusions in
  [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Game covers shown on the landing site are © their respective
  owners, via [IGDB](https://www.igdb.com/).

For first-party files without inline comments, this notice applies:

> This Source Code Form is subject to the terms of the Mozilla Public License, v. 2.0.
> If a copy of the MPL was not distributed with this file, You can obtain one at https://mozilla.org/MPL/2.0/.

See [contribution requirements](CONTRIBUTING.md#licensing) and
[distribution guidance](docs/development.md#distribution) for notices, corresponding source, and third-party
terms.

---

<div align="center">

<a href="https://braindancegg.com/"><img src="docs/branding/logo/svg/mark-small-on-ink.svg" alt="Braindance mark" width="40"></a>

<sub><b>braindance</b> · Find what to play next.</sub>

</div>
