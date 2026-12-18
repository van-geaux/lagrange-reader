# Audiobookshelf integration

## Status

The user previously confirmed that Play on the selected downloaded M4B opens the full player on a Samsung SM-S931B (Android API 37) using diagnostic R8 build `Lagrange-debug-202612181125.apk` (SHA-256 `6c001bdbe6c16326e0b80ab449b7045797f622a6476025139be9524e365f7ae5`). Van Geaux has also confirmed Audiobookshelf online streaming, compact-player-first return-to-Browser behavior, and remote EPUB reading; build/device/server/item details for those confirmations were not supplied in the latest update. Remote EPUB passes focused instrumentation, but the user did not separately confirm the no-managed-download side effect. The separate downloaded-M4B detail-screen retest remains pending. See the [Audiobookshelf checklist](../../provider-checklists/audiobookshelf.md).

## Contract sources

Audiobookshelf's server repository is authoritative for this adapter. Dexxicon's integration guide is used only as an example of a client integration, not as the API contract. The implementation research was checked against Audiobookshelf server authentication, API router, library/library-item controllers, progress controller, and book/file models. Recheck those upstream sources when upgrading or changing routes.

## Server URL and probing

The configured base URL may include a reverse-proxy path prefix. Keep that prefix on all provider requests rather than moving the API behind a hard-coded root. Provider recognition calls `GET /status` and requires a successful response containing the Audiobookshelf app marker. A generic HTTP 401/403 is not sufficient to identify a server as Audiobookshelf.

## Authentication

- Login: root-level `POST /login`, JSON username/password, with `x-return-tokens: true` to request access and refresh tokens.
- Authenticated API routes use the `Authorization` header with bearer-token authentication.
- Refresh: root-level `POST /auth/refresh`, with `x-refresh-token: <refresh token>`; refresh does not require the expired access token and rotates the token pair.
- These auth routes are root-relative to the configured Audiobookshelf mount, while library, item, file, and progress routes are under `/api`.

Tokens are provider-session state, not profile-list metadata. Do not log or persist token values in ordinary profile fields. The authenticated `GET /api/me` response includes Audiobookshelf's stable `id`; the Android adapter reads only that identifier and derives the profile's account scope from it. Mutable usernames and email addresses are not account-scope fallbacks. A successful login is rejected if no stable ID is present. Session restoration probes `/api/me` only when an older profile has no account scope. Failure cleanup is bound to the profile that initiated the operation, remains safe when the coroutine is cancelled, and cannot clear a newly active profile's session or scope.

## Library, catalog, and detail

- Libraries: `GET /api/libraries` returns a `libraries` collection. Podcast libraries are not book catalogs.
- Catalog: `GET /api/libraries/{libraryId}/items` uses zero-based `page` and an explicit `limit`; read rows from `results` and continue using the server's `total`/page metadata.
- Expanded item: `GET /api/items/{itemId}?expanded=1&include=progress`. Expanded book metadata is nested under `media.metadata`; do not assume the catalog summary has the same shape.
- Book file identity is distinct from the item identity. Audio files and ebook files expose library-file identity (including `ino`) and must not substitute the item ID for the file ID. Audiobookshelf's top-level audio `format` can be a descriptive label (for example, `MPEG-4 Part 14`), not a stable playback token; derive the token from `metadata.ext`, then the filename extension, then `mimeType`. For `.m4b`, the mapped token is `m4b` and the Media3 MIME type is `audio/mp4`.

## Media and progress

- Audio playback bytes: `GET /api/items/{itemId}/file/{fileId}`.
- Ebook download bytes: `GET /api/items/{itemId}/ebook/{fileId?}`; the file ID is optional in Audiobookshelf's route. Before the shared download store schedules a transfer, the active profile must resolve its authenticated account scope from `/api/me`; if that scope is missing, the adapter fails locally without sending a media request.
- Media requests are authenticated. A public cover route does not imply that audio or ebook bytes are public.
- The reader adapter preserves the selected file's `fileId`, format, and media kind. Audiobookshelf audio (including M4B) builds an authenticated audio reader state for the existing Media3 playback opener. EPUB/PDF use the shared Readium readers: a non-empty local copy is preferred, while a remote EPUB URL uses Readium's authenticated HTTP client and the selected ebook endpoint when no local copy exists; PDFs remain local-file-only.
- Opening a remote EPUB does not enqueue or save a managed DownloadStore copy. It uses the selected ebook's authenticated remote route; users can still download explicitly for offline reading. Audiobookshelf Local Books browsing and offline audiobook playback remain unavailable.
- Progress read: `GET /api/me/progress/{itemId}`; no progress record may be represented by HTTP 404.
- Audiobook progress write: `PATCH /api/me/progress/{libraryItemId}/{episodeId?}` with playback position fields. A successful write returns an empty HTTP 200 response.
- Progress delete: `DELETE /api/me/progress/{progressRecordId}` uses the progress record's ID, not the item ID.

The API client must not parse a success body for the empty progress response. For EPUB/PDF, the reader can submit its serialized locator as `ebookLocation` and `ebookProgress` when available, but the adapter does not project server-saved ebook locator fields into `ReaderState`; server-backed EPUB/PDF locator restoration is not implemented. This is separate from opening a local or authenticated remote EPUB; app-owned reader-position persistence is scoped by publication identity. Live locator write/read-back remains unverified. Audiobook progress uses the exact `READ`/`UNREAD` subset: `READ` writes completed progress (`isFinished=true`, `progress=1`, and current time equal to duration); `UNREAD` deletes the current progress record by its progress-record ID. Other statuses are explicitly unavailable. This is progress-backed status behavior, not a separate status endpoint.

## Capability boundaries

Only capabilities with a provider-owned module and verified contract coverage are advertised. Search, Home shelves, general Series/Author browsing, Local Books browsing, offline audiobook playback, reading sessions, annotations, bookmarks, achievements, statistics, and provider cache management remain unavailable. Audio streaming uses the authenticated Audiobookshelf file route. EPUB can stream through the selected authenticated ebook route when no local copy exists; a usable local EPUB takes precedence. PDFs remain local-download-only. Neither path schedules download-on-open. Audiobook read-status mutation is limited to the exact `READ`/`UNREAD` mapping described above; other statuses are unavailable. Unsupported calls must not report successful empty/no-op results or fall through to BookOrbit.

## Verification evidence

Previous pre-remote-EPUB candidate (historical): the compact-player-first source tree passed `:app:testDebugUnitTest`, `:app:compileDebugAndroidTestKotlin`, `:app:lintDebug`, and `:app:assemblePerfR8` on 2026-12-18. That candidate was `app/build/outputs/apk/debug/Lagrange-debug-202612181215.apk` (SHA-256 `9481da6cfc0a02c563c4b709697872557c8834f66b88a89e538079baae60f172`, 16,391,772 bytes), copied to the main checkout with the same hash. It was not installed; its evidence does not validate the current remote EPUB changes.

Current remote-EPUB candidate: uncommitted changes on `feat/issue-530-audiobookshelf` at source HEAD `2409a976742295baf2d144764af8f73b73359f28`. `:app:testDebugUnitTest` passed 2,058 tests (0 failures/errors/skips); `:app:compileDebugKotlin`, `:app:compileDebugUnitTestKotlin`, and `:app:compileDebugAndroidTestKotlin` passed; `:app:lintDebug` passed with 365 warnings, 30 hints, and 32 baseline-filtered errors; `:app:assemblePerfR8` passed and generated a non-empty 150,027,831-byte R8 mapping. The fresh handoff APK is `app/build/outputs/apk/debug/Lagrange-debug-202612181434.apk` (16,408,156 bytes, SHA-256 `b302d5714105e9fcff82de3ba9eff4066263cd9ac7089bec9d5bc3cfaf1898f0`), copied to `/projects/bookorbit-android/app/build/outputs/apk/debug/Lagrange-debug-202612181434.apk` with the same size and hash.

Three focused Android instrumentation methods passed on `emulator-5556` (Android API 35): authenticated remote EPUB opens the selected Audiobookshelf file through Readium, remote EPUB intent carries its URL without fabricating a local file, and selected-file composition preserves reader kind and identity. The full Android instrumentation suite was not run. A separate range-`ResourceAsset` assertion previously failed and has not been baseline-compared, so it is not attributed to this change. Van Geaux subsequently confirmed remote EPUB reading works, but the build/server/device/item were not specified in the confirmation. Source/tests establish that remote open does not enqueue a managed download, though that side effect is not separately user-verified. The downloaded-M4B detail-screen retest remains pending.
