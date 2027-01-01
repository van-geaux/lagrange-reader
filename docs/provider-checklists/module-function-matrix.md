# Provider module and function matrix

Use this matrix to compare target servers before implementing or manually validating a provider. Add one column for each target server. Do not mark a function as supported because the UI can display a placeholder or because a similar endpoint exists. Each supported cell needs provider evidence and a manual validation result.

This matrix is separate from the per-provider manual checklist. The matrix answers “does this target server provide this module/function?” The checklist answers “does the implementation work correctly for this target server?”

## Latest manual validation

On 2026-10-04, the user confirmed the shared filter-surface behavior for BookOrbit and Komga on a Samsung SM-S931B running Android 16 with `Lagrange-debug-202610041340.apk`. Library, Series, Author, and Local Books filter-surface behavior was validated under issue [#206](https://github.com/van-geaux/lagrange-reader/issues/206). Provider capabilities that remain unsupported or partial are still represented as `U` or `P`; this confirmation records correct handling of exposed controls and unavailable provider-specific controls, not new provider capabilities.

On 2026-10-06, the user confirmed Komga server web OIDC sign-in on Samsung SM-S931B / Android 16 with `Lagrange-debug-202610061026.apk` against `https://komga.alredho.com` under issue [#225](https://github.com/van-geaux/lagrange-reader/issues/225). The confirmation covers the Komga login WebView, identity-provider handoff, callback, and authenticated server-session return; it does not cover native AppAuth/Custom Tabs or independent validation of server-side protocol protections.

On 2026-10-09, the user confirmed the saved-session provider-switch path on Samsung SM-S931B / Android 16 with `Lagrange-debug-202610092219.apk` against the configured BookOrbit and Komga profiles under issue [#268](https://github.com/van-geaux/lagrange-reader/issues/268). Switching to Komga, waiting five minutes, and returning to BookOrbit restored BookOrbit Home without login. This confirms the implemented server-selection/session-restoration function for both provider directions; it does not independently validate general provider token-expiry behavior.

On 2026-10-29, the user reported that the latest Kavita audit APK works. The APK was `/projects/bookorbit-android-issue-343-home-rewrite/app/build/outputs/apk/debug/Lagrange-debug-202610291842.apk` with SHA-256 `646f283e8a883587aec58f67d80a04ae3e20cdf69184aab0ea8b2d23edbb53f3`. Device, Kavita server/library, exact manually exercised screens, and external evidence were not supplied, so no additional Kavita matrix cells are changed to `S` or treated as manually validated by this confirmation.

On 2026-10-29, the user confirmed Komga Libraries → Browse displays books rather than Series cards on Samsung SM-S931B / Android 17 over ADB (`192.168.1.170:43851`) with `Lagrange-debug-202610292305.apk` (SHA-256 `9d542c319f742dbe4dc36cf223d183c01a01a8e55c072013cef319afbacf44f9`). This validates the Komga paginated library-book catalog surface under issue [#357](https://github.com/van-geaux/lagrange-reader/issues/357).

On 2026-10-30, the maintainer verified the Kavita selected-folder EPUB integrity path on Samsung SM-S931B / Android 17 over ADB (`100.90.237.107:45013`) with `Lagrange-debug-202610301648.apk` (SHA-256 `7fecacc03425c1ef6fb82bf0c715b6e9d4f542f630bb91fa1263c7b95adc4b29`) by downloading `Secrets of the Silent Witch, Vol. 4` into a user-selected SAF folder. The user confirmed that the fix works. This is narrower than full Kavita download validation and does not change the broader pending status.

On 2026-11-03, the user confirmed the complete BookOrbit EPUB bookmark flow (list/create/open/edit/delete), including correct mid-chapter return with normal top/bottom spacing, and the complete Kavita PToC flow (list/add/open/delete) with page-number and `BookScrollId` mapping. Exact build, server labels, device, and evidence location were not supplied. Preview/Komga UI gating and Kavita's unmappable-location rejection were not checked on-device.

On 2026-11-09, the user confirmed the affected online Komga CBZ page-list path works with `Lagrange-debug-202611091440.apk` under issue [#398](https://github.com/van-geaux/lagrange-reader/issues/398). Server instance label, device model/OS, and screenshot/log evidence were not supplied. This confirmation is limited to the online CBZ path and does not claim CBR/CB7, page-counter progression, download retention, or broader functionality.

On 2026-11-10, at Van Geaux's request, the maintainer tested the Kavita 2.1.2 debug APK on an Android 15/API 35 `sdk_gphone64_x86_64` emulator using a separate private Kavita profile. Username/password sign-in succeeded; Home showed Continue reading/On deck data; Libraries → Browse loaded and paged the Light Novel and Manga libraries. Evidence and exact counts are in `kavita.md`; per-shelf failure isolation, remaining shelves, and physical-device behavior were not validated. The library book catalog row is now manually verified for this scoped browse/paging path; no other provider-function status is promoted based on this test.

On 2026-11-10, the JVM `KavitaHomeShelfTest.homeShelfFailureDoesNotDiscardSuccessfulSiblingShelves` used a controlled MockWebServer: `/api/series/recently-added-v2` returned HTTP 503 while the successful On Deck and Recently Updated shelves still appeared. This is automated controlled-server regression evidence, not a manual/live Kavita failure test; it does not promote any Kavita matrix status to `S` or alter the manual-validation record.

On 2026-11-23, Van Geaux reported that online Grimmory comic reading works on their device. The exact build/device, server instance, and separate first/subsequent-page, page-mapping/progress, download-retention, and local-only results were not supplied. The assistant-run emulator separately showed an invalid comic page URL before the templated-page fix. The fix now passes a focused MockWebServer instrumentation test for the Grimmory `{page1}` URL and one-based page fetch, but the final APK has not been retested against a live server/device. Keep Grimmory online-content status `V` pending that retest and the remaining checklist scope; see `grimmory.md`.

On 2026-11-24, Van Geaux reported that the previously reproduced EPUB progress mismatch was resolved after the latest provided APK, `Lagrange-debug-202611241232.apk`. This confirms only that reported EPUB scenario; the exact device/server, server-returned percentage, and CFI/`href` read-back were not supplied. Keep broad online progress synchronization `V` until endpoint-level read-back and PDF/CBX/audiobook behavior are verified; see `grimmory.md`.

On 2026-11-30, Van Geaux reported that OPDS covers show but load much more slowly than covers from other providers. The exact server, device, build, and affected format were not supplied. Record this only as the user observation that covers eventually appear; performance, cause, format coverage, and remediation remain unverified.

On 2026-12-18, Van Geaux confirmed that Audiobookshelf remote EPUB reading works. The latest message did not specify the app build, server label, device, media item, or evidence location. Source/tests cover the no-managed-download behavior, but the user did not separately confirm that side effect. On 2026-12-19, Van Geaux confirmed the reported Audiobookshelf previous/next series navigation works on `Lagrange-debug-202612191912.apk` on Samsung SM-S931B / Android API 37; exact server label/item and evidence location were not supplied. Van Geaux subsequently reported that the installed `Lagrange-debug-202612192057.apk` works, but did not specify the exercised scenario, server, or item; do not treat this as feature-specific validation. Van Geaux reported that server books already in progress were not appearing in Now Reading; the new server-backed shelf is implemented with automated contract/projection coverage, while live account/device validation remains pending. The downloaded-M4B detail-screen retest remains pending.

On 2026-12-25, Van Geaux reported that the issue reporter confirmed the BookOrbit cross-format Now Reading order from issue [#568](https://github.com/van-geaux/lagrange-reader/issues/568) works on their devices after a tester prerelease was linked. The reply says “Looks good to me!” but does not identify the installed build, device/Android version, or BookOrbit server/library; do not attribute it specifically to the prerelease or generalize it to timestamp ties/missing data or other providers.

## Status legend

- `S` Supported and implemented for the target provider.
- `P` Partially supported, or supported only for some formats/workflows.
- `U` Explicitly unsupported by the target provider or current adapter.
- `N` Not implemented in Lagrange yet, although the server may support it.
- `V` Not yet verified against the target server.
- `X` Not applicable, because the function is provider-neutral or local-only.

Do not use `S` without recording the endpoint/source evidence and manual validation reference. Use `U` when the provider contract does not offer the capability. Use `N` when the provider may offer it but the Lagrange module is not implemented. Use `V` when evidence or maintainer/user validation is still missing.

## Provider-exclusive functions and UI gating

A provider-exclusive function is a real capability supplied by one provider but not by another. Its UI entry point must be composed from the selected provider's module set. It must not appear merely because the app supports that function for a different provider.

| Provider-exclusive function | Provider currently supplying it | UI surfaces that must be gated | Other-provider behavior |
|---|---|---|---|
| Smart Scopes | BookOrbit | Series menu, Smart Scope picker, Series results | Do not render the Smart Scopes entry or picker for Komga. |
| Shelves and shelf bulk download | BookOrbit, where enabled | Shelves destination, shelf actions, bulk download | Do not render Shelf actions when the provider has no Shelf module. |
| Server reading sessions/attempts | BookOrbit, where enabled | Session/history surfaces and lifecycle actions | Hide session actions or show explicit unavailable state. |
| Annotations | BookOrbit, where enabled | Reader annotation actions and annotation lists | Do not render annotation actions for providers without an Annotation module. |
| EPUB bookmarks | BookOrbit, Kavita | EPUB reader bookmark list and actions | Hide bookmark actions or report unavailable for providers without an EPUB bookmark module. |
| Achievements | BookOrbit | Achievements destination and progress cards | Hide the destination for unsupported providers. |
| Statistics | BookOrbit, where enabled | Statistics destination, refresh, legacy daily endpoint, newer reading-year/calendar fallback, and lazy expanded daily session details | Hide the destination for unsupported providers; older servers may show an explicit unavailable state in expanded day cards. |
| Provider read-status mutations | BookOrbit, Komga, Grimmory (mapped subset) | Mark as menu, read-status filters, status cards | Expose only provider-advertised statuses; hide the action when no status options are available. |
| Provider progress synchronization | BookOrbit, where enabled | Reader/player resume, sync indicators, progress filters | Do not display sync controls or claim synchronization for unsupported providers. |

For every provider-exclusive row, manually verify all of the following:

- [ ] The function appears when the matching provider profile is active.
- [ ] The function does not appear when another provider profile is active.
- [ ] Switching providers refreshes the navigation/menu/action surface immediately.
- [ ] Deep links, Back navigation, cached screens, and restored app state cannot reopen the function under the wrong provider.
- [ ] Unsupported provider behavior is absent or explicitly unavailable, never a successful empty/no-op action.
- [ ] Provider-specific data, cache, session, progress, and download identity do not leak into the other provider.

## Current target-server matrix

| Module | Function | Manual/UI surface | BookOrbit | Komga | Evidence or note |
|---|---|---|---:|---:|---|
| Server selection | Server type selection | Server URL input | S | S | Explicit provider profile selection exists. |
| Server selection | Server profile and switching | Change Server | S | S | Provider ID is stored with the profile. User-confirmed under issue #268 after a five-minute Komga idle interval and return to BookOrbit. |
| Server detection | Reachability and validation | URL validation/login entry | S | S | Provider-specific resolver selection. |
| Authentication | Username/password login | Login screen | S | S | BookOrbit session flow; Komga Basic Auth. |
| Authentication | OIDC/SSO login | Login screen/browser callback | S | S | Komga server web login is opened in the in-app WebView; user-confirmed under issue #225. Native AppAuth/Custom Tabs remain out of scope. |
| Authentication | Logout/session clearing | Account/server actions | S | S | Provider session clearing is implemented. |
| Authentication | Session expiry recovery | Login/retry | S | V | Komga live expiry behavior still requires validation. |
| Libraries | Library discovery | Library dropdown | S | S | Komga `/api/v1/libraries`. |
| Libraries | Selected-library persistence | Library screen/profile | S | V | Verify per-provider persistence manually. |
| Book catalog | Paginated library books | Library book list | S | S | Komga paginated `/api/v1/books`; user-confirmed in Libraries → Browse under issue [#357](https://github.com/van-geaux/lagrange-reader/issues/357) with `Lagrange-debug-202610292305.apk`. |
| Book catalog | Search | Search screen | S | V | Komga native `POST /api/v1/books/list` search is implemented; live-server/device validation remains pending. |
| Book catalog | Book filters and sorting | Library/Search/More screens | S | S | User-confirmed on the issue-202 APK; genre, read state, progress, last-read, date, and existing format projections are applied locally after complete Komga paging. |
| Home shelves | Currently reading | Home | S | S | Komga provider shelf request is implemented and previously checklist-validated. Van Geaux reported the BookOrbit [issue #521](https://github.com/van-geaux/lagrange-reader/issues/521) Home omission fix works on 2026-12-15 after an R8 handoff; the exact installed APK, device, and server/library were not supplied, so this confirms only the reported Home case and does not expand validation to every status or offline path. For BookOrbit [issue #568](https://github.com/van-geaux/lagrange-reader/issues/568), Van Geaux reports the reporter confirmed the newer-audiobook-over-older-ebook ordering works on their devices on 2026-12-25; the installed build, device/Android version, and server/library were not supplied, so this validates only that reported ordering case. |
| Home shelves | On deck | Home | S | S | Komga `/api/v1/books/ondeck` shelf request is implemented and previously checklist-validated. |
| Home shelves | Want to read | Home | S | U | Komga does not expose the BookOrbit Want to read capability. |
| Home shelves | Recently added books | Home | S | S | Komga `/api/v1/books/latest` shelf request is implemented and previously checklist-validated. |
| Home shelves | Recently added Series | Home | S | S | Komga `/api/v1/series/new` is requested with a bounded page. |
| Home shelves | Recently updated Series | Home | S | V | Komga `/api/v1/series/updated` is implemented with a bounded page; live-server/device validation remains pending. |
| Home shelves | Recently read | Home | S | S | Komga read-status shelf request is implemented and previously checklist-validated. |
| Home shelves | Local Books shelf | Home | S | P | Local books are shared device state, but provider attribution must remain isolated. |
| Home shelves | More/See all destination | Home section action | S | P | Validate only for sections exposed by the provider. |
| Aggregation | Aggregate series across libraries | Home/Series/catalog | S | V | Komga native series list returns server-aggregated series summaries; live multi-library validation remains pending. |
| Aggregation | Post-query library filter | Series screen | S | S | Komga series-list conditions include the selected library before shared local filtering. |
| Series | Series catalog | Series screen | S | S | Komga groups by series identity. |
| Series | Series detail/member ordering | Series detail | S | S | Komga uses series number/order where available. |
| Series | Completion/read-progress filters | Series filter | S | S | User-confirmed on the issue-202 APK; genre/query/completion and read-progress/date sorting are applied to the aggregated series projection. |
| Series | Smart Scopes | Series menu | S | U | Explicitly unsupported by Komga adapter. |
| Authors | Author catalog | Authors screen | S | U | Explicitly unsupported by Komga adapter. |
| Authors | Author books/navigation | Author detail | S | U | Explicitly unsupported by Komga adapter. |
| Book detail | Metadata hydration | Book Detail | S | S | Komga `/api/v1/books/{bookId}`. |
| Book detail | Multi-file/multi-format files | File selector | S | S | EPUB, PDF, comic, and audio mapping exists. |
| Book detail | Available format tags | Book cards/detail | S | S | Verify provider metadata and normalization. |
| Book detail | Size tag | Book Detail | S | S | Root/file size fallbacks implemented for Komga. |
| Book detail | File type tag | Book cards/detail | S | S | MIME/extension normalization implemented. |
| Book detail | Mark as/read-status actions | Context menu/detail | S | U | Komga reading-status synchronization is unsupported. |
| Book detail | Series button/navigation | Book Detail | S | S | Verify profile/library/format scope. |
| Covers | Book covers | Cards/detail | S | S | Komga authenticated thumbnail requests. |
| Covers | Catalog/Series images | Home/catalog/Series | S | S | Komga authenticated catalog image loading. |
| Reader | EPUB reading | Read/Preview | S | S | Verify authenticated file preparation and local reopen. |
| Reader | EPUB bookmark operations | EPUB reader bookmark list/actions | S | U | User confirmed BookOrbit list/create/open/edit/delete and Kavita PToC list/add/open/delete with location mapping on-device. Build/server/device/evidence details were not supplied. Preview/Komga gating and Kavita unmappable-location rejection remain unconfirmed on-device; source and automated capability-gate evidence exist. |
| Reader | PDF reading | Read/Preview | S | S | Verify provider file mapping. |
| Reader | Comic reading | Read/Preview | S | S | Verify supported comic formats. Issue [#398](https://github.com/van-geaux/lagrange-reader/issues/398) online CBZ page-list path confirmed; see Latest manual validation. |
| Reader | Audiobook streaming/listening | Listen/player | S | P | BookOrbit runtime playback rebinding after provider/server switch was user-confirmed under issue [#216](https://github.com/van-geaux/lagrange-reader/issues/216); Komga audio file access exists, while progress/session behavior is unsupported. |
| Reader | EPUB image library | Book Detail/reader | S | P | Verify durable local preparation and authenticated source access. |
| Reader | Preview isolation | Preview/Go to read | S | S | User-confirmed Komga Preview isolation and Preview → Read progress reconciliation; ordinary Preview remains non-persistent. |
| Reader | Previous/Next navigation | Reader | S | P | Verify library and format scoping for each provider. |
| Reader lifecycle | Active-reader save/clear persistence | Reader open/close/server change | X | X | Shared `ReaderLifecycleModule`; validate once plus cross-provider isolation. |
| Reader feature | EPUB 3 read-along narration | EPUB reader/player | S | V | Reader feature is independent; provider file/overlay support needs validation. |
| Reader feature | EPUB text-to-speech | EPUB reader/player | X | X | Local feature module, not a server-provider capability. |
| Progress | Read position hydration | Reader open | S | S | Komga read-progress and Readium progression endpoints are implemented and previously checklist-validated. |
| Progress | Read position upload | Reader lifecycle | S | S | Komga `PATCH /read-progress` and `PUT /progression` paths are implemented and previously checklist-validated. |
| Progress | Audiobook position sync | Player lifecycle | S | U | Requires provider progress contract. |
| Status | Read/unread mutations | Mark as/context menu | S | S | Komga read-progress status module is implemented and previously checklist-validated. |
| Status | In-progress/completed state | Cards/filters | S | S | Komga read-progress mapping exposes read/in-progress state and completion thresholds. |
| Sessions | Reading sessions/attempts | History/detail | S | U | Komga server-session synchronization unsupported. |
| Downloads | Authenticated file download | Download action | S | S | Komga provider-specific download module. |
| Downloads | Multipart audiobook download | Download/file selector | S | P | Verify all asset/file ordering and identity. |
| Downloads | Queue/cancel/retry/status | Downloads section | S | S | User confirmed Komga background/screen-off download completion and visible notification progress for issue #203. |
| Downloads | Downloaded status tag | Cards/detail/local | S | S | Shared DownloadStore metadata is used. |
| Local books | Local book discovery | Local Books | S | S | Komga downloads use shared local metadata. |
| Local books | Offline reopen | Local Books/reader | S | S | User-confirmed Komga local-reader fallback and offline reopen; Komga provider progress synchronization is implemented when a serialized EPUB locator is supplied. |
| Local books | Local deletion | Context menu/detail | S | S | Deletes file and provider-scoped record. |
| Annotations | Annotation load/write/delete | Reader annotations | S | U | Explicitly unsupported by Komga adapter. |
| Achievements | Achievement loading | Achievements | S | U | Explicitly unsupported by Komga adapter. |
| Statistics | Statistics loading | Statistics | S | U | Explicitly unsupported by Komga adapter. |
| Cache | Catalog/detail cache | Offline/cache screens | S | P | Local catalog snapshots remain available as fallback; Komga offline metadata-cache lifecycle controls are explicitly unavailable. |
| Cache | Background refresh | Cache settings/worker | S | U | Provider-specific cache refresh is not implemented for Komga. |
| Isolation | Provider/profile cache scope | Server change | S | P | Must be manually validated for every target server. |
| Isolation | Download identity scope | Local Books/server change | S | P | Local files may be shared, identity must remain retained. |
| Isolation | Reader/player session scope | Server change/logout | S | P | Verify active reader/player cleanup. |

## Kavita implementation checkpoint

This provider is implemented but has not received complete authenticated device/manual validation. Use `V` for implemented behavior pending manual validation, `N` for not yet implemented, and `U` for a provider contract that does not expose the shared operation. Kavita OIDC login was separately user-confirmed through the server-hosted WebView flow, but that confirmation does not validate the full provider checklist.

| Function group | Kavita status | Endpoint/source evidence | UI/capability note |
|---|---:|---|---|
| Server selection and username/password login | S | `POST /api/Account/login`, JSON username/password body | Kavita JWT login succeeded on the emulator with the separate test profile on 2026-11-10; invalid-credential and logout paths remain untested. |
| OIDC/SSO login | V | Kavita `/Oidc/login` and `/signin-oidc` server flow | Server-hosted OIDC is capability-gated and uses the shared sign-in WebView; native AppAuth remains unavailable. |
| Library discovery | S | `GET /api/Library/libraries` | Library picker showed Light Novel, Manga, and Sample; Light Novel and Manga catalog browsing were validated on emulator. |
| Book catalog and chapter projection | S | `POST /api/Series/v2`, `GET /api/Series/series-detail` | Chapters project as shared book entries. Authenticated Libraries → Browse and Load more were emulator-validated for Light Novel and Manga on 2026-11-10; other filters/sorting and all libraries remain untested. |
| Series catalog and detail | V | Series projection from Kavita chapter hierarchy | Series filters and detail are provider-routed. |
| Home shelves | P | Kavita `/api/series/on-deck`, `/api/series/recently-updated-series`, `/api/series/recently-added-v2` | Home Continue reading and On deck were visible on emulator; a controlled JVM MockWebServer test returned HTTP 503 for `/api/series/recently-added-v2` while On Deck and Recently Updated still appeared. On 2027-01-01, Van Geaux confirmed the issue #629 deferred-catalog pull-to-refresh spinner clears on `Lagrange-debug-202701011256.apk` (SHA-256 `3657d1f8d9f67f4fff44516d39f7ba0f2f03efae5a8a0f8fb60e5b72d671f8b7`); device/server and other Home flows were not supplied. Remaining shelves and broader live/manual failure behavior are not verified. |
| Authors, annotations, statistics, achievements, Smart Scopes | N/U | No implemented module or verified shared contract | Keep UI actions hidden or explicitly unavailable. |
| Book detail and covers | V | `GET /api/Series/chapter`, `/api/Image/series-cover` | Authenticated requests are wired. |
| EPUB/PDF/comic reader routing | V | `/api/Reader/chapter-info`, `/api/Reader/image`, authenticated `/api/Download/chapter` | EPUB and PDF use a readable local file; PDF first reuses a completed download, otherwise the authenticated chapter download supplies Readium's required file. Comic pages use Kavita's image endpoint. One PDF read was user-confirmed on 2026-12-20 after the APK handoff; exact build/server/device/source mode was not supplied, so broader PDF validation remains pending. |
| Progress read/write | V | `/api/Reader/get-progress`, `/api/Reader/progress` | Requires exact library/series/volume/chapter IDs. |
| Chapter read mutation | V | `/api/Reader/mark-chapter-read` | Read action is exposed after manual validation. |
| Chapter unread mutation | U | Kavita documents unread at series scope | Hidden/unavailable to avoid broad series mutation. |
| EPUB bookmarks | S | `GET /api/Reader/ptoc`, `POST /api/Reader/create-ptoc`, `DELETE /api/Reader/ptoc` | User confirmed list/add/open/delete and page/`BookScrollId` mapping on-device on 2026-11-03. Build/server/device/evidence details were not supplied; Preview/Komga gating and unmappable-location rejection remain unconfirmed on-device. |
| Chapter downloads and local deletion | V | `/api/Download/chapter` | Shared DownloadStore identity is provider-scoped. A single selected-folder EPUB integrity path was verified on 2026-10-30; full Kavita download/format coverage remains pending. |
| Offline cache and Local Books | V | Kavita browser snapshot, app-private chapter files, and provider-scoped DownloadStore records | Completed downloads reopen through Local Books; cache warming and disposable-cache controls are provider-routed. |
| Provider/profile isolation | V | `KavitaModuleSet`, provider-scoped profile/session/download identity | Kavita state must not fall back to BookOrbit after a failed request or leak across profiles. |
| Home shelves, authors, annotations, statistics, achievements, Smart Scopes | N/U | No implemented module or verified shared contract | Keep UI actions hidden or explicitly unavailable. |

## Grimmory implementation checkpoint

Grimmory is wired as a distinct native `/api/v1` provider. `V` means implemented/source-backed with authenticated manual/device validation still pending. `N` means unavailable in the current Lagrange adapter; it does not assert that Grimmory's server lacks the endpoint. The live identity probe returned only status and field-presence metadata, not account values.

| Function | Grimmory status | Endpoint/source evidence | UI/capability note |
|---|---:|---|---|
| Provider selection and profile routing | V | Distinct `grimmory` profile ID and explicit repository/module resolver branches | Device switching and process restoration remain unvalidated. |
| Primary-account login | V | `POST /api/v1/auth/login`; sanitized live login returned HTTP 200 | Successful refresh/rotation is not verified; the recent live refresh attempt returned HTTP 401. |
| Stable account identity | V | `GET /api/v1/users/me`; live HTTP 200 with root `id` present, confirmed against upstream `BookLoreUser` DTO | Used for profile-scoped download/reader identity; account switching needs device validation. |
| Library discovery | V | `GET /api/v1/libraries`; native route and mapping are implemented | Live/device selection workflow remains unvalidated. |
| Book catalog and search | V | `GET /api/v1/app/books`, native query mapping, and `/api/v1/app/books/search` | Focused parser/contract tests pass; device paging/filter behavior remains pending. |
| Home shelves | V | Grimmory-native continue-reading and recently-added app endpoints | Only implemented shelves are shown; manual layout/data validation remains pending. |
| Book detail and covers | V | Native app detail `files[]`/`fileTypes[]`, `/api/v1/media/book/{bookId}/cover`, and `/api/v1/media/book/{bookId}/audiobook-cover` | File formats/media kinds and file IDs are projected per attachment; bounded profile/server-scoped detail enrichment supplies browse labels. On 2026-11-22 the user reported the audiobook-cover fix works; exact tested build/device and fallback case were not supplied, so broader detail/cover validation remains pending. |
| Multi-format labels and selected-file playback/download | V | `/api/v1/app/books/{bookId}` detail; `/api/v1/audiobooks/{bookId}/info|stream?bookType=…`; `/api/v1/books/{bookId}/files/{fileId}/download` | Automated contracts cover EPUB+M4B metadata, selected M4B info/stream routes, exact file IDs and download route; live alternate-file/device validation remains pending. |
| Supported online content | V | Native `/api/v1/books/{bookId}/content`, Grimmory CBX page/image routes, and audiobook stream/info routes | CBX and selected audiobook routes have automated contract coverage. Van reported online comic reading works on their device on 2026-11-23, but build/device and the remaining page/progress/download/local-only checks are unspecified. The templated-URL fix passes a focused MockWebServer regression, while the final APK still needs live device retest; keep `V` for the broader function. See `grimmory.md`. |
| Downloads and local books | V | `/api/v1/books/{bookId}/download` and `/api/v1/books/{bookId}/files/{fileId}/download`; sanitized live primary response was HTTP 200 `application/octet-stream`; MockWebServer transfer tests | Uses shared profile-scoped download lifecycle; alternate-file server round-trip, on-device storage, and offline reopen remain pending. |
| Series, collections, authors, Smart Scopes | N | No Grimmory module capability is exposed in this adapter | Actions are explicitly unavailable. |
| Ratings | N | No Grimmory rating capability is exposed | Actions remain unavailable. |
| Read-status mutations | V | `PUT /api/v1/app/books/{bookId}/status`; Grimmory `ReadStatus` accepts the mapped `UNREAD`, `READING`, `RE_READING`, `READ`, and `ABANDONED` values; successful response has no status body and library access is checked | Capability-driven `Mark as...` is available for Grimmory for this safe subset; `WANT_TO_READ`, `ON_HOLD`, and `SKIMMED` remain unavailable. Authenticated live round-trip and device validation are pending. The route does not clear/update `dateFinished` when moving away from `READ`. |
| Online progress synchronization | V | Native `GET`/`PUT /api/v1/app/books/{bookId}/progress`; focused progress/reader/audio tests and the clean issue-branch full automated gate passed on 2026-11-23 | EPUB CFI/href, PDF/CBX page conversion, and audiobook track coordinates are implemented; authenticated Grimmory status/progress round-trips and device validation remain pending. The clean-branch gate aggregated 1,561 JUnit tests across 146 XML files with 0 failures, errors, or skips; lint and debug/debug-test APK assembly succeeded. |
| Sessions, annotations, EPUB bookmarks | N | No enabled Grimmory implementation | Actions are explicitly unavailable. |
| Achievements, statistics, offline/background cache | N | No enabled Grimmory implementation | Capability flags and module behavior report unavailable/unsupported. |

## OPDS implementation checkpoint

Generic OPDS 1 support is implemented in the issue #406 worktree. `V` means source and focused automated coverage exist. The optional OPDS 1.2 OpenSearch path is implemented only for advertised same-origin descriptions and supported Atom result templates; Search is hidden when unavailable. Relation-based Book Detail → Series detail is implemented, with the target feed title authoritative; corrected-build device validation remains pending. Users have confirmed the directory-navigation UI and one supported acquisition download; exact server/device/build details were not supplied. Van Geaux also reported that OPDS covers eventually appear but load slowly, without enough environment or format detail to validate performance. Live feed/authentication, search, and broader download/device validation remain pending. The generic adapter supports anonymous Atom feeds and optional HTTP Basic authentication with OPDS-account credentials; no OPDS 2 or unverified server-specific extension is claimed. The same provider-neutral Atom transport also hosts a separate legacy CWA mode, which retains its provider ID and established profile/auth/download/local-progress identities.

| Function | OPDS status | Evidence / limitation |
|---|---:|---|
| Exact feed URL setup and provider profile | V | OPDS-specific profile matching preserves the configured URL; setup validation is covered by unit tests. |
| Legacy CWA profile selection and routing | V | Separate CWA provider ID remains selectable and resolves to legacy `/opds` behavior; new profile setup/device switching validation remains pending. |
| Legacy CWA Basic auth and saved session | V | Credentials remain in the encrypted profile-session store and are sent only to the configured same-origin feed; MockWebServer verifies Basic header formatting. Live sign-in remains pending. |
| Legacy CWA download/progress identity | V | Acquisition `fileId`, profile-scoped local storage, and local-progress preference/key format are characterized; retain/download/reopen behavior remains pending live validation. |
| Atom navigation and linked pagination | V | Atom parser/catalog tests cover nested navigation and server-provided `rel="next"` links. User confirmed the Home-entry-to-configured-root breadcrumb and hierarchical Back flow on `Lagrange-debug-202612151103.apk`; server/device identifiers were not supplied. Linked pagination still needs manual validation. See [`opds.md`](opds.md). |
| Publication metadata and acquisitions | V | Projection and MockWebServer tests cover common metadata, multiple acquisition formats, and bounded origin checks. |
| Publication covers | V | Projection and MockWebServer tests cover common cover-link parsing and origin checks. Van Geaux reported covers eventually appear but load slowly; exact server, device, build, and affected format were not supplied, so cover performance remains unverified. |
| Feed transport, Basic authentication, and redirects | V | MockWebServer tests cover feed/image/acquisition auth headers, 401/403 distinction, cross-origin redirect rejection, and unauthorized-feed handling. |
| Acquisition download and local reader | V | User confirmed one OPDS acquisition download works; exact server/build/device/format not supplied. Cross-format file integrity, offline reopen, and device reader behavior remain pending. |
| Generic OPDS feed authentication | V | Optional profile-scoped HTTP Basic credentials are implemented; live BookOrbit login and other authenticated-server validation remain pending. |
| Search | V | Optional OPDS 1.2 OpenSearch description and supported Atom result template, keyword encoding, Basic authorization, result mapping, continuation paging, hidden-when-unavailable UI, and same-origin rejection have focused automated coverage; live server/device validation remains pending. |
| Series navigation/detail | P | OPDS `rel=series` links are same-origin and preserve query targets such as `seriesId`; Series detail follows pagination and inherits missing membership. The target Atom feed title overrides a relation title matching the book title. JVM regression coverage and a live-server sample exist; the corrected build's device UI validation and exhaustive child-feed checks remain pending. See [`opds.md`](opds.md). |
| Authors, read status/progress sync, server-side rating | N | Not implemented by the generic adapter; server-specific extensions are outside scope. |
| OPDS 2 | N | Not implemented or claimed. |

Manual validation remains pending for corrected-build Book Detail → Series title/member-book rendering and pagination in the app, advertised and unadvertised OpenSearch behavior on live feeds, authentication and same-origin requests, search-result pagination, broader Android-device behavior, and OPDS cover performance. One supported acquisition download and directory navigation were user-confirmed and are recorded in [`opds.md`](opds.md); the 2026-11-30 cover report only establishes that covers eventually appear and load slowly, with no validated cause or performance result. The combined navigation/pagination function remains `V` because linked pagination has not been manually confirmed.

## Audiobookshelf implementation checkpoint

Audiobookshelf is integrated as a distinct provider backed by its own server contract. `V` means implementation and automated/source evidence exist; it does not mean authenticated live-server or user-device validation. The Audiobookshelf server repository is authoritative; Dexxicon is an integration example only. See the [integration notes](../providers/audiobookshelf/integration.md) and [manual checklist](audiobookshelf.md).

| Function | Audiobookshelf status | Endpoint/source evidence | UI/capability note |
|---|---:|---|---|
| Provider selection and profile routing | V | Distinct `audiobookshelf` profile ID and provider/module resolver branches | Provider switching, session restoration, and account isolation need live/device validation. |
| Server recognition and username/password auth | V | `GET /status`; root `POST /login` with `x-return-tokens: true`; authenticated `GET /api/me` returns stable user `id` used to derive profile account scope | API 35 composition tests cover login/scope persistence, identity-probe failure and cancellation cleanup, and profile-switch isolation; live sign-in remains pending. |
| Token refresh | V | Root `POST /auth/refresh`, `x-refresh-token` request header and token rotation | Automated auth coverage only; expired-session live recovery is pending. |
| OIDC / SSO sign-in | V | `GET /status` `authMethods`; root `GET /auth/openid` with app redirect and PKCE S256; root `GET /auth/openid/callback` with code, verifier, state, and captured session cookies | Shown only when the server reports `openid`. Automated contract and profile-isolation tests exist; live identity-provider/server and device validation remain pending. |
| Library discovery and book catalog | V | `GET /api/libraries`; `GET /api/libraries/{libraryId}/items` | Zero-based paging and audiobook/ebook metadata projection; live pagination pending. |
| Search, top-level Series/Author catalogs | N | No provider module implementation for these catalogs | Keep those surfaces hidden/unavailable; book-linked Series detail is a separate supported capability. |
| Home shelves, Currently Reading | V | Authenticated `GET /api/me/items-in-progress?limit=25`, `libraryItems`, `progressLastUpdate` | Server-backed Currently Reading is implemented and tested; it preserves cross-library identity and selected-library filtering. Live account/device validation remains pending. Other Home sections retain existing shared fallback sources and are not provider-owned. |
| Series detail and Book Detail neighbors | V | `GET /api/libraries/{libraryId}/series/{seriesId}?include=progress`; library items filtered by `series.<Base64(seriesId)>`, sequence-sorted | Connected API/UI tests cover library scope, member order, progress, capability independence, and adjacent navigation. Van Geaux confirmed the reported non-first-book previous/next behavior on 2026-12-19 with `Lagrange-debug-202612191912.apk` on Samsung SM-S931B / Android API 37; server label/item were not recorded. Broader manual boundaries remain pending. |
| Book detail, file metadata, and covers | V | `GET /api/items/{itemId}?expanded=1&include=progress`; upstream expanded `media.metadata` and file identities | Automated mapping/contracts exist; complete live metadata/cover behavior pending. |
| Audio online playback | S | `GET /api/items/{itemId}/file/{fileId}` | User confirmed Audiobookshelf online streaming; a selected M4B was previously confirmed to open the player on Samsung SM-S931B / Android API 37 with `Lagrange-debug-202612181125.apk` (2026-12-18). Exact server/build details for the streaming confirmation were not supplied in the latest update. The downloaded-M4B detail-screen retest remains pending. |
| EPUB/PDF reader routing | P | Selected detail file kind/format/file ID and local path or remote `GET /api/items/{itemId}/ebook/{fileId?}` route reaches shared Readium | User confirmed remote EPUB reading works, but did not specify build/server/device/item details. Local EPUB is preferred; PDFs remain local-only. Source/tests show remote open does not enqueue a managed download; that side effect is not separately user-verified. Server-saved locator restoration is unsupported. |
| Audiobook online progress and read status | V | `GET`/`PATCH`/`DELETE /api/me/progress/...` | Empty HTTP 200 is a successful write; `READ`/`UNREAD` map to finish/delete; live server read-back and player validation pending. |
| Selected media downloads | V | Audio `/api/items/{itemId}/file/{fileId}`; ebook `/api/items/{itemId}/ebook/{fileId?}`; authenticated account scope derives from `/api/me` stable `id` | Shared staged/profile-scoped transfer is implemented; API 35 tests verify scope and transport reachability, while transfer/storage behavior remains live/device-unverified. |
| Local Books catalog/offline audiobook playback | N | Local-books resolver explicitly rejects Audiobookshelf; already-downloaded EPUB/PDF may be opened from Book Detail through its local path | No Audiobookshelf Local Books listing or offline audio playback. |
| Sessions, annotations, bookmarks, ratings, achievements, statistics, provider cache management | N | No provider module implementation | Keep unavailable; do not fall through to BookOrbit. |

- The user confirmed Audiobookshelf online streaming, compact-player-first behavior, and remote EPUB reading; exact build/server/device/item details for the remote EPUB confirmation are not recorded. The separate downloaded-M4B detail-screen retest remains pending. Final source/test/build evidence is in the [integration guide](../providers/audiobookshelf/integration.md), and manual checks are in the [Audiobookshelf checklist](audiobookshelf.md). No download behavior or live progress read-back is claimed.

## Folder libraries implementation checkpoint

Local-folder and WebDAV source integration is implemented as a separate provider adapter. The following `V` statuses reflect source/module implementation and focused automated evidence only; local storage grants and live WebDAV authentication remain pending. On 2026-12-22, the user confirmed one scoped behavior on SM-S931B, build `2.3.2-issue-553-test.1` (versionCode 40): a downloaded EPUB with saved reading progress appeared in Currently Reading after the app was swiped away and reopened. This does not validate other reader formats or server-side progress sync. See the [folder libraries guide](../providers/folder-libraries.md) and [manual checklist](folder-libraries.md).

| Function | Status | Source/test evidence | UI/capability note |
|---|---:|---|---|
| Add multiple local/WebDAV sources as separate libraries | V | `LibrarySourceStore`, provider library/catalog modules, resolver and source-count tests | Add through the server/profile switcher; source metadata is independent. |
| Fixed book-folder browsing | V | Catalog projection regression covers directory-as-book layout and nested navigation; legacy JSON organization values are ignored | The add-source flow has no organization selector; existing source roots and credentials remain intact. |
| OPDS-style nested path navigation | V | Catalog navigation and nested-path projection tests | Back/breadcrumb behavior remains pending device validation. |
| Local SAF tree discovery and read access | V | `DocumentFile` adapter and Android source compilation | Persistent grant/revocation behavior needs device validation. |
| WebDAV PROPFIND and authenticated source scope | V | MockWebServer transport/XML tests and origin/path/credential-scope tests | Live Basic Auth and cross-source isolation remain pending. |
| EPUB/PDF/comic/audiobook file opening | V | Reader/download module mapping and Kotlin compilation | Format-specific live/device behavior remains pending. |
| Server-side progress/status/rating/annotation sync | U | Provider modules explicitly report unsupported behavior | Keep synchronization actions hidden or unavailable. |
| Offline metadata-cache management | U | Provider cache module reports unavailable | Do not reuse BookOrbit cache controls. |

## Blank target-server column template

When adding a target server, copy this column and replace `[TARGET]` with its provider name. Do not reuse another provider's status without verifying the new provider's contract.

| Module/function | Provider-exclusive? (`Y/N`) | [TARGET] status (`S/P/U/N/V/X`) | Endpoint/source evidence | Manual validation result | UI gating/notes/follow-up issue |
|---|---:|---:|---|---|---|
| Server selection and detection |  |  |  |  |
| Username/password login |  |  |  |  |
| OIDC/SSO login |  |  |  |  |
| Library discovery and selection |  |  |  |  |
| Book catalog, search, filters, and sorting |  |  |  |  |
| Home shelves and More/See all |  |  |  |  |
| Multi-library aggregation |  |  |  |  |
| Series catalog/detail and filters |  |  |  |  |
| Authors |  |  |  |  |
| Book detail/files/metadata/tags |  |  |  |  |
| Covers and catalog images |  |  |  |  |
| EPUB/PDF/comic/audio reading or listening |  |  |  |  |
| Preview and Go to read |  |  |  |  |
| Progress/status/session synchronization |  |  |  |  |
| Downloads and local books |  |  |  |  |
| Annotations, achievements, statistics |  |  |  |  |
| Cache/offline behavior |  |  |  |  |
| Server-change/profile isolation |  |  |  |  |

## Matrix maintenance rules

1. Add a row when a new provider-facing function or independent feature module is introduced.
2. Keep local-only modules, such as EPUB TTS, in the matrix but mark them `X` for provider columns.
3. Split a row when support differs by format, authentication method, screen, or lifecycle phase.
4. Record exact endpoint/source evidence separately from the manual validation result.
5. A provider can be marked `S` only after the provider module exists and the maintainer/user has completed the applicable manual checklist.
6. If a provider lacks a capability, keep the row and mark it `U`; do not delete it from the comparison.
7. Update the matrix when an issue adds a new user-visible function or exposes a provider-specific regression.
8. Keep unsupported UI actions hidden or clearly unavailable; a matrix status must match the runtime UI behavior.
