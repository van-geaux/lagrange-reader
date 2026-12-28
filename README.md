# Lagrange Reader

<div align="center">

<img src="artwork/lagrange-mark.svg" alt="Lagrange Reader logo" width="180">

# Lagrange Reader

An offline-first Android reader for BookOrbit, Komga, Kavita, Grimmory, Audiobookshelf, generic OPDS 1 catalogs, and local-folder/WebDAV libraries.

[![License: GPLv3](https://img.shields.io/badge/license-GPLv3-blue)](LICENSE)
[![Version 2.3.1](https://img.shields.io/badge/version-2.3.1-blue)](https://github.com/van-geaux/lagrange-reader/releases/tag/v2.3.1)
[![Build](https://img.shields.io/github/actions/workflow/status/van-geaux/lagrange-reader/android-debug.yml?branch=main&label=build)](https://github.com/van-geaux/lagrange-reader/actions/workflows/android-debug.yml)
[![Downloads](https://img.shields.io/github/downloads/van-geaux/lagrange-reader/total?label=Downloads&logo=github)](https://github.com/van-geaux/lagrange-reader/releases)

</div>

Lagrange Reader is an independent Android app for reading and listening to books from [BookOrbit](https://github.com/BookOrbit), [Komga](https://komga.org/), [Kavita](https://www.kavitareader.com/), [Grimmory](https://grimmory.org/), and [Audiobookshelf](https://www.audiobookshelf.org/) servers, plus generic OPDS 1 catalogs, local folders, and WebDAV sources. It began with a personal need: I wanted an app that lets me take my library with me and read offline.

It is now for anyone who wants a native Android experience for a library available from one of these servers, an OPDS 1 catalog, a local folder, or a WebDAV root, whether they operate the server themselves or access it through an account or catalog URL.

Your configured library source remains the source of truth for its catalog. Lagrange is the Android client: it lets you browse, download, read, listen where supported, and keep working when your connection is unavailable. Progress synchronization is provider-specific; local-folder and WebDAV sources do not sync reading state.

Development was AI-assisted, with the implementation, testing, and product decisions reviewed by the project owner.

## Contributing

Contributions are welcome. Start with an issue or feature discussion, then follow the repository workflow in [`CONTRIBUTING.md`](CONTRIBUTING.md) before opening a pull request. Translation contributions are managed through [Crowdin](https://crowdin.com/project/lagrange-reader); see [`TRANSLATIONS.md`](TRANSLATIONS.md) for the translator workflow. Security reports should follow [`SECURITY.md`](SECURITY.md).

## Screenshots

The following screenshots show the main reading and library experience.

![Home, library, and audiobook player](screenshots/combined-image.jpg)
<details>
<summary>More screenshots</summary>

![Home, EPUB reading, and downloads](screenshots/combined-image-1.jpg)

![Profile, EPUB reading, and reader controls](screenshots/combined-image-2.jpg)

![Android Auto Player](screenshots/aa_now_playing.png)
![Android Audio home tab](screenshots/aa_home_tab.png)
![Android Audio Library browsing](screenshots/aa_library_tab.png)
![Android Audio Library author browsing](screenshots/aa_library_tab_authors.png)

</details>

## Who this is for

Use Lagrange if you have:

- access to a supported library source and any account or credentials it requires;
- an Android phone or tablet running Android 8.0 (API 26) or newer;
- books, comics, PDFs, or audiobooks that you want available away from the server.

Lagrange is not a standalone ebook reader and does not host a library server or catalog. You need access to one of the supported sources listed below.

## Get started

1. Install the latest [Lagrange release](https://github.com/van-geaux/lagrange-reader/releases).
2. Open the app, choose a supported library source, and enter its server or catalog URL. Prefer HTTPS, especially outside your home network.
3. Sign in if the selected source requires authentication.
4. Browse your libraries, open a book, or download content from Book Detail for offline use.

Authentication options vary by source. See the supported servers and catalogs section below for each integration's available sign-in methods. Grimmory and BookOrbit expose server-hosted OIDC through the existing embedded sign-in flow. Audiobookshelf offers optional OIDC sign-in through the in-app SSO flow when enabled by the server administrator and when Lagrange's mobile redirect URI is allow-listed. Native AppAuth/Custom Tabs is not implemented.

## How the client works

Lagrange is a standalone native Android client, not a wrapper around any provider's web interface. It has its own Compose browsing experience, Room-backed local catalog and caches, durable offline downloads, background synchronization, Readium-based publication readers, and persistent Media3 audiobook playback with Android Auto browsing and media-session support. The configured provider supplies authenticated server and library data; Lagrange owns the Android interface, local state, reading, listening, and offline behavior.

The important boundary is simple: the configured provider stays authoritative, while Lagrange maintains useful local state so reading and listening can continue through unreliable connectivity. This also means Lagrange does not attempt to replace any provider's administration, integrations, or web interface.

## Features

- **Offline-first library:** Browse cached books and reopen downloaded EPUB, PDF, CBZ, and supported audiobook files without a connection.
- **Two-way sync:** Sync supported reading/listening progress and status, queuing changes while offline.
- **EPUB reading:** Paginated or experimental continuous reading, themes, fonts, bookmarks where supported, publisher narration, and Android text-to-speech.
- **PDF and comic reading:** Read PDFs and image comics, including CBZ and online CBR/CB7, with optional continuous reading across adjacent volumes.
- **Audiobook playback:** Chapter navigation, seeking, speed control, resume, read-along, and background playback where supported.
- **Android Auto:** Browse audiobooks across Home, Downloaded, Recent, and Libraries/Series, search by voice, navigate chapter queues, adjust playback speed, and configure steering-wheel chapter skips, speed-scaled progress tracking, and chapter-only progress bars.
- **Library discovery:** Home, libraries, authors, series, search, achievements, local books, filters, and sorting. Home's **Currently Reading** shelf includes unfinished books with progress even when a provider omits reading status.
- **Reliable offline downloads:** Track progress, cancel or retry downloads, validate and safely replace cached files; in-app updates use Android's installer.
- **Personalized controls:** App and reader themes, orientation, motion, cellular download, cache, and background-network settings.

## Supported servers and catalogs

Supported sources include native server integrations for BookOrbit, Komga, Kavita, Grimmory, and Audiobookshelf, generic OPDS 1 catalog feeds, local folders, and WebDAV. OPDS is a catalog/feed, not a server product; capabilities and authentication vary by source.

- [BookOrbit](docs/providers/bookorbit/)
- [Komga](docs/providers/komga/)
- [Kavita](docs/providers/kavita/)
- [Grimmory](docs/providers/grimmory/) — native `/api/v1` integration; refresh-token rotation and authenticated status/progress read-after-write remain unverified. See the [integration status](docs/providers/grimmory/integration.md).
- [Audiobookshelf](docs/providers/audiobookshelf/integration.md) — username/password sign-in and optional server-configured OIDC/SSO; live OIDC and device validation remain pending.
- [OPDS 1 catalogs](docs/providers/opds/integration.md) — generic Atom-feed browsing, acquisition downloads, paging, and optional Basic Auth. Bearer/cookie auth and server-specific extensions are unsupported; existing Calibre-Web Automated profiles remain compatible, but new CWA setup is not offered.
- [Local folders and WebDAV](docs/providers/folder-libraries.md) — add multiple independent folder sources and browse nested paths from the Library with the fixed book-folder layout. Server-side reading-state sync is unavailable for these sources.

See the linked integration guides for authentication details. Provider-specific validation is tracked in the [provider function matrix](docs/provider-checklists/module-function-matrix.md).

## Supported formats

| Format | Online | Offline | Notes |
| --- | :---: | :---: | --- |
| EPUB / KEPUB | Yes | Yes | Full paginated reader with themes, margins, chapters, resume, publisher narration, and foreground-service Android text to speech that continues through rotation and screen lock. |
| PDF | Yes | Yes | Readium PDF reader with page navigation and resume. |
| CBZ | Yes | Yes | Image-based comic reader. |
| CBR / CB7 | Yes | Yes | Online page extraction is supported; offline reading uses client-side RAR4/RAR5/7z extraction into a cached CBZ. User-confirmed offline opening works. |
| Audiobooks supported by BookOrbit | Yes | Yes | Readium audio playback with chapters, speed control, seeking, and resume. |

The following ebook formats are intentionally not supported at this time: MOBI, AZW, AZW3, and FB2. Conversion may be considered later. Audiobook and unusual comic files still benefit from broader device testing.

## Sync accuracy by format

| Format | What syncs | Accuracy notes |
| --- | --- | --- |
| EPUB / KEPUB | Overall `percentage`, plus a one-based chapter/page fallback | Server `percentage` is generally an accurate overall-progress signal, but the exact in-chapter/on-screen location is approximate since exact Readium `Locator`/CFI is not uploaded. Same-device resume from the local Readium `Locator` is usually exact. |
| PDF | Page-index progress | Synchronizes the current page index; subject to queue/throttle and network delay, so it does not guarantee pixel- or viewport-exact cross-device resume. |
| CBZ | Page-index progress | Same page-index synchronization and delay characteristics as PDF. |
| CBR / CB7 | Page-index progress | Same page-index synchronization and delay characteristics as PDF; offline reading uses client-side extraction into a cached CBZ. |
| Audiobooks | Periodic position/percentage snapshots | Position is sampled locally and queued/throttled before upload, so server-side progress reflects a periodic snapshot rather than an exact wall-clock playback timestamp. |
| Unsupported formats (MOBI, AZW, AZW3, FB2) | Nothing | No reader or progress sync is available for these formats. |

Progress uploads are queued and throttled rather than sent immediately, and can be delayed by connectivity; a clean reader/player close attempts a best-effort flush of the pending queue but is not guaranteed to complete before the app fully closes offline.

## Server reading sessions

| Format | Session starts | Pause/close behavior | Progress and timing |
| --- | --- | --- | --- |
| EPUB / KEPUB | When usable publication content opens | Ordinary backgrounding pauses the interval unless foreground TTS is actively reading; pausing TTS or closing the reader finalizes it | Percentage/chapter fallback; visible reading plus active foreground-service TTS time |
| PDF | When usable pages open | Same pause/resume and close behavior as EPUB | Page-based percentage; active foreground time only |
| CBZ / CBR / CB7 | When usable comic pages open | Same pause/resume and close behavior as EPUB | Page-based percentage; CBR/CB7 may be normalized to a cached CBZ locally, while the original BookOrbit file ID is retained |
| Audiobooks | When actual playback begins | Tapping pause finalizes the active listening interval; play starts a new interval; player close also finalizes it | Wall-clock active listening duration and periodic position/percentage; playback speed does not multiply session duration |

Preview sessions are excluded. Sessions shorter than 10 seconds are discarded by the client. Paused, background, and idle time is not counted. Server sessions support analytics and reading history; exact local audiobook seeking remains backed by Lagrange's local session history.

## Privacy, telemetry, and data

Lagrange does not include behavioral telemetry, advertising tracking, an analytics SDK, or a remote crash-reporting service. It does not collect usage events or device identifiers for the Lagrange project.

The app does send functional requests to the provider server that you configure. Depending on the provider and features you use, this includes authentication, library and book metadata, cover and media requests, reading/listening progress, reading-status changes, personal ratings, Statistics requests, and server reading-history requests. These requests are required for the app to browse, synchronize, read, listen, and recover progress.

Lagrange stores app data locally in its private Android sandbox, including session cookies, cached catalog data, downloaded files, reader state, queued progress, preferences, and exact local audiobook session history. Exact local audiobook session-history events are not uploaded by Lagrange; a server-history view only reads analytics records already stored by providers that expose that capability.

The configured provider may retain or log normal server-side request information such as account activity, request timestamps, and network metadata. That server-side retention is controlled by the provider and its administrator, not by Lagrange. Use HTTPS for the configured server; cleartext HTTP can expose credentials, session tokens, metadata, progress, and content on the network. See [`docs/privacy.md`](docs/privacy.md) for more details.

## Android permissions

Lagrange uses Android's Storage Access Framework when you choose a download folder. The system folder picker grants read/write access to that selected tree, and Lagrange persists the grant for later downloads. On Android 8.0–9 (API 26–28), the app also declares the legacy shared-storage permission needed by direct file-export features, but selected-folder downloads continue to use the user-approved folder grant rather than broad filesystem access.

Lagrange requests only the permissions needed for networking, media playback, playback notifications, and the legacy direct-export path:

| Permission | Why it is requested |
| --- | --- |
| `INTERNET` | Connect to the configured provider server for authentication, catalog data, content, synchronization, and media playback. |
| `ACCESS_NETWORK_STATE` | Detect whether a network is available and apply the app's online/offline and background-network behavior. |
| `FOREGROUND_SERVICE` | Keep audiobook playback running in a foreground service when the app is backgrounded. |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Declare that the foreground service is used for media playback under current Android rules. |
| `POST_NOTIFICATIONS` | Show audiobook playback controls and other user-visible notifications on Android versions that require notification permission. |
| `WRITE_EXTERNAL_STORAGE` (API 26–28) | Save exported cover images on older Android versions when the user explicitly starts a direct file export. It is not used as the permission mechanism for a selected download folder. |

The app does not request location, contacts, camera, microphone, phone, SMS, `MANAGE_EXTERNAL_STORAGE`, all-files access, or advertising-ID permissions.

## Roadmap

Remaining follow-up work includes but is not limited to:

- Support for additional book formats; MOBI, AZW, AZW3, and FB2 remain unsupported.
- BookOrbit, Grimmory, and Audiobookshelf have provider-specific in-app OIDC flows; live provider/identity-provider and device validation remains required. Native AppAuth/Custom Tabs is separate follow-up work.
- Broader bulk actions for Local books beyond the implemented multi-select `Delete local` flow.

More details are in the [Roadmap](docs/roadmap.md)

## Building manually

### Requirements

- Windows, macOS, or Linux with a current Android Studio installation.
- JDK 17.
- Android SDK with API 37 installed.
- An Android device or emulator running API 26 or newer for manual testing.

Clone the repository, open it in Android Studio, and let it use the included Gradle wrapper. From a terminal at the repository root, the release build is:

```text
# macOS/Linux
./gradlew assembleRelease

# Windows PowerShell
.\gradlew.bat assembleRelease
```

The generated APK is:

```text
app/build/outputs/apk/release/app-release.apk
```

For local builds, the signed APK is generated under `app/build/outputs/apk/release/`. Distributed APKs are published as GitHub Release assets. Starting with 1.5.2, releases provide `Lagrange-<version>.apk` as the normal combined download, plus `Lagrange-<version>-x86.apk`, `Lagrange-<version>-x86_64.apk`, and `Lagrange-<version>-arm.apk` for manual ABI selection. If you are unsure which ABI to use, download the plain `Lagrange-<version>.apk` file. Keep `release-key.jks` and `keystore.properties` backed up securely; they are intentionally ignored by Git.

Useful verification commands are:

```text
# macOS/Linux
./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assemblePerfR8

# Windows PowerShell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assemblePerfR8
```

The standard `assembleDebug` APK is unminified for IDE development. Device-test handoffs use the R8-enabled `perfR8` variant, built with `assemblePerfR8`; it produces the timestamped APK under `app/build/outputs/apk/debug/`. Both variants are built for 64-bit ARM devices only (`arm64-v8a`).

For machine setup details and the manual test matrix, see [`docs/setup.md`](docs/setup.md) and [`docs/testing.md`](docs/testing.md).

## Design inspiration and attributions

Lagrange Reader's interface and interaction ideas were informed by the clarity and workflows of [Plex](https://www.plex.tv/), [Komga](https://komga.org/), [Audiobookshelf](https://www.audiobookshelf.org/), and [Suwayomi](https://suwayomi.org/). These projects are inspirations only; Lagrange Reader is independently developed and is not affiliated with, endorsed by, or sponsored by them.

## License and acknowledgements

Lagrange Reader is licensed under the [GNU General Public License, version 3](LICENSE). A Google Play release is planned.

Third-party libraries and embedded assets remain under their respective licenses. See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) for the dependency and attribution inventory. See [`docs/privacy.md`](docs/privacy.md) for the app's local-data and network behavior.

Thank you to the BookOrbit maintainers and contributors for the server and library experience that inspired this app, to the Readium Foundation and open-source library authors whose work makes the reader possible, and to everyone who tests Lagrange and reports issues.
