# Local folder and WebDAV validation checklist

**Implementation status:** `V` means the source integration and automated coverage exist, while live/device validation remains pending. Do not treat this checklist as completed from JVM tests or APK assembly.

## Profiles and isolation

- [ ] In **Change Server**, add a local folder through **Local libraries** and a WebDAV root through **WebDAV**; confirm each opens its dedicated editor without a local/WebDAV mode selector.
- [ ] Add two WebDAV roots, including roots with the same URL but distinct source IDs; switch profiles and confirm each profile sees only its own source and credentials.
- [ ] Restart the app and confirm WebDAV profile identity, selected library, downloads, and reader state remain scoped to the correct source; remove one WebDAV profile and verify only its source and credentials are removed.
- [ ] Upgrade from the legacy folder-library profile with a selected WebDAV source and confirm migration opens the matching WebDAV profile without losing existing source/download/reader state.

## Local folder

- [ ] Add a root media folder and confirm Android's persistent read permission is granted.
- [ ] Open WebDAV from Server and confirm the source form starts below the status bar with a comfortable top gap.
- [ ] Add a second folder as a separate library; verify both appear independently in Library selection.
- [ ] Confirm folders containing supported files appear as one book, and nested folders remain navigable.
- [ ] Open EPUB, PDF, CBZ, CBR, CB7, and a supported audiobook from the local tree where available.
- [ ] Confirm embedded artwork from local EPUB/comic/audiobook files appears in Library, Book Detail, and Home when surfaced there.
- [ ] Revoke the folder grant or disconnect its storage and confirm the error is clear and source access can be restored by selecting the folder again.

## WebDAV

- [ ] Add a WebDAV root without credentials when the server permits anonymous access.
- [ ] Add a second WebDAV root with Basic authentication and verify credentials do not apply to another source.
- [ ] Confirm HTTP roots with entered credentials are rejected and no Authorization header is sent over plain HTTP.
- [ ] Confirm an unreachable server or invalid credentials are not saved as a source.
- [ ] Browse nested folders, use Back/breadcrumbs, and confirm a sibling path, external origin, or redirect target receives no source credentials; redirects are rejected before following.
- [ ] After completing a WebDAV download, confirm the matching format is marked downloaded in Library and Book Detail; confirm Downloads shows the verified local size and an undownloaded alternate format stays unmarked.
- [ ] Open EPUB/audio remotely and PDF/comic through the available local materialization path.
- [ ] Verify WebDAV sidecar and embedded covers for downloaded and undownloaded EPUB, CBZ, CBR, CB7, and audiobook files. Confirm unsupported embedded PDF covers do not trigger a full-book request; a separate image sidecar remains eligible.
- [ ] Confirm malformed XML containing a DTD/external entity is rejected by the Android platform parser test on the target API level.
- [ ] Confirm server-side progress, reading status, ratings, and offline metadata-cache controls are absent or explicitly unavailable.
- [ ] Confirm a WebDAV source remains usable after app process restart and that source credentials are restored without re-entering them.
- [x] User-confirmed: a downloaded EPUB with saved reading progress appears in Currently Reading after swiping the app away and reopening (2026-12-22, SM-S931B, build `2.3.2-issue-553-test.1` / versionCode 40). This confirms only the reported Home shelf behavior, not live authentication or server-side progress sync.

## Automated evidence

Current JVM coverage includes WebDAV path/XML/client behavior, bounded range transport and authorization scoping, source serialization (legacy organization values are ignored), fixed book-folder catalog/detail and sidecar cover projection, local SAF embedded CB7 extraction through Book and Home cover routes, exact-source/file completed-download projection into catalog, Book Detail, grouped format state and verified local size, provider resolver identity, range-only EPUB and 7z/CB7 extraction, offline local CB7 extraction, and the audio range-copy bridge. Embedded remote PDF extraction remains unsupported so the client never materializes the complete remote PDF; real WebDAV, audio-framework, and device behavior remain unverified beyond the scoped user-confirmed shelf check above. The Android platform parser security test has compiled but has not been executed on a device/API level. Kotlin main, unit-test, and Android-test source compilation are separate gates.
