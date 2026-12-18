# Audiobookshelf integration

## Status

Audiobookshelf is integrated as a distinct provider, with its own credentials, API client, catalog/detail mapping, progress contract, and authenticated media requests. The user confirmed that Play on the selected downloaded M4B opens the full player on a Samsung SM-S931B (Android API 37) using the diagnostic R8 build `Lagrange-debug-202612181125.apk` (SHA-256 `6c001bdbe6c16326e0b80ab449b7045797f622a6476025139be9524e365f7ae5`). That confirms the selected-file-to-player handoff on that build; the newly approved compact-player-first return-to-Browser behavior, offline/local Audiobookshelf playback (unavailable in the current provider capability set), and server-side progress round-trips remain unverified. See the [Audiobookshelf checklist](../../provider-checklists/audiobookshelf.md).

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
- The reader adapter preserves the selected file's `fileId`, format, and media kind. Audiobookshelf audio (including M4B) builds an authenticated audio reader state for the existing Media3 playback opener. EPUB/PDF open through the shared Readium readers only when the selected file already has a non-empty local copy.
- Opening EPUB/PDF does not trigger a download or stream ebook bytes remotely. Audiobookshelf Local Books browsing and offline audiobook playback remain unavailable.
- Progress read: `GET /api/me/progress/{itemId}`; no progress record may be represented by HTTP 404.
- Audiobook progress write: `PATCH /api/me/progress/{libraryItemId}/{episodeId?}` with playback position fields. A successful write returns an empty HTTP 200 response.
- Progress delete: `DELETE /api/me/progress/{progressRecordId}` uses the progress record's ID, not the item ID.

The API client must not parse a success body for the empty progress response. For EPUB/PDF, the reader can submit its serialized locator as `ebookLocation` and `ebookProgress` when available, but the adapter does not project server-saved ebook locator fields into `ReaderState`; server-backed EPUB/PDF locator restoration is not implemented. This is separate from opening an already-downloaded local file, and live locator write/read-back remains unverified. Audiobook progress uses the exact `READ`/`UNREAD` subset: `READ` writes completed progress (`isFinished=true`, `progress=1`, and current time equal to duration); `UNREAD` deletes the current progress record by its progress-record ID. Other statuses are explicitly unavailable. This is progress-backed status behavior, not a separate status endpoint.

## Capability boundaries

Only capabilities with a provider-owned module and verified contract coverage are advertised. Search, Home shelves, general Series/Author browsing, Local Books browsing, offline audiobook playback, reading sessions, annotations, bookmarks, achievements, statistics, and provider cache management remain unavailable. Audio streaming uses the authenticated Audiobookshelf file route. EPUB/PDF reading requires an already-downloaded local file; remote ebook streaming and download-on-open are not provided. Audiobook read-status mutation is limited to the exact `READ`/`UNREAD` mapping described above; other statuses are unavailable. Unsupported calls must not report successful empty/no-op results or fall through to BookOrbit.

## Verification evidence

The final compact-player-first source tree passed `:app:testDebugUnitTest`, `:app:compileDebugAndroidTestKotlin`, `:app:lintDebug`, and `:app:assemblePerfR8` on 2026-12-18. Lint reported 365 warnings and 28 hints, with 32 baseline errors filtered. The final R8 handoff APK is `app/build/outputs/apk/debug/Lagrange-debug-202612181215.apk` (SHA-256 `9481da6cfc0a02c563c4b709697872557c8834f66b88a89e538079baae60f172`, 16,391,772 bytes); it was copied to the main checkout at `/projects/bookorbit-android/app/build/outputs/apk/debug/Lagrange-debug-202612181215.apk` with an identical hash. This final candidate has not been installed because the physical device was not reachable, so compact-player-first behavior and audible streaming remain unverified. The user previously confirmed that Play opened the full player on Samsung SM-S931B (Android API 37) using `Lagrange-debug-202612181125.apk`; that confirms selected-file-to-player handoff on the earlier diagnostic build, not the final presentation or actual audible playback.

The 14-test Audiobookshelf composition instrumentation class passed earlier on `emulator-5554` (Android 15/API 35), before the final coordinator/player-presentation changes. Its final rerun did not execute tests: Gradle UTP failed installing `app-debug.apk` (`Cannot install split APKs with API level < 21`), and the connected-test result XML records 0 tests. Offline Audiobookshelf audiobook playback remains unavailable; this flow uses the authenticated streaming route. No authenticated live progress read-back or post-fix device download validation is claimed.
