# BookOrbit API Contract

This document records the BookOrbit API contract currently used by the Android client.

## Android packaging contract

The PDFium native dependency is JitPack `com.github.marain87:PdfiumAndroid:1.9.8`. Distributed APKs are `arm64-v8a`-only and must pass both ZIP alignment (`zipalign -P 16`) and native ELF alignment (`p_align=0x4000`) checks for Android 16 KB page-size compatibility. This packaging contract is independent of connected UI/instrumentation validation.

## Authentication

### Login

Endpoint:

```text
POST /api/v1/auth/login
```

Request body:

```json
{
  "username": "string",
  "password": "string"
}
```

Server behavior:

- Returns `200 OK`
- Returns JSON with `accessToken` and `user`
- Sets `access_token` cookie on `/api`
- Sets `refresh_token` cookie on `/api/v1/auth`

The Android client persists `accessToken` for the configured server and sends it as a Bearer credential on authenticated API and media requests, while retaining the shared cookie jar for cookie-based and refresh-capable server flows.

When an authenticated request receives `401` or `403`, the client closes that response, attempts `POST /api/v1/auth/refresh` with the current bearer/cookie credentials, then falls back to `POST /api/v1/auth/token/renew` when the first path is not available. It stores a returned `accessToken` when present and retries the original request once. Concurrent expired requests share the refresh lock and reuse a token refreshed by the first request. These renewal paths are client fallbacks pending confirmation against the target deployment; physical-device testing must record the actual server contract if both are unavailable.

### Current user

Endpoint:

```text
GET /api/v1/auth/me
```

Used to confirm authenticated session state after login.
The app also uses this endpoint during bootstrap and login polling instead of inferring auth state from library loading.

The Android login screen retains native username/password credentials, uses the generic server WebView fallback, and supports explicit BookOrbit OIDC provider discovery and callback exchange through a WebView. Native custom-scheme callback handling and AppAuth are not implemented. The authentication contracts are recorded in [OIDC / SSO Authentication](./oidc-authentication.md).

### OIDC / SSO discovery and callback

Verified public endpoints:

```text
GET  /api/v1/app-settings/oidc/providers/public
POST /api/v1/auth/oidc/{slug}/state
POST /api/v1/auth/oidc/callback
```

The callback request contains `code`, `codeVerifier`, `redirectUri`, `nonce`, and `state`. A successful login returns the normal BookOrbit access-token/user response and sets the normal access and refresh cookies, so the client can reuse its existing authenticated-request, refresh, `/auth/me`, and pending-destination recovery paths.

The explicit client uses the provider's configured scopes (falling back to `openid profile email`), generates PKCE S256 and nonce values, validates the exact server HTTPS callback `${APP_URL}/oauth2-callback` and server-issued state, then posts the callback fields above. Native AppAuth is separate and requires the deployed server's exact native redirect configuration and provider registration.

### App Attest compatibility

BookOrbit [v3.8.0](https://github.com/bookorbit/bookorbit/releases/tag/v3.8.0) (released 2026-11-11) applies App Attest to selected first-party mobile routes. Commit [`2ddae7c`](https://github.com/bookorbit/bookorbit/commit/2ddae7c385c3e1a819f5a54db0d938c713c66f3d) removes the App Attest guard from `GET`, `POST`, and `DELETE /api/v1/books/files/{fileId}/progress`, while retaining normal authenticated-user access. The release adds Android Key Attestation for routes that remain guarded ([`5e4b4b6`](https://github.com/bookorbit/bookorbit/commit/5e4b4b6d0abbc40e0c194a37706eb1a2d0b74f0e)); see the [release's guarded-route inventory](https://github.com/bookorbit/bookorbit/blob/v3.8.0/server/test/app-attest-enforcement.e2e-spec.ts#L19-L79) and [Android attestation policy](https://github.com/bookorbit/bookorbit/blob/v3.8.0/server/src/modules/app-attest/app-attest.policy.ts).

Lagrange does not implement App Attest or Android Key Attestation. BookOrbit's current production Android attestation policy accepts the official `app.bookorbit.reader` package and its listed signing-certificate digests, not Lagrange's `com.vangeaux.lagrange` application ID. Comparing BookOrbit v3.8.0's guarded-route inventory with Lagrange's current BookOrbit requests found no direct overlap: the per-file progress routes are exempt, and other Lagrange-used routes are not in that guarded set. This is a source-based compatibility assessment, not a live-server test. Reassess if BookOrbit changes its guarded routes or third-party attestation policy.

## Libraries

### List libraries

Endpoint:

```text
GET /api/v1/libraries
```

Unauthenticated behavior:

- Returns `401 Unauthorized`

Authenticated behavior:

- Returns an array of library objects
- The client uses `id`, `name`, and `coverAspectRatio` (`1/1` for square, `2/3` for portrait; absent or unknown values default to portrait). Dashboard books inherit the setting from their `libraryId`.

### Query library books

Endpoint:

```text
POST /api/v1/libraries/{id}/books
```

Current client request body for the first page:

```json
{
  "sort": [],
  "pagination": { "page": 0, "size": 100 }
}
```

Subsequent pages use the same body with an incremented `pagination.page` value. For a reported catalog of at least four pages, the client requests remaining pages in ordered batches with at most four concurrent calls, then validates the merged count and retries once if the catalog changed during traversal.

When Library Browse filters are applied, the client adds BookOrbit's standard filter group and sort fields while keeping the same pagination contract. For example:

```json
{
  "filter": {
    "type": "group",
    "join": "AND",
    "rules": [
      { "type": "rule", "field": "title", "operator": "contains", "value": "Dune" },
      { "type": "rule", "field": "author", "operator": "includesAny", "value": ["Frank Herbert"] },
      { "type": "rule", "field": "genre", "operator": "includesAny", "value": ["Science Fiction"] },
      { "type": "rule", "field": "readProgress", "operator": "isInProgress" },
      { "type": "rule", "field": "format", "operator": "includesAny", "value": ["epub"] }
    ]
  },
  "sort": [{ "field": "lastReadAt", "dir": "desc" }],
  "pagination": { "page": 0, "size": 100 }
}
```

The Android filter sheet exposes title/author/series matching, unread/in-progress/finished progress, common formats, and the server sort fields most useful on a phone. BookOrbit's current source defines book relation rules as the singular `genre` or `author` field with operator `includesAny` and an array value. The client now follows that exact shape; the previous genre-chip request incorrectly used `genres`, `contains`, and a scalar value. Tapping a book-detail genre bypasses the local summary-only filter and opens a fully paginated server-filtered Books list scoped to the selected library. Local books use the standard controls against cached `BookSummary` metadata instead of sending a request; tags remain informational because the documented contract has no verified tag filter and tag chips are non-clickable. A real-repository MockWebServer regression asserts the exact genre payload and result parsing; target-server compatibility and result scope remain pending device validation.

Current response shape:

```json
{
  "items": [
    {
      "id": 15662,
      "title": "Book title",
      "authors": ["Author"],
      "files": [
        {
          "id": 15663,
          "format": "epub",
          "role": "primary"
        }
      ],
      "readingProgress": null
    }
  ],
  "total": 5012,
  "seriesCount": 321,
  "page": 0,
  "size": 100
}
```

Important notes:

- The client should use `files[].role == "primary"` when selecting a file.
- If no file is marked `primary`, the client now ranks supported reading/listening formats ahead of unknown attachments.
- `authors` is an array, not a scalar string.
- `readingProgress` is the progress object for ebook progress display.
- The Android client also tolerantly maps optional series identity/order, read state, and created/updated/last-read timestamps when present. These fields drive native Home shelves but are not assumed to exist on every server payload.
- A registered file or book may expose availability as `missing` through a boolean or one of the status/state/availability fields. The Android client treats that as server availability metadata, keeps the server-returned book visible, and does not treat it as a reading status.
- Cover metadata may arrive as `hasCover`, `coverUrl`, `cover.path`, or `coverImage.path`; when a cover is indicated without a direct URL, the client falls back to `/api/v1/books/{id}/cover`.
- Library responses may include `seriesCount` (or an equivalent `totalSeries`/`seriesTotal` field); the Android client uses it for the full Browse header while book pages are loaded incrementally.
- Series catalog `coverBookIds` identifies representative book thumbnails. The client uses the representative book's library cover aspect where the book is available; for other series images it uses the aspect only when known matching books agree, otherwise retaining the portrait default.

### Book detail files

`GET /api/v1/books/{bookId}` returns every attached file in `files[]`, not only the server-primary file. The detail payload may provide the book's grouping directory as `folderPath`; file entries may provide `absolutePath` in addition to `id`, `format`, `role`, `filename`, `sizeBytes`, `durationSeconds`, and update metadata. The Android client retains the primary file as the normal `BookSummary` and exposes supported alternate media through the Book Detail `Available file` control and bottom-sheet picker. Each option retains its file metadata and file-specific `fileId`; the selected file ID is preferred during detail hydration so selecting an audiobook such as M4B does not fall back to the primary EPUB. Multipart audio options use the detail-level folder identity for one grouped picker row, with file-level path data as a compatibility fallback; child file IDs remain separate for download and playback.

#### Available-file grouping contract

The selectable-file grouping contract uses the BookOrbit grouping path plus media kind as the base identity. Exact audio format is part of the identity, separating MP3, M4A, M4B, FLAC, Opus, and other formats even when their server grouping path matches. EPUB and PDF units use normalized filename-stem identity where upstream does; the upstream release-plan evidence for this behavior is reflected by the release-stem normalization regression. Comics and unknown files remain scoped to their physical file. Mixed EPUB/PDF/comic/audio formats therefore cannot appear as one selectable group. If same-format files have identical server metadata, they remain one group because this API exposes no stable discriminator to separate them; that is the remaining ambiguity limitation.

For audiobook downloads, the Android client treats the detail `files[]` response as the complete authoritative set for the selected BookOrbit book. It downloads every supported audio entry with a nonblank file ID, in the returned server order, using one per-file `/api/v1/books/files/{fileId}/download` operation. Supplement entries such as `metadata.json`, duplicate IDs, and files belonging to another book are excluded. The server-primary file identifies the default selection but does not limit the download to one file.

The picker includes supported EPUB/KEPUB, PDF, comic, and audio formats. Labels show format, filename, size, and `Primary`/`Alternate` role. If those visible fields are identical, a short suffix of the stable file ID is appended for differentiation. Unknown attachments such as JSON remain outside the selectable reader/media options. Existing `Other versions` navigation continues to refer only to separate same-series, same-index book records.

### Global book search

Endpoint:

```text
POST /api/v1/books/query
```

The Android client sends `q`, an empty `sort` list, and pagination capped at 100 results. Search results retain their returned `libraryId` so details and reading actions target the correct library.

### EPUB bookmarks

Bookmarks are authenticated, online-only BookOrbit records for an EPUB book/file. The Android client does not queue bookmark mutations or restore them from an offline cache; list, create, update, and delete operations require the active BookOrbit session and a reachable server.

List bookmarks for the selected reader file:

```text
GET /api/v1/books/{bookId}/bookmarks?readerFileId={readerFileId}
```

Create a bookmark at the current EPUB location:

```text
POST /api/v1/books/{bookId}/bookmarks
```

```json
{
  "cfi": "epubcfi(/6/2!/4/2/1:0)",
  "bookFileId": 15663,
  "title": "Chapter 1"
}
```

Update the title and/or note:

```text
PATCH /api/v1/books/{bookId}/bookmarks/{bookmarkId}
```

```json
{
  "title": "Renamed bookmark",
  "note": "Optional note, or null to clear it"
}
```

Delete a bookmark:

```text
DELETE /api/v1/books/{bookId}/bookmarks/{bookmarkId}
```

The client accepts a list response as an array or under `data`, `items`, `bookmarks`, or `results`. Each bookmark contains `id`, `bookId`, `cfi`, `title`, and optional `note`, `createdAt`, and `updatedAt` fields. Create requests require a complete EPUB CFI of 1–2,000 characters, a positive numeric `bookFileId`, and a nonblank title of at most 500 characters. Update titles use the same 500-character limit; notes may be cleared with JSON `null` and are limited to 4,000 characters. The server prevents duplicate live bookmarks at the same CFI; creating at an existing or previously deleted location may reuse or restore that record. Delete is a soft delete.

Bookmarks are a separate EPUB-reader capability, not part of the annotation contract. BookOrbit supplies server-backed CFI bookmarks; Kavita supplies a separate PToC text-bookmark contract with page/structural-selector mapping and no title/note editing. Komga reports EPUB bookmarks unavailable.

### Global annotations hub

Endpoint:

```text
GET /api/v1/annotations
```

The endpoint is authenticated and scoped to the current user across accessible books and libraries. The current Android client consumes the paginated response for the global Annotations destination.

Defaults and limits:

- `status=active`
- `page=1`
- `pageSize=25`, maximum `100`
- newest-first ordering by `createdAt`

Supported hub filters include `bookId`, `search`, `chapter`, `colors`, `styles`, `origins`, `dateFrom`, `dateTo`, `hasNote`, `status`, `sortBy`, and `sortDir`. The response contains `items`, `total`, `page`, `pageSize`, and `stats`.

`search` searches annotation text and note text only. It must not be treated as full-text search over the loaded EPUB, KEPUB, or PDF publication. Annotation items may include `cfi`, `jumpFileId`, `jumpFileFormat`, and `pageno`; the Android client preserves those fields for reader navigation. The Android client implements EPUB annotation creation, note/style updates, deletion, and durable offline mutation replay. Restore, conflict-safe hydration, PDF/comic creation, and publication full-text search remain pending.

### Smart Scopes under Series

The Android client discovers available Smart Scopes with:

```text
GET /api/v1/smart-scopes
```

The current discovery response is a top-level JSON array of Smart Scope objects, rather than an object wrapper. The Android client remains tolerant of wrapped compatibility shapes when present. A successful discovery payload is cached per configured server for best-effort offline reuse.

After a scope is selected, it fetches the scope's books in pages from:

```text
POST /api/v1/smart-scopes/:id/books/query
Content-Type: application/json

{"sort":[],"pagination":{"page":0,"size":100}}
```

The query endpoint returns the same paginated book response as the older GET endpoint. Lagrange uses this POST query route; it does not use the separate GET route, which BookOrbit v3.8.0 lists among App Attest-guarded routes. See [App Attest compatibility](#app-attest-compatibility) for the current server/client boundary. The client follows the paginated book response, groups the returned books by their Series identity, and derives the Series catalog locally. No authoritative Series-aware Smart Scope endpoint was verified, so the Android client does not claim that the server supplies a Series catalog for a scope. Each successful scoped-books page is cached separately per configured server, Smart Scope ID, and page. Offline catalog and Series-detail views can reconstruct their content from the cached scoped book pages; cached content is best-effort and refreshes when online. A non-authentication request failure can fall back to the relevant cached response. Authentication failures remain errors.

### Series catalog filters

Endpoint:

```text
GET /api/v1/series?q=&page=0&size=100&sort=name&order=asc
```

- The Series filter sheet uses BookOrbit's `completionStatus`, `author`, `libraryId`, `genre`, `sort`, and `order` query parameters. A Series-detail genre chip opens a fully paginated catalog with `genre=<value>`. Completion values are `not_started`, `in_progress`, and `complete`; catalog sort values are `name`, `bookCount`, `lastAddedAt`, and `readProgress`. Home no longer requests the complete Series catalog for a `Recently added series` preview.

### Book cover

Endpoint:

```text
GET /api/v1/books/{id}/cover
```

Cover requests use the same authenticated cookie-aware HTTP client as the rest of the API and are cached in memory for the active app process.

### Book detail

Endpoint:

```text
GET /api/v1/books/{id}
```

The native detail screen maps the returned title, subtitle, authors, narrators, description, publisher, publication date/year, language, page count, ISBN-10, ISBN-13, genres, tags, library name, series identity/order, file metadata, and the authenticated user's personal rating. Personal ratings are kept separate from public/provider metadata ratings. The parser prefers a non-null BookOrbit `ratingExact` value, then falls back to `userRating` or the legacy integer `rating` field when it is missing or null. It accepts values from 0.5 through 5 in half-star increments. Invalid or unsupported values are ignored. The detail cache stores the exact value and still reads existing whole-star cache entries.

The Android editor shows one horizontal, tappable five-star set. Tapping the star set opens a dialog; taps there cycle the provider-supported values for the selected star. BookOrbit cycles half-star, full-star, then clear, and the request is sent when the user confirms Done. When personal ratings are available, the dialog includes a flat CAWPILE text action, not a pill button; it opens a separate seven-score editor with compact category dropdowns. Its back arrow returns to the star dialog and preserves the unsaved star draft. Each dropdown includes a `0` option that unsets only that category; zero is not sent to BookOrbit because every saved score must be 1–10. The editor always shows Clear, disabled when no saved CAWPILE record exists, and confirms before deleting a saved record. When only CAWPILE is available, the client keeps a flat entry point and the sheet back arrow returns to Book Detail. CAWPILE is shown only when the server advertises it and the authenticated account enables `settings.cawpileRatings`. CAWPILE is not another star scale. The editor retains CAWPILE when a personal star rating is changed; only its explicit clear action deletes those scores. Public/community metadata ratings are never treated as the signed-in user's rating.

The Metadata sources row renders one link per `providerIds` entry. The Android client now links all 14 of BookOrbit's provider keys (`google`, `goodreads`, `amazon`, `hardcover`, `openLibrary`, `itunes`, `audible`, `librofm`, `kobo`, `lubimyczytac`, `ranobedb`, opening `https://ranobedb.org/book/{bookId}`; `audnexus`, opening `https://api.audnex.us/books/{bookId}`; `comicvine`, opening `https://comicvine.gamespot.com/issue/{bookId}/`; and `aladin`, opening `https://www.aladin.co.kr/shop/wproduct.aspx?ItemId={bookId}`). Audnexus opens a provider API endpoint rather than a human-facing page.

### Personal rating

Authenticated endpoint:

```text
PATCH /api/v1/books/{id}/personal-rating
```

Set a personal rating with a numeric `rating` from 0.5 through 5 in half-star increments, or send null to clear it:

```json
{"rating": 4.5}
```

```json
{"rating": null}
```

After a successful write, the client re-fetches `GET /api/v1/books/{id}` and uses that response as authoritative. If the returned exact rating differs from the requested value or null, the client treats the write as rejected, including the server's metadata-locked behavior, and rolls back the optimistic UI state. If the personal-rating route returns HTTP 404, whole-star writes and clears fall back to the legacy bulk-set route; half-star values never fall back or round. Other failures are not retried against a second mutation route. HTTP failures surfaced by the rating editor include the response status so a server-side denial can be distinguished from a missing route.

### CAWPILE

Availability requires both `cawpile-ratings` in `GET /api/v1/app-info`'s `features` array and `settings.cawpileRatings: true` from `GET /api/v1/auth/me`. `cawpile-half-stars` controls whether the server's derived star rating is rounded to half-star steps; without it, the client displays the server's legacy banded conversion.

Save with `PUT /api/v1/books/{id}/cawpile` and a `variant` of `fiction` or `nonfiction`, plus all seven whole-number score fields (`c`, `a`, `w`, `p`, `i`, `l`, `e`) in the inclusive range 1–10. The client re-fetches book detail and requires the returned complete CAWPILE record to match. Clear with `DELETE /api/v1/books/{id}/cawpile`; the client verifies that scores are absent and retains the personal star value.


### Series detail

Endpoint:

```text
GET /api/v1/series/{seriesId}/books?page=0&size=100&sort=seriesIndex&order=asc
```

The response contains `items` plus `seriesInfo`. BookOrbit limits `size` to 100, so the client requests and merges additional pages until `seriesInfo.bookCount` is reached. It maps the complete ordered book list, series name, book/read counts, authors, and possible index gaps, then loads the first book detail for synopsis and genre/tag context.

### Achievements

Authenticated endpoint:

```text
GET /api/v1/achievements
```

The contract is verified against the official current BookOrbit source. The response's `iconName` uses BookOrbit's official achievement icon vocabulary; the Android UI maps those values to semantic Material equivalents instead of displaying raw icon names. The client preserves server-censored secret fields, shows award dates for earned achievements, and shows locked current/threshold progress only when both values are provided. HTTP 404 is treated as an older server without Achievements support; other failures remain retryable.

Achievement names, descriptions, category labels, and secret-achievement copy are server-owned text. The client requests them with an `Accept-Language` header that reflects the app interface language; BookOrbit resolves it against its own translation catalogs. If the server catalog has no translation for that language (or the server predates this support), the response falls back to the server's default text and the surrounding Android UI remains localized.

## Files

### Stream a file

Endpoint:

```text
GET /api/v1/books/files/{fileId}/serve
```

Notes:

- Supports byte ranges.
- Intended for direct reading or listening without local download.

### Download a file

Endpoint:

```text
GET /api/v1/books/files/{fileId}/download
```

Notes:

- Requires download permission.
- Used by the app for offline local storage.
- The client streams the response and reports per-file byte progress to `BrowserState`; completed downloads and authentication-interrupted downloads clear the active state, while failures expose retry guidance.

## Progress

### Ebook progress

Write endpoint:

```text
POST /api/v1/books/files/{fileId}/progress
```

Authoritative reader-hydration endpoint:

```text
GET /api/v1/books/{bookId}/progress
```

The response is a per-file reading-progress collection; each persisted entry carries `fileId`, `percentage`, and `updatedAt`, while files without saved reading progress may have null values. During a normal online book open, the client selects the entry whose `fileId` matches the selected file and reads its `percentage` and `pageNumber`. The endpoint does not include the dedicated audiobook playback state introduced in BookOrbit v2.10.0. The client reads that state separately from `/api/v1/audiobooks/{bookId}/playback-state` and maps its `assetId` through the audiobook manifest to an audio `fileId`. The playback-state response's `capturedAt` is the server-recorded activity timestamp. For cross-format activity ordering, the client selects the uniquely newer timestamped file or audiobook activity; if timestamps are missing or equal across different file IDs, it does not guess a format. BookOrbit's `pageNumber` is one-based for every paged format, so the client stores `pageNumber - 1` as the zero-based reader page index: for EPUB as the legacy chapter/page fallback, and for PDF and comics as the page to open. BookOrbit's own PDF and CBZ web readers read and write it one-based too, and the client uploads page index + 1. BookOrbit may also return an exact EPUB `cfi`; Phase 1 does not consume or upload that field, so exact CFI interoperability remains deferred. An empty response or an entry with omitted fields leaves the existing local fields intact. Reader hydration is kept separate from the metadata detail cache.

DTO shape:

```json
{
  "percentage": 50,
  "pageNumber": 12,
  "positionSeconds": 120.5,
  "cfi": "optional string",
  "koreaderProgress": "optional string"
}
```

Minimum field currently required by the client:

- `percentage`

Optional fields currently relevant to the client:

- `pageNumber`: sent on every write for PDFs and comics, page 1 included, because BookOrbit stores `null` when a write leaves it out and so clears the page held for the file. Other non-audio formats send it from the second page on.
- `positionSeconds`

For EPUB specifically, `percentage` is the strongest signal BookOrbit exposes: it is format-independent and does not depend on any client-side pagination assumptions. Server `pageNumber` is only a one-based chapter/page fallback derived from BookOrbit's own reading-position bookkeeping, not an exact in-book location. The exact Readium `Locator`/CFI and the client's rendered-page state (margins, font scale, theme, continuous vs. paginated layout) are never uploaded to BookOrbit, so the server cannot reconstruct the precise on-screen position a device last showed. Practically, this means same-device local Readium `Locator` resume (see [Reader implementations](../../architecture.md)) is usually more precise than a fresh-install or cross-device hydration from server `percentage`/`pageNumber`, which can only approximate the original position. Progress uploads are also queued and throttled rather than sent immediately, and the best-effort flush on reader close is not guaranteed to reach the server before the app is fully closed offline; see [Background sync](../../architecture.md#background-sync) for the queueing/throttle/close-flush behavior.

If this non-audio progress endpoint returns 404 for a queued event, the client treats the recorded file ID as potentially stale. It fetches `GET /api/v1/books/{bookId}`, resolves the current primary file, and retries progress once only when the replacement ID differs. After a successful remapped write it patches the normal `reading`/`read` status. A missing book/current file, unchanged ID, or second 404 is terminal `INVALID`; the event is acknowledged rather than retried forever. Authentication and other transient failures keep their existing retry behavior.

### Audiobook progress

Audiobook media is served through the dedicated audiobook API. The generic file-serving endpoint remains the contract for EPUB, PDF, comic, and other non-audio files, but it returns 404 for audiobook assets on BookOrbit v2.10.0 and later.

Manifest endpoint:

```text
GET /api/v1/audiobooks/{bookId}/manifest
```

The manifest is authoritative for audiobook asset ordering, format, duration, and total duration. Each asset has an opaque `assetId`; it must not replace the stable BookOrbit `fileId` used by Lagrange for progress identity and local/downloaded state. Remote content is requested with:

```text
GET /api/v1/audiobooks/{bookId}/assets/{assetId}/content
```

The Android client maps the manifest's ordered audio assets to the ordered audio files in the book detail response, then creates one Media3 playlist item per asset. This preserves single-file M4B playback and multipart MP3 ordering, next/previous transitions, aggregate duration, seeking, and resume. Local/downloaded audiobook playback continues to use its local file path and does not use these URLs.

Playback-state endpoints:

```text
GET    /api/v1/audiobooks/{bookId}/playback-state
PUT    /api/v1/audiobooks/{bookId}/playback-state
DELETE /api/v1/audiobooks/{bookId}/playback-state
```

The PUT body contains the opaque `assetId`, `positionMs`, `capturedAt`, client-generated `operationId`, the server `baseRevision`, and the manifest `manifestRevision`. The server validates the manifest revision and asset identity, then returns the updated revision. Lagrange persists the asset ID and manifest revision with queued progress while retaining the physical file ID as the durable progress key.

The GET response supplies `assetId`, `positionMs`, `percentage`, `capturedAt`, `revision`, and `manifestRevision`. Lagrange maps the returned asset back to the corresponding ordered audio file before restoring playback; it also uses `capturedAt` as the server-recorded audiobook activity time when comparing audiobook activity with other physical file formats. A missing playback state is treated as no remote resume state. DELETE clears the book-scoped audiobook playback state.

DTO shape:

```json
{
  "assetId": "aud_opaque_asset_id",
  "positionMs": 120500,
  "capturedAt": "ISO-8601 timestamp",
  "operationId": "client-generated UUID",
  "baseRevision": 3,
  "manifestRevision": "manifest revision hash"
}
```

Position sampling and network delivery are decoupled: the player samples the current playback position every 1.5 seconds locally, but that does not mean a write reaches the server every 1.5 seconds. Audio-progress writes are throttled by `ProgressQueuePolicy` so a new value is only queued for sync once roughly 15 seconds of elapsed time or 15 seconds of position movement has passed (or the percentage moves by at least 1 point), plus the usual debounce/backoff and connectivity-gated retry behavior of the sync worker. Active server-side audio progress should therefore be read as an approximate periodic snapshot, not an exact wall-clock timestamp of playback.

On a clean reader close, the app immediately publishes the final known position and attempts one flush of the pending queue in addition to durably persisting it locally, but that flush is best-effort: while offline or on request failure, delivery at close time is not guaranteed and instead relies on the existing connectivity-gated retry queue to deliver it once the device is back online.

When a book is reopened, the client compares its own queued-or-last-synced local progress against the server-hydrated progress and keeps whichever position is further ahead (by page/chapter index, then position, then percentage), rather than unconditionally preferring one source. PDFs and comics differ in one case: when nothing is queued on this device and the server's progress was read for this open with a `pageNumber`, the server's progress wins even when it's behind, because the server already has this device's last sync, so any difference was made on another device. An entry with a percentage but no `pageNumber`, written by an older client on page 1 or by one that sends only a percentage, keeps the further-ahead rule, because the page the client holds then is an older cached one. Only a normal online open that fetched the server's progress itself counts: offline opens, opens after a failed sync, the local fallback after a failed open and adjacent-volume opens keep the further-ahead rule, because a page cached on the book there may be older than the device's own. When the server's progress wins, it also becomes this device's last-synced record, so reading back to the older page and closing there is still uploaded. On such an open the PDF and comic readers open at the client's page instead of the locator saved on the device whenever that page differs from the device's own latest progress, or the device has none, and drop that saved locator as they start, so a reader closed before the book has loaded still opens at the recorded page next time; otherwise the saved locator wins as before.

## Sessions and reading attempts (verified — 2026-07-31)

```text
POST /api/v1/books/files/{fileId}/sessions
GET /api/v1/books/{bookId}/sessions
GET /api/v1/books/{bookId}/reading-attempts
```

Lagrange records completed normal-reader sessions with a JSON body containing:

```json
{
  "sessionId": "client-generated UUID",
  "startedAt": "ISO-8601 timestamp",
  "endedAt": "ISO-8601 timestamp",
  "durationSeconds": 120,
  "progressDelta": 2.5,
  "endProgress": 42.5
}
```

The POST is authenticated and file-scoped. Android queues sessions durably and replays them through WorkManager; `204 No Content` acknowledges delivery. Session IDs are stable across retries, so BookOrbit's server-side deduplication prevents duplicate analytics records. Text and comic sessions start when usable content opens; audiobook sessions start only when Media3 playback begins. Preview sessions are excluded. Paused/background time is excluded, and a five-minute idle period rolls the active session into a new session. `progressDelta` and `endProgress` are optional when progress is unavailable.

`GET /sessions` returns analytics sessions for the book with `startedAt`, `endedAt`, `durationSeconds`, `progressDelta`, `endProgress`, `format`, `source`, and `stats`. `reading-attempts` returns date-level attempts with `outcome`, `totalSessions`, and `totalSeconds`. Neither response carries an exact audio position or file ID; both endpoints are analytics-level summaries, not exact playback state. Lagrange's audiobook-only Server reading history section (Book Detail) is authenticated and consumes both endpoints with loading/unsupported/error/empty states. Server session/attempt data is never treated as an exact audio position; the local Room `AudiobookSessionHistoryStore` remains authoritative for seeking, as it retains exact play/pause position and seek behavior. See `docs/architecture.md` for the separation of concerns between the two history sources.

## User statistics (integrated, legacy and current endpoints)

The Statistics destination is lazy-loaded from the profile menu. The client first requests the summary and legacy daily-reading routes for compatibility. If the legacy daily route returns 404, it falls back to the current `reading-year` and `reading-calendar` routes for the last 12 months. A missing summary still marks statistics unsupported; other HTTP failures remain retryable.

```text
GET /api/v1/user-statistics/summary
GET /api/v1/user-statistics/daily-reading?days=30           (legacy compatibility)
GET /api/v1/user-statistics/reading-year?period=last-12-months
GET /api/v1/user-statistics/reading-calendar?period=last-12-months
GET /api/v1/user-statistics/reading-day/{YYYY-MM-DD}         (expanded daily-card detail)
```

The summary contains `trackedBooks`, `startedBooks`, `inProgressBooks`, `completedBooks`, and `meanProgressPercent`. The year response supplies `totalSeconds`, `previousTotalSeconds`, `finishedCount`, optional `goalBooks` and `goalReachedOn`, `currentStreak`, `longestStreak`, and `daysRead`. The calendar response has `days[]` entries containing `day`, `readingSeconds`, `listeningSeconds`, and `sessionsCount`. Current BookOrbit `totalSeconds` is reading time only, so listening time is shown separately from daily calendar entries. Calendar data has no `progressDelta`; the client leaves that field absent rather than inventing progress. Older daily responses continue to map `progressDelta` and `eventsCount` when supplied. Partial or empty response fields remain valid and do not prevent the rest of the screen from loading.

The `reading-day/{day}` payload contains `day`, `timezone`, `readingSeconds`, `listeningSeconds`, `sessionsCount`, and `sessions[]`. Each session carries `id`, `bookId`, nullable `bookTitle`, `hasCover`, nullable `coverVersion`/`format`, `medium`, `device`, `startedAt`, `endedAt`, `secondsOnDay`, and nullable `progressDelta`. Daily cards are sorted by the ISO date descending, and the screen shows the latest 30 days regardless of API response order. Session details are fetched only after the corresponding day card is expanded; switching to another day places that card's top at the list's top content inset once, and later manual scrolling is not pinned. An older server's 404 affects that expanded card only, not the Statistics screen.

## Open items

- Confirm whether session cookies alone are sufficient in all OIDC flows
- Expand the Statistics screen with additional validated metrics such as heatmap, source distribution, and peak-hours when their UI requirements are prioritized
