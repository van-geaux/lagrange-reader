# Audiobookshelf integration

## Status

Audiobookshelf is integrated as a distinct provider, with its own credentials, API client, catalog/detail mapping, progress contract, and authenticated media requests. Automated contract and composition tests are source/build evidence only. No authenticated live Audiobookshelf server or user-device validation has been performed; see the [Audiobookshelf checklist](../../provider-checklists/audiobookshelf.md).

## Contract sources

Audiobookshelf's server repository is authoritative for this adapter. Dexxicon's integration guide is used only as an example of a client integration, not as the API contract. The implementation research was checked against Audiobookshelf server authentication, API router, library/library-item controllers, progress controller, and book/file models. Recheck those upstream sources when upgrading or changing routes.

## Server URL and probing

The configured base URL may include a reverse-proxy path prefix. Keep that prefix on all provider requests rather than moving the API behind a hard-coded root. Provider recognition calls `GET /status` and requires a successful response containing the Audiobookshelf app marker. A generic HTTP 401/403 is not sufficient to identify a server as Audiobookshelf.

## Authentication

- Login: root-level `POST /login`, JSON username/password, with `x-return-tokens: true` to request access and refresh tokens.
- Authenticated API routes use the `Authorization` header with bearer-token authentication.
- Refresh: root-level `POST /auth/refresh`, with `x-refresh-token: <refresh token>`; refresh does not require the expired access token and rotates the token pair.
- These auth routes are root-relative to the configured Audiobookshelf mount, while library, item, file, and progress routes are under `/api`.

Tokens are provider-session state, not profile-list metadata. Do not log or persist token values in ordinary profile fields.

## Library, catalog, and detail

- Libraries: `GET /api/libraries` returns a `libraries` collection. Podcast libraries are not book catalogs.
- Catalog: `GET /api/libraries/{libraryId}/items` uses zero-based `page` and an explicit `limit`; read rows from `results` and continue using the server's `total`/page metadata.
- Expanded item: `GET /api/items/{itemId}?expanded=1&include=progress`. Expanded book metadata is nested under `media.metadata`; do not assume the catalog summary has the same shape.
- Book file identity is distinct from the item identity. Audio files and ebook files expose library-file identity (including `ino`) and must not substitute the item ID for the file ID.

## Media and progress

- Audio playback bytes: `GET /api/items/{itemId}/file/{fileId}`.
- Ebook download bytes: `GET /api/items/{itemId}/ebook/{fileId?}`; the file ID is optional in Audiobookshelf's route.
- Media requests are authenticated. A public cover route does not imply that audio or ebook bytes are public.
- The adapter currently builds an online reader state only for audiobooks. The ebook endpoint and download mapping do not imply EPUB/PDF reader support: this integration does not yet open EPUB/PDF or restore local-only media.
- Progress read: `GET /api/me/progress/{itemId}`; no progress record may be represented by HTTP 404.
- Audiobook progress write: `PATCH /api/me/progress/{libraryItemId}/{episodeId?}` with playback position fields. A successful write returns an empty HTTP 200 response.
- Progress delete: `DELETE /api/me/progress/{progressRecordId}` uses the progress record's ID, not the item ID.

The API client must not parse a success body for the empty progress response. Online ebook progress is not available end-to-end because the EPUB/PDF reader path is not implemented. Audiobook progress uses the exact `READ`/`UNREAD` subset: `READ` writes completed progress (`isFinished=true`, `progress=1`, and current time equal to duration); `UNREAD` deletes the current progress record by its progress-record ID. Other statuses are explicitly unavailable. This is progress-backed status behavior, not a separate status endpoint.

## Capability boundaries

Only capabilities with a provider-owned module and verified contract coverage are advertised. Search, Home shelves, general Series/Author browsing, EPUB/PDF reader/progress, local books/offline reading or playback, reading sessions, annotations, bookmarks, achievements, statistics, and provider cache management remain unavailable. Audiobook read-status mutation is limited to the exact `READ`/`UNREAD` mapping described above; other statuses are unavailable. Unsupported calls must not report successful empty/no-op results or fall through to BookOrbit.

## Verification evidence

Focused Audiobookshelf JVM contract tests passed, the full JVM suite passed (2,004 tests, 0 failures), and the provider composition instrumentation class passed on `emulator-5554` (Android 15/API 35, three tests, 0 failures). `:app:lintDebug` and `:app:assemblePerfR8` succeeded; lint reported 365 warnings and 28 hints, with 32 baseline errors filtered. The timestamped R8 debug APK is `app/build/outputs/apk/debug/Lagrange-debug-202612171612.apk`. These are automated/source-build results only; authenticated live-server and user-device validation remain pending.