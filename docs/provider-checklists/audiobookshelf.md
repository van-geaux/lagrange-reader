# Audiobookshelf provider checklist

## Validation record

- Provider type: `Audiobookshelf`
- Server URL/account/catalog: `Not used; no live server credentials or fixture supplied`
- App build/APK: `app/build/outputs/apk/debug/Lagrange-debug-202612172204.apk` (fresh R8 handoff build; SHA-256 is recorded in the integration guide)
- Device: `emulator-5554, sdk_gphone64_x86_64, Android 15 / API 35`
- Maintainer/requester: `Van Geaux`
- Manual validation: `Not performed`
- Result key: `[x] Pass  [!] Fail  [-] Blocked / unavailable  [ ] Not tested`
- [x] Automated verification: the current full JVM, focused API 35 composition, lint, R8 build, APK path, and SHA-256 are recorded in the [Audiobookshelf integration guide](../providers/audiobookshelf/integration.md). No authenticated live-server or physical-device download validation has been performed.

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
- [ ] Selected media streams to app-private or portable storage with progress/cancellation/error handling and provider/profile/file identity. Preserve an existing completed copy after a failed or cancelled transfer. Local Books/offline reopening is unavailable in this integration.
- [ ] Local deletion removes only the selected Audiobookshelf download record/file and does not affect another profile/provider.

## 4. Progress and completion

- [ ] Progress read maps `GET /api/me/progress/{itemId}`; HTTP 404 is treated as no saved progress, not as a successful empty payload.
- [ ] Audiobook progress reads/writes use the exact media progress route; successful progress PATCH returns empty HTTP 200 and is not parsed as JSON.
- [-] Online EPUB/PDF reading and ebook locator progress are not available in the current adapter; the ebook byte/download route does not imply reader support.
- [ ] `READ` marks an audiobook finished via supported progress fields; `UNREAD` removes only the active progress record by progress-record ID. Other shared read statuses stay unavailable, and a live read-back confirms both transitions.
- [-] Local Books/offline reading and playback are not integrated for Audiobookshelf; do not infer offline support from a completed download.
- [ ] Online player/reader progress is read back from the server; logout, account switching, and offline operation do not leak or misattribute progress.

## 5. Automated/source checks (not manual validation)

- Audiobookshelf upstream server source is the contract authority; Dexxicon is only an integration example.
- JVM contract tests cover auth/API requests, catalog/detail parsing, progress behavior, selected audio/ebook routes, streaming download auth/recovery, and explicit HTTP failures.
- The provider currently opens audiobooks online; EPUB/PDF reader/progress and Local Books/offline open are not integrated, even though the download module can transfer media.
- Android composition instrumentation verifies the composed Audiobookshelf modules on API 35 (12 tests, 0 failures), including cancellation-safe session cleanup and profile-switch isolation.
- The full Android instrumentation suite has not been rerun after the account-scope correction; an earlier 359-test run timed out after 10 minutes at 42 tests, with activity, notification, and catalog UI test failures. The focused Audiobookshelf class passed separately.
- Final-tree full JVM, lint, R8 build, and timestamped APK/hash evidence is recorded in `docs/providers/audiobookshelf/integration.md`. Authenticated live-server and user-device validation remain pending.