# Audiobookshelf provider checklist

## Validation record

- Provider type: `Audiobookshelf`
- Server URL/account/catalog: `Live Audiobookshelf profile used by the user; server label/account not recorded`
- App build/APK: `app/build/outputs/apk/debug/Lagrange-debug-202612181434.apk` (R8 candidate; SHA-256 `b302d5714105e9fcff82de3ba9eff4066263cd9ac7089bec9d5bc3cfaf1898f0`; copied to the main checkout with matching hash. The user confirmed remote EPUB works but did not identify the tested build.)
- Device: `Samsung SM-S931B, Android API 37 (prior selected-M4B player-open check; remote-EPUB confirmation device not specified)`
- Maintainer/requester: `Van Geaux`
- Manual validation: `2026-12-18: user confirmed selected M4B Play opens the full player on Samsung SM-S931B (Android API 37) using Lagrange-debug-202612181125.apk. The user later confirmed Audiobookshelf online streaming, compact-player-first return-to-Browser behavior, and remote EPUB reading; exact build/device/server/item details for those latter confirmations were not supplied. On 2026-12-19, the user confirmed the reported previous/next navigation from a non-first series book works with Lagrange-debug-202612191912.apk on Samsung SM-S931B (Android API 37); exact server label/item was not recorded. The downloaded-M4B detail-screen retest remains pending.`
- Result key: `[x] Pass  [!] Fail  [-] Blocked / unavailable  [ ] Not tested`
- [x] Automated verification: current remote EPUB source/reader tests, API 35 composition coverage, and the final build/hash evidence are recorded in the [Audiobookshelf integration guide](../providers/audiobookshelf/integration.md). User confirms remote EPUB works; the exact tested build/server/device are not recorded. Live progress round-trips and physical-device download validation remain unverified; the remote-open no-managed-download side effect is not separately recorded as a device observation.

Do not mark an item passed from source inspection, compilation, or a MockWebServer test alone. Record the exact build, server label, device, media kind, and observed result when manually validating.

## 1. Server setup and authentication

- [ ] Audiobookshelf is selectable as a distinct provider and remains distinct after profile restoration/provider switching.
- [ ] `GET /status` accepts only a successful Audiobookshelf-marked response; an unrelated server or generic 401/403 is rejected.
- [ ] Login sends root-level `POST /login` with username/password and `x-return-tokens: true`; reverse-proxy path prefixes are preserved.
- [ ] Valid credentials establish the profile's Audiobookshelf session and authenticated account scope from the stable `id` returned by `GET /api/me`; mutable username/email fields must not be used as identity fallbacks. Invalid credentials or identity-probe failures do not reuse another provider's session or expose credentials in logs/profile fields.
- [ ] Expired access-token recovery calls root-level `POST /auth/refresh` with the refresh token, rotates both tokens, and retries the failed API call once.
- [ ] Logout, process restart, provider switching, and multiple profiles preserve session isolation. Tokens do not appear in ordinary profile metadata.
- [ ] The SSO action appears only when a successful `GET /status` reports `openid` in `authMethods`; username/password sign-in stays available when OIDC is absent or disabled.
- [ ] With OIDC enabled and `com.vangeaux.lagrange://oauth` allow-listed, complete the in-app flow and confirm exact callback/state validation, PKCE S256 exchange, required session-cookie forwarding, and authenticated `/api/me` account verification.
- [ ] Switch profiles during an outstanding SSO transaction and confirm the callback is rejected without installing or clearing tokens for the other profile.
- [ ] When the mobile redirect URI is not allow-listed, the SSO error identifies the exact URI and Audiobookshelf settings location; password sign-in remains usable.

## 2. Libraries, catalog, and detail

- [ ] `GET /api/libraries` lists accessible non-podcast book libraries and library selection is profile/server scoped; `settings.coverAspectRatio` (`1` square, `0` portrait) controls the cover ratio propagated to books.
- [ ] Catalog paging uses `GET /api/libraries/{libraryId}/items`, zero-based pages, explicit limits, and `results`/`total` metadata; load-more, empty, error, and refresh states behave correctly.
- [ ] Item detail uses `GET /api/items/{itemId}?expanded=1&include=progress` and maps nested `media.metadata`, authors, series, cover, and file identities without confusing item IDs with file IDs.
- [ ] A mixed audiobook/ebook item defaults to the audiobook; explicit file selection still opens the selected ebook or audio file.
- [ ] Reusing the same series ID in another library reloads that library's ordered members rather than reusing stale series state.
- [x] From a book with series metadata, open its library-scoped Series detail and use previous/next from a non-first book; Van Geaux confirmed the reported navigation works on 2026-12-19 with `Lagrange-debug-202612191912.apk` on Samsung SM-S931B (Android API 37). Exact server label/item were not recorded. First/last UI boundary behavior remains covered by automated instrumentation, not separately user-reported.
- [ ] Provider switching does not show stale catalog/detail data from BookOrbit or a different Audiobookshelf profile.
- [ ] Home Currently Reading uses authenticated server in-progress membership across accessible libraries, preserves newest-first order, and filters to the selected library in Recommended; verify live account data on-device. The endpoint is bounded to its default 25 items.
- [ ] Search, the top-level Series/Author catalogs, status mutations other than `READ`/`UNREAD`, sessions, annotations, bookmarks, achievements, statistics, and provider-cache controls are hidden or explicitly unavailable. Home currently has only the server-backed Currently Reading section; other shelves retain existing shared fallback sources and are not claimed as Audiobookshelf-owned.

## 3. Media, downloads, and offline files

- [x] User confirmed Audiobookshelf online audio streaming. This confirms the online playback path only; the separate downloaded-M4B detail-screen retest remains pending.
- [ ] The audio stream request uses the selected file via `GET /api/items/{itemId}/file/{fileId}` with bearer auth and preserves the configured proxy prefix. The request contract has automated coverage; the exact live request details were not captured.
- [ ] Ebook downloads use the selected ebook route and its exact file identity; a selected file never silently falls back to a different attachment. The active profile must resolve an authenticated account scope before a media request is sent.
- [ ] 401/403 on media routes enter the provider's established session-recovery flow; a public cover response is not used to infer public media access.
- [ ] Selected media streams/downloads through the authenticated provider module with progress/cancellation/error handling and provider/profile/file identity; failed or cancelled replacement leaves an existing completed copy usable. Local Books browsing and offline Audiobookshelf audio playback are unavailable. A usable local EPUB is preferred; when none exists, an online EPUB opens via authenticated Readium without enqueuing a managed download. PDFs remain local-only.
- [ ] Local deletion removes only the selected Audiobookshelf download record/file and does not affect another profile/provider.

## 4. Progress and completion

- [ ] Progress read maps `GET /api/me/progress/{itemId}`; HTTP 404 is treated as no saved progress, not as a successful empty payload.
- [ ] Audiobook progress reads/writes use the exact media progress route; successful progress PATCH returns empty HTTP 200 and is not parsed as JSON.
- [ ] EPUB/PDF source selection prefers a usable local EPUB and otherwise opens online EPUB through the selected authenticated ebook route; PDFs remain local-only. Opening remotely does not schedule a managed download according to source/tests. Live manual details are recorded below.
- [x] User confirmed that Audiobookshelf remote EPUB reading works. The exact build, server, device, and item were not specified in the latest confirmation.
- [ ] Separately verify on-device that remote EPUB opening creates no managed download entry/file.
- [ ] `READ` marks an audiobook finished via supported progress fields; `UNREAD` removes only the active progress record by progress-record ID. Other shared read statuses stay unavailable, and a live read-back confirms both transitions.
- [ ] Live server read-back verifies audiobook player progress and `READ`/`UNREAD`.
- [-] Server-saved EPUB/PDF locator restoration is not implemented; this is separate from local app-owned reader-position persistence.
- [ ] Logout, account switching, and offline operation do not leak or misattribute progress.

## 5. Automated/source checks (not manual validation)

- Audiobookshelf upstream server source is the contract authority; Dexxicon is only an integration example.
- Audiobookshelf OIDC JVM tests cover status capability gating, PKCE/mobile redirect construction, required cookie capture/forwarding, token response parsing, rejected redirect guidance, exact callback/state validation, and redacted transaction/callback diagnostics. They are not live identity-provider or device validation.
- JVM contract tests cover auth/API requests, catalog/detail parsing, progress behavior, selected audio/ebook routes, streaming download auth/recovery, explicit HTTP failures, and authenticated `/api/me/items-in-progress` route/query/response parsing. Mapper/Home/coordinator tests verify book-only membership, library identity, newest-first timestamps, duplicate handling, selected-library scoping, and refresh of a partial Currently Reading shelf after a status update. These are controlled tests, not live-server validation.
- The provider preserves selected media kind, format, and file identity in reader state: Audiobookshelf audio uses authenticated playback, remote EPUB opens through authenticated Readium when no local copy exists, and PDFs remain local-only. Opening remote EPUB does not schedule download-on-open. Local Books browsing and offline audiobook playback remain unavailable.
- The 14-test Audiobookshelf composition instrumentation class passed earlier in this follow-up on `emulator-5554` (Android 15/API 35), before the current coordinator player-presentation changes. Its final rerun did not execute any tests: Gradle UTP failed while installing `app-debug.apk` with `Cannot install split APKs with API level < 21` (result XML: 0 tests). This is a test-installation blocker, not evidence of an assertion failure.
- The full Android instrumentation suite was not run for this follow-up. A separate earlier 359-test invocation timed out after 10 minutes at 42 tests, with activity, notification, and catalog UI test failures; that older run is not evidence about this final tree.
- Final-tree full JVM, lint, R8 build, and timestamped APK/hash evidence is recorded in `docs/providers/audiobookshelf/integration.md`. User-confirmed online streaming, compact-player-first behavior, and remote EPUB reading are recorded above; the downloaded-M4B detail-screen retest remains pending. The no-managed-download side effect, authenticated live progress read-back, and physical-device download result remain unverified.
