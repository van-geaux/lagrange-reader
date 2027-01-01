# Provider checklist template

Copy this file into this folder using the target server/provider name, for example `bookorbit.md` or `komga.md`. Keep one completed checklist per provider. The filename is the provider identity; the validation record inside the file identifies the exact server/build/device.

## Validation record

- Provider/server type: `Kavita`
- Server base URL: `Private Kavita test profile (URL not recorded)`
- App build/version: `Lagrange 2.1.2 debug`
- APK path: `/projects/bookorbit-android-issue-409/app/build/outputs/apk/debug/Lagrange-debug-202611101451.apk`
- APK SHA-256: `9c098509d3c2d2af1ebd321d9de83f030e75cc2e3f2ff6aba96468574a2d127a`
- Maintainer/requester: `Van Geaux`
- Device/emulator: `sdk_gphone64_x86_64 emulator, Android 15 (API 35)`
- Date: `2026-11-10`
- Account/library fixture: `Kavita test profile; Light Novel and Manga libraries`
- Result key: `[x] Pass for the scoped checks below; other checklist items remain unchanged`
- Evidence links/screenshots/logs: `/home/vangeaux/.hermes/cache/scratch/kavita-home-post-login.png`, `/home/vangeaux/.hermes/cache/scratch/kavita-manga-browse.png`

User/maintainer validation record:

- On 2026-10-29, the user reported that the latest Kavita audit APK works. The APK was `/projects/bookorbit-android-issue-343-home-rewrite/app/build/outputs/apk/debug/Lagrange-debug-202610291842.apk` with SHA-256 `646f283e8a883587aec58f67d80a04ae3e20cdf69184aab0ea8b2d23edbb53f3`.
- Device, Kavita server/library, exact manually exercised screens, and external evidence were not supplied. This confirmation does not mark additional checklist items as manually validated.
- On 2026-10-30, the maintainer verified Kavita `Secrets of the Silent Witch, Vol. 4` downloaded successfully to a user-selected SAF folder on Samsung SM-S931B / Android 17 over ADB (`100.90.237.107:45013`) using `Lagrange-debug-202610301648.apk` with SHA-256 `7fecacc03425c1ef6fb82bf0c715b6e9d4f542f630bb91fa1263c7b95adc4b29`. The user subsequently confirmed that the fix works. This validates the selected-folder EPUB integrity path for one Kavita file; it does not validate every Kavita format or the equivalent BookOrbit/Komga server payloads.

- On 2026-11-10, at Van Geaux's request, the maintainer installed `Lagrange-debug-202611101451.apk` (SHA-256 above) on the `sdk_gphone64_x86_64` Android 15/API 35 emulator and signed in to a separate Kavita test profile using credentials kept in `/projects/bookorbit-android/auth.env`. The existing BookOrbit and Komga profiles were left in place. Home displayed Continue reading and On deck content; Libraries → Browse showed 2 books / 2 series in Light Novel, then Load more completed at 13 books / 3 series. Switching to Manga showed 1 book / 1 series before Load more, then 11 books / 2 series at completion. This validates authenticated login, Home display for the observed shelves, selected-library catalog switching, and paging for those two libraries only. The emulator portion did not induce a per-shelf failure, inspect every Home shelf, browse every library, or validate physical-device behavior; the separate automated failure-test scope is recorded below. URL and credentials were not recorded.
- On 2026-11-10, the JVM `KavitaHomeShelfTest.homeShelfFailureDoesNotDiscardSuccessfulSiblingShelves` used a controlled MockWebServer: `/api/series/recently-added-v2` returned HTTP 503 while the successful On Deck and Recently Updated shelves still appeared. This is automated controlled-server regression evidence, not a manual/live Kavita failure test, and it does not change any manual checklist checkbox or status.
- Issue [#553](https://github.com/van-geaux/lagrange-reader/issues/553) reports that Kavita PDFs failed to prepare for Readium on Lagrange 2.3.1 (37), Kavita 0.9.2, Android 17 GrapheneOS; a downloaded PDF reportedly failed too. The file-backed reader fix is covered by focused JVM tests. On 2026-12-20, after the handoff of `Lagrange-debug-202612201805.apk`, the user said the fix works. The exact installed build, server, device, file, and online/downloaded/offline path were not supplied, so broader source-selection cases remain pending.

On 2026-12-20, after the R8 debug APK handoff for issue [#559](https://github.com/van-geaux/lagrange-reader/issues/559), Van Geaux reported that the Browse change works. The exact installed artifact, device, server/library, and individually exercised count/search/filter/jump-rail cases were not supplied, so this records the user confirmation without changing checklist checkboxes or matrix validation status.

On 2027-01-01, Van Geaux confirmed that issue [#629](https://github.com/van-geaux/lagrange-reader/issues/629)'s Kavita Home pull-to-refresh spinner fix works with `Lagrange-debug-202701011256.apk` (SHA-256 `3657d1f8d9f67f4fff44516d39f7ba0f2f03efae5a8a0f8fb60e5b72d671f8b7`). The device, server/library, and any additional exercised Home flows were not supplied. This confirms only that the deferred-catalog Home refresh spinner clears; it does not mark the broader Kavita Home shelves or provider checklist as fully validated.

Use these result markers for every item:

- `[x] Pass`
- `[!] Fail`
- `[-] Blocked / unavailable by provider contract`
- `[ ] Not tested`

For every failure or blocked item, record the observed behavior, expected behavior, provider response if known, reproduction steps, and whether the issue is provider-specific or shared UI behavior.

## 1. Server setup and authentication

- [x] The server URL input screen opens without a stale previous-provider label.
- [x] The server type selector is visible and offers the target provider.
- [x] Selecting the target server type visibly changes the selected state.
- [x] Entering the target server URL and continuing preserves the selected provider tag/profile.
- [x] Invalid, empty, redirected, unreachable, timeout, TLS, and HTTP-error URL states are understandable.
- [x] Returning to the setup screen preserves the URL and selected provider when retrying.
- [x] A configured server profile displays the correct provider type.
- [x] Switching from another provider selects the target adapter before login.
- [x] Switching back to this provider does not submit credentials through the previous provider.
- [x] Username/password login succeeds with valid credentials.
- [x] Invalid username/password produces a provider-appropriate error without crashing or logging out another profile.
- [x] Login loading, retry, cancellation, and Back behavior are correct.
- [x] Credentials are not visible in the URL, profile list, logs, screenshots, or ordinary local profile data.
- [x] OIDC/SSO entry point is present when supported by this provider.
- [x] OIDC provider discovery loads the expected providers.
- [x] OIDC provider selection, browser/WebView handoff, callback, cancellation, failure, and successful return work.
- [x] OIDC state/nonce/PKCE or provider-equivalent protections do not expose secrets and reject invalid callbacks.
- [x] Login resumes the intended destination after authentication.
- [x] Logout clears the provider session and does not delete device-shared downloaded media.
- [x] Session expiration returns to the correct provider login screen.

### Server-change navigation

- [x] Change Server is reachable from the intended app navigation entry point.
- [x] The configured-server list shows the correct display name, URL label, provider type, and active-server state.
- [x] Selecting another configured server updates the active profile before loading its data.
- [x] The app navigates to the correct login or Home destination for the selected server.
- [x] The previous server's Home, Library, Series, Author, Search, Local Books, and Book Detail screens are not reused for the new server.
- [x] Back navigation after a server change does not return to stale screens from the previous server.
- [x] A server change while a book is open exits or safely closes the previous reader/player session.
- [-] A server change while audio is playing stops or isolates playback according to the provider/session contract.
- [x] A failed target-server login preserves the previously usable server/profile and its navigation state.
- [x] Removing a non-active configured server returns to the correct server list without deleting unrelated local files.
- [x] Reopening the app after a server change restores the intended active server, not a stale previous profile.

## 2. Home screen

Validate each visible Home section. Confirm the section label, loading state, empty state, cards, cover/image state, metadata, ordering, and navigation.

- [x] Currently reading
- [x] On deck
- [-] Want to read
- [x] Recently added books
- [x] Recently added series
- [x] Recently updated series
- [x] Recently read books
- [x] Local books
- [ ] Any additional provider-specific Home section: `[name]`

For every Home section above:

- [x] The section loads data from the selected provider.
- [x] The section handles empty, loading, error, offline, and stale-cache states.
- [x] Cards show the correct title, author/series metadata, format, cover, and reading/download state.
- [x] Cards open the correct book or Series destination.
- [x] The section preview limit and ordering are correct.
- [x] The More/See all button is visible when the section has a complete destination.
- [x] More/See all opens the matching full section, not a different library or provider.
- [x] More/See all preserves the originating context when Back is pressed.
- [x] Paging or Load more works where present.
- [x] Refresh updates the section without duplicating or mixing records.

Cross-library Home behavior:

- [x] Home data aggregates books from all configured/visible libraries as intended by the provider.
- [x] A book present in multiple libraries follows the documented deduplication rule.
- [x] Series identity remains stable when member books come from different libraries.
- [x] Home aggregation does not show records from another server profile or provider.
- [x] Library changes do not incorrectly reduce an explicitly aggregate Home section.

## 3. Library screen

- [x] Library screen opens for the selected provider.
- [x] Library selection dropdown opens and lists all accessible libraries.
- [x] Selecting a library reloads the correct catalog.
- [x] Selected library state persists after navigation and app restart where supported.
- [x] Switching libraries does not display books from the previous library.
- [x] Books list loads the correct books, covers, metadata, pagination, and empty state.
- [x] Book list refresh works.
- [x] Load more/paging reaches the correct end of the catalog.
- [x] Offline/cached library behavior is correct.
- [x] Series grouping/collapse control is visible where supported.
- [x] Expanding a Series shows the correct member books in order.
- [x] Collapsing a Series hides its members without changing catalog results.
- [x] Series collapse state survives the intended refresh/navigation lifecycle.
- [x] Library bulk actions, if present, use only the selected library.

## 4. Filters and sorting

Test each filter independently, then test meaningful combinations. Confirm reset, persistence during navigation, empty results, paging, and server/provider correctness.

### Book-list filters: Library, Home More/See all, Search, and any book catalog screen

- [ ] Title text filter
- [ ] Author text filter
- [ ] Series text filter
- [ ] Genre text filter
- [ ] Read status: All
- [ ] Read status: Unread
- [ ] Read status: In progress
- [ ] Read status: Finished
- [ ] Format: All formats
- [ ] Format: EPUB
- [ ] Format: PDF
- [ ] Format: Audio
- [ ] Format: Comic
- [ ] Sort: Server default
- [ ] Sort: Title
- [ ] Sort: Author
- [ ] Sort: Series
- [ ] Sort: Date added
- [ ] Sort: Date updated
- [ ] Sort: Read progress
- [ ] Sort: Last read
- [ ] Sort: Format
- [ ] Direction: Ascending
- [ ] Direction: Descending
- [ ] Reset clears every active book-list filter.

### Series filters: Series screen and Series More/See all

- [ ] Series name/query
- [ ] Author
- [ ] Genre
- [ ] Library
- [ ] Completion: All
- [ ] Completion: Not started
- [ ] Completion: In progress
- [ ] Completion: Complete
- [ ] Sort: Name
- [ ] Sort: Book count
- [ ] Sort: Last added
- [ ] Sort: Read progress
- [ ] Direction: Ascending
- [ ] Direction: Descending
- [ ] Reset clears the intended Series filters while retaining no stale filter.

### Screen coverage matrix

- [ ] Home section More/See all uses the correct applicable filter set.
- [ ] Library book list exposes the applicable book-list filters.
- [ ] Search exposes the applicable search/book-list filters.
- [ ] Series screen exposes the applicable Series filters.
- [ ] Smart Scope screen, if supported, exposes and applies the documented filters.
- [ ] Author screen, if supported, exposes and applies the documented filters.
- [ ] Local books screen exposes only filters that make sense for local content.
- [ ] Filters never leak between screens, libraries, providers, or server profiles.

## 5. Series screen

- [x] Series screen opens from navigation.
- [x] Series catalog aggregates member books from all intended libraries.
- [x] The aggregate book count is correct.
- [x] The library filter filters the aggregate result after aggregation, rather than replacing it with the active Library screen selection.
- [x] Series identity, title, authors, formats, read count, and cover are correct.
- [x] Series thumbnail/cover loads with the provider's required authentication.
- [x] Series sorting and pagination are correct.
- [x] Series detail opens the correct member-book list.
- [x] Series detail orders books correctly by provider series number/order.
- [x] Empty, unavailable, offline, and partial-metadata Series states are understandable.

## 6. Author screen

- [ ] Author catalog opens.
- [ ] Author search/query works.
- [ ] Author names, counts, and images/metadata are correct where supported.
- [ ] Opening an author shows the correct books.
- [ ] Author book paging/Load more works.
- [ ] Author filters/sorting work where exposed.
- [ ] Author navigation does not mix providers or libraries unexpectedly.
- [ ] Unsupported author functionality is absent or clearly unavailable.

## 7. Reading, listening, preview, and navigation

- [x] Stream/open a supported EPUB online.
- [x] Open one supported Kavita PDF with the #553 fix. The user confirmed the fix works after the APK handoff; exact build, server, device, file, and source mode were not supplied. Manual validation of undownloaded-online versus offline-missing-file behavior remains pending.
- [x] Stream/open a supported comic online.
- [-] Stream/listen to a supported audiobook online.
- [x] Authentication headers/session handling work for every supported media type.
- [x] Preview opens without writing normal progress or incorrectly marking the book read.
- [x] Closing a Preview session resets its temporary location and does not overwrite the normal reading/listening resume position.
- [x] Go to read from Preview opens the normal reader at the expected location.
- [x] Reader controls, Back, Close, orientation change, backgrounding, and process recreation work.
- [x] Unsupported formats show an honest unavailable state.
- [x] Reader/player errors identify the affected provider operation.
- [x] Read/listen progress behavior matches the provider capability contract.
- [x] Provider-specific unsupported progress/session behavior is not represented as a false success.
- [x] Kavita EPUB PToC text bookmarks list, create, open, and delete against the active chapter; verify page-number-to-XHTML reading-order and `BookScrollId`-to-Readium selector mapping. (User confirmed the complete flow and mapping on-device on 2026-11-03; exact build, server label, device, and evidence location were not supplied.)
- [ ] Kavita bookmarks without a reliable mapped location fail visibly; title/note editing is not offered.
- [ ] Bookmark actions appear for normal Kavita EPUB reading, are absent in Preview, and remain unavailable for Komga. Preview/Komga visibility was not checked during the reported run.

### Lagrange ↔ target-server book progress synchronization

- [x] Opening a book with existing server progress restores the expected Lagrange reader/player position.
- [x] Opening a book with existing Lagrange-local progress does not silently overwrite newer target-server progress.
- [x] EPUB progress synchronization is verified, including chapter/resource and percentage behavior where supported.
- [x] PDF progress synchronization is verified, including page/index behavior where supported.
- [x] Comic progress synchronization is verified for each supported comic format.
- [-] Audiobook progress synchronization is verified for single-file playback.
- [-] Multipart audiobook progress maps to the correct book, file/asset, chapter, and playback position.
- [x] Read and unread state synchronization is verified independently from exact position synchronization.
- [x] In-progress, finished, and completion thresholds match the target server's contract.
- [x] Progress updates are sent at the documented event/interval/close points and do not require a false completion.
- [x] Progress updates are authenticated for the selected server and provider profile.
- [x] Offline progress is retained locally and queued/reconciled when connectivity returns, where supported.
- [x] Failed progress updates retry safely without duplicating or regressing the user's position.
- [x] Conflicting local/server progress follows a documented resolution rule.
- [x] Preview does not write ordinary book progress or change the saved resume position.
- [x] Changing server/profile does not upload progress to the wrong server or expose it in another profile.
- [x] Sign-out, server removal, and app restart preserve or clear local progress according to the documented retention contract.
- [x] Unsupported progress synchronization is clearly marked unavailable and does not appear as a successful update.
- [x] The target server's web UI/API reflects the validated Lagrange progress after synchronization.
- [x] Lagrange reflects a progress change made directly on the target server after refresh/reopen.

## 8. Downloads and Local books

- [x] Download a single supported book/file.
- [-] Download a multipart or multi-file book where supported.
- [x] Download progress is accurate and tied to the correct book/file.
- [x] Queueing multiple downloads preserves order and identity.
- [x] Background/screen-off download behavior works.
- [x] Cancel works for active and queued downloads.
- [x] Retry works after a failed download.
- [x] Interrupted downloads recover according to the provider contract.
- [x] Downloaded content is stored at the expected local path.
- [-] Audiobook download expansion is unavailable by provider contract; the UI must show an explicit unavailable result rather than a silent empty success.
- [x] Download metadata persists after process recreation.
- [x] Download status appears on the originating book and remains correct after reopening.
- [x] Local books screen lists completed local copies.
- [x] Local books shows correct title, author, format, file, size, and status.
- [x] Local books opens the selected local file offline.
- [x] Delete local copy removes only the selected provider/profile file and metadata.
- [x] Logout/server change does not unexpectedly delete device-shared downloaded media.
- [x] Downloads from another server/profile do not appear as that server's remote catalog records.

## 9. Book detail

- [x] Book detail opens from Home, Library, Search, Series, Author, Local books, and direct navigation.
- [x] Title, subtitle, author, series, number, description, publisher, language, release date, and other provider metadata are correct.
- [x] Book cover loads and uses the correct provider authentication.
- [x] Metadata remains stable after refresh and offline fallback.
- [-] Multi-file book/file selector opens when applicable.
- [x] Every physical file has the correct filename, identity, format, size, and availability state.
- [x] Selecting a file changes the intended reader/download target without losing the selection unexpectedly.
- [x] Book size tag is shown when known and says unavailable when genuinely missing.
- [x] File type/format tag is normalized and correct.
- [x] Download status tag is correct for not downloaded, queued, downloading, completed, failed, and local-only states.
- [x] The Mark as button opens the correct menu.
- [x] Mark as: Read
- [x] Mark as: Unread
- [-] Mark as: In progress / currently reading, if exposed
- [-] Mark as: Want to read, if exposed
- [-] Mark as: On deck, if exposed
- [-] Mark as: remove/clear status, if exposed
- [ ] Any additional Mark as action: `[name]`
- [x] Mark-as changes persist or report provider unavailability accurately.
- [x] Series button opens the correct Series.
- [x] Book-in-Series navigation shows the correct previous/next members.
- [x] Book-in-Series navigation respects the current provider/library/series context.
- [x] Available formats and downloaded formats are correct.
- [x] EPUB Image Library/image preview appears only when supported.
- [x] EPUB image preview loads the correct images, ordering, thumbnails, zoom/pan, dismissal, and offline behavior.
- [x] Non-EPUB files do not expose EPUB-only image-preview actions.

## 10. Cross-provider/profile isolation

- [x] Configure one provider profile each.
- [x] Switch A → B → A and authenticate through the selected provider each time.
- [x] The login label, endpoint behavior, auth method, and error messages match the selected provider.
- [x] Catalog, details, covers, progress, reader state, filters, and selections do not leak across profiles.
- [x] Provider-specific unsupported actions are not shown on the other provider.
- [x] Download records retain their originating server/provider/profile identity.
- [x] Removing a configured server removes only that profile entry and does not delete unrelated local media.
- [x] Failed target validation preserves the previously usable server/profile.

## 11. Resilience and accessibility

- [x] Loading, empty, error, offline, and stale-cache states are understandable on every tested screen.
- [x] Retry actions retry the correct provider operation.
- [x] Back navigation returns to the expected parent screen.
- [x] Rotation/recreation does not duplicate requests, playback, downloads, or reader sessions.
- [x] TalkBack/content descriptions identify provider selection, filters, More/See all, download, preview, reader, and destructive actions.
- [x] Buttons and controls have usable touch targets and remain reachable at the tested display size.
- [x] Long titles, missing covers, missing metadata, large sizes, and multiple formats do not break layout.
- [x] No password, cookie, API key, or private URL appears in screenshots, logs, or shared validation artifacts.

## 12. Issue-derived module checks

These checks were derived from repository issues and should be applied when the target provider exposes the corresponding capability. If the provider does not support a capability, mark it as `Blocked / unavailable by provider contract` rather than silently omitting it. Source issues include #1, #3, #4, #5, #8, #12, #20, #21, #37, #38, #42, #78, #79, #88, #90, #102, #104, #105, #106, #116, #122, #125, #127, #143, #146, #159, #165, #170, #182, and #195.

### Home sections and catalog navigation

- [ ] Each Home section uses the documented item limit and does not grow without bound.
- [ ] Each Home section's More/See all action opens the correct complete destination.
- [ ] Recently Added Series is based on Series metadata, not only recently added books.
- [ ] The Home Local Books shelf includes downloaded books that are not currently being read.
- [ ] Home section ordering, empty states, and provider-specific sections are correct.
- [ ] Library, Series, and Authors controls remain fixed while their catalog content scrolls.
- [ ] Jump-rail navigation lands on the correct card after fixed headers are applied.

### Refresh and additional catalog modules

- [ ] Pull-to-refresh works on Book Detail, Series, Authors, Local Books, Statistics, and Achievements where those screens exist.
- [ ] Refresh preserves the intended filter, sort, and scroll state.
- [ ] Repeated refresh gestures do not create concurrent duplicate requests.
- [ ] Refresh error/offline behavior retains the last usable data and remains recoverable.
- [ ] Smart Scopes are available under the Series menu when supported.
- [ ] Smart Scope selection, filtering, empty states, and navigation work correctly.
- [ ] Shelves are available when supported by the provider.
- [ ] Shelf browsing and bulk download preserve individual book identity and status.
- [ ] Unsupported Smart Scope, Shelf, Statistics, or Achievement actions are absent or clearly unavailable.

### Book Detail and format selection

- [ ] Every available format remains selectable from a multi-format book.
- [ ] Mixed-format and alternate file groups remain selectable.
- [ ] A downloaded format is automatically selected when opening a multi-format book, where supported.
- [ ] The selected format remains stable when opening Preview, Read, Listen, or Download.
- [ ] Available formats are shown on browse cards where supported.
- [ ] Format selection never changes the server, library, provider profile, or book identity.

### Download and Local Books lifecycle

- [ ] Remote, queued, active, failed, completed, cancelled, and local-only states are visually distinct.
- [ ] Queued downloads are not displayed as active `Downloading`.
- [ ] Downloads continue correctly when the app loses focus or the screen is locked.
- [ ] Active downloads can be cancelled without affecting unrelated downloads.
- [ ] Failed downloads can be retried and cleared without deleting the local book.
- [ ] Local Books shows active and failed download sections only when applicable.
- [ ] Active download counts match the actual scheduler state.
- [ ] A downloaded local file opens in airplane mode immediately after completion.
- [ ] Local deletion removes only the selected file and its related metadata.

### Reading, listening, and progress

- [ ] Previous/Next navigation remains within the current library and selected format.
- [ ] Format fallback behavior is correct when the same-format target is unavailable.
- [ ] Multipart audiobook playback follows the provider manifest/asset ordering.
- [ ] Selected-file playback starts at the selected file or chapter.
- [ ] Range requests, authentication renewal, resume position, and progress identity remain correct.
- [ ] EPUB 3 read-along narration is distinct from ordinary EPUB reading.
- [ ] TTS and publisher-provided narration are mutually exclusive.
- [ ] Preview mode does not create reading/listening progress or alter the normal resume position.
- [ ] Reader/player behavior remains correct after rotation, screen lock, backgrounding, and explicit close.

### Offline and local reader behavior

- [ ] Downloaded CBR/CB7 files open offline when supported.
- [ ] Invalid, encrypted, empty, traversal-containing, and resource-excessive archives fail safely.
- [ ] The original downloaded archive remains intact after extraction.
- [ ] Extraction results are reused only while the source archive is unchanged.
- [ ] Offline reader fallback does not make an unnecessary provider request.
- [ ] Cached Series Previous/Next navigation works offline.

### EPUB image preview

- [ ] Image Library works for online EPUBs by creating or using the required durable local copy.
- [ ] Configurable minimum image-size behavior is applied correctly.
- [ ] Image ordering, thumbnails, preview navigation, zoom, dismissal, and offline reopening work.
- [ ] EPUB image-preview state does not leak into another book or provider profile.

### Status and account lifecycle

- [ ] The complete Mark as menu is available from every applicable book context-menu surface.
- [ ] Each Mark as action updates the originating screen and related screens immediately.
- [ ] Logout closes the audiobook player and isolates account/provider state.
- [ ] Session expiry recovers through the correct provider login flow.
- [ ] OIDC logout and expired-session behavior are distinct from username/password behavior where required.

### Reader settings and persistence

- [ ] Reader settings persist per library where applicable.
- [ ] Reader settings survive reader close/reopen, process recreation, and app update.
- [ ] Reading-direction changes navigation behavior only and do not change typography or text layout.
- [ ] Preview uses a temporary location, while normal reading/listening preserves the expected resume location.
- [ ] Reader controls remain usable across supported screen sizes and orientations.

## 13. Final provider result

- [ ] All applicable items passed.
- [ ] All unsupported items are marked `Blocked / unavailable by provider contract` and documented.
- [ ] All failures have reproduction steps and evidence.
- [ ] Maintainer reviewed the result.
- [ ] User/reporter reviewed the result where user validation is required.
- [ ] Follow-up issues were created for confirmed failures.
- [ ] Provider support status was updated only after manual validation.

### Notes and evidence

`[Record failures, provider-specific exceptions, screenshots, server responses, and follow-up issue links here.]`
