# Audiobookshelf provider checklist

## Validation record

- Provider type: `Audiobookshelf`
- Server URL/account/catalog: `Live Audiobookshelf profile used by the user; server label/account not recorded`
- App build/APK: `app/build/outputs/apk/debug/Lagrange-debug-202612181215.apk` (final R8 candidate; SHA-256 `9481da6cfc0a02c563c4b709697872557c8834f66b88a89e538079baae60f172`; copied to the main checkout with matching hash, not yet installed)
- Device: `Samsung SM-S931B, Android API 37`
- Maintainer/requester: `Van Geaux`
- Manual validation: `2026-12-18: user confirmed selected M4B Play opens the full player on device. This predates the compact-player-first return-to-Browser change; that behavior remains pending device validation.`
- Result key: `[x] Pass  [!] Fail  [-] Blocked / unavailable  [ ] Not tested`
- [x] Automated verification: the current full JVM, focused API 35 composition, lint, R8 build, APK path, and SHA-256 are recorded in the [Audiobookshelf integration guide](../providers/audiobookshelf/integration.md). No authenticated live API/progress round-trip or physical-device download validation has been recorded.

Do not mark an item passed from source inspection, compilation, or a MockWebServer test alone. Record the exact build, server label, device, media kind, and observed result when manually validating.

## 1. Server setup and authentication

- [ ] Audiobookshelf is selectable as a distinct provider and remains distinct after profile restoration/provider switching.
- [ ] `GET /status` accepts only a successful Audiobookshelf-marked response; an unrelated server or generic 401/403 is rejected.
- [ ] Login sends root-level `POST /login` with username/password and `x-return-tokens: true`; reverse-proxy path prefixes are preserved.
- [ ] Valid credentials establish the profile's Audiobookshelf session and authenticated account scope from the stable `id` returned by `GET /api/me`; mutable username/email fields must not be used as identity fallbacks. Invalid credentials or identity-probe failures do not reuse another provider's session or expose credentials in logs/profile fields.
- [ ] Expired access-token recovery calls root-level `POST /auth/refresh` with the refresh token, rotates both tokens, and retries the failed API call once.
- [ ] Logout, process restart, provider switching, and multiple profiles preserve session isolation. Tokens do not appear in ordinary profile metadata.

## 2. Libraries, catalog, and detail

- [ ] `GET /api/libraries` lists accessible non-podcast book libraries and library selection is profile/server scoped.
- [ ] Catalog paging uses `GET /api/libraries/{libraryId}/items`, zero-based pages, explicit limits, and `results`/`total` metadata; load-more, empty, error, and refresh states behave correctly.
- [ ] Item detail uses `GET /api/items/{itemId}?expanded=1&include=progress` and maps nested `media.metadata`, authors, series, cover, and file identities without confusing item IDs with file IDs.
- [ ] Provider switching does not show stale catalog/detail data from BookOrbit or a different Audiobookshelf profile.
- [ ] Search, Home shelves, general Series/Author catalogs, statuses other than `READ`/`UNREAD`, sessions, annotations, bookmarks, achievements, statistics, and provider-cache controls are hidden or explicitly unavailable unless implemented.

## 3. Media, downloads, and offline files

- [ ] Audio playback requests the selected file using `GET /api/items/{itemId}/file/{fileId}` with bearer auth, preserving the configured proxy prefix.
- [ ] Ebook downloads use the selected ebook route and its exact file identity; a selected file never silently falls back to a different attachment. The active profile must resolve an authenticated account scope before a media request is sent.
- [ ] 401/403 on media routes enter the provider's established session-recovery flow; a public cover response is not used to infer public media access.
- [ ] Selected media streams/downloads through the authenticated provider module with progress/cancellation/error handling and provider/profile/file identity; failed or cancelled replacement leaves an existing completed copy usable. Local Books browsing and offline Audiobookshelf audio playback are unavailable. An EPUB/PDF already present in the selected file's local path can open through Readium; this is not automatic download-on-open or offline catalog support.
- [ ] Local deletion removes only the selected Audiobookshelf download record/file and does not affect another profile/provider.

## 4. Progress and completion

- [ ] Progress read maps `GET /api/me/progress/{itemId}`; HTTP 404 is treated as no saved progress, not as a successful empty payload.
- [ ] Audiobook progress reads/writes use the exact media progress route; successful progress PATCH returns empty HTTP 200 and is not parsed as JSON.
- [ ] Selected EPUB/PDF opens through the shared Readium reader only when a non-empty local file already exists; no remote ebook stream or download-on-open is attempted. This boundary has focused API 35 composition coverage but is not manually validated with a live Audiobookshelf server.
- [ ] `READ` marks an audiobook finished via supported progress fields; `UNREAD` removes only the active progress record by progress-record ID. Other shared read statuses stay unavailable, and a live read-back confirms both transitions.
- [ ] Live server read-back verifies audiobook player progress and `READ`/`UNREAD`.
- [-] Server-saved EPUB/PDF locator restoration is not implemented; this is separate from opening an already-downloaded local file through Readium.
- [ ] Logout, account switching, and offline operation do not leak or misattribute progress.

## 5. Automated/source checks (not manual validation)

- Audiobookshelf upstream server source is the contract authority; Dexxicon is only an integration example.
- JVM contract tests cover auth/API requests, catalog/detail parsing, progress behavior, selected audio/ebook routes, streaming download auth/recovery, and explicit HTTP failures.
- The provider preserves the selected media kind, format, and file identity in reader state: Audiobookshelf audio produces an authenticated playback state, while an already-downloaded EPUB/PDF reaches the shared local Readium reader. Remote ebook streaming, download-on-open, Local Books browsing, and offline audiobook playback remain unavailable.
- The 14-test Audiobookshelf composition instrumentation class passed earlier in this follow-up on `emulator-5554` (Android 15/API 35), before the current coordinator player-presentation changes. Its final rerun did not execute any tests: Gradle UTP failed while installing `app-debug.apk` with `Cannot install split APKs with API level < 21` (result XML: 0 tests). This is a test-installation blocker, not evidence of an assertion failure.
- The full Android instrumentation suite was not run for this follow-up. A separate earlier 359-test invocation timed out after 10 minutes at 42 tests, with activity, notification, and catalog UI test failures; that older run is not evidence about this final tree.
- Final-tree full JVM, lint, R8 build, and timestamped APK/hash evidence is recorded in `docs/providers/audiobookshelf/integration.md`. User-device confirmation of M4B player opening is recorded above; the compact-player-first return-to-Browser behavior, authenticated route/progress round-trip, and physical-device download validation remain pending.
