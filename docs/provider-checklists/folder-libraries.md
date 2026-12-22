# Local folder and WebDAV validation checklist

**Implementation status:** `V` means the source integration and automated coverage exist, while live/device validation remains pending. Do not treat this checklist as completed from JVM tests or APK assembly.

## Local folder

- [ ] Add a local folder and confirm Android's persistent read permission is granted.
- [ ] Add a second folder as a separate library; verify both appear independently in Library selection.
- [ ] Select each organization mode independently on different sources and confirm the choices persist after process restart.
- [ ] With **Series are folders**, open a nested series directory, verify supported books appear, and use breadcrumbs/Back to return to the parent and root.
- [ ] With **Each book is a folder**, verify a folder with multiple supported files appears once and Book Detail exposes those files.
- [ ] Open EPUB, PDF, CBZ, CBR, CB7, and a supported audiobook from the local tree where available.
- [ ] Revoke the folder grant or disconnect its storage and confirm the error is clear and source access can be restored by selecting the folder again.

## WebDAV

- [ ] Add a WebDAV root without credentials when the server permits anonymous access.
- [ ] Add a second WebDAV root with Basic authentication and verify credentials do not apply to another source.
- [ ] Confirm HTTP roots with entered credentials are rejected and no Authorization header is sent over plain HTTP.
- [ ] Confirm an unreachable server or invalid credentials are not saved as a source.
- [ ] Browse nested folders, use Back/breadcrumbs, and confirm a sibling path, external origin, or redirect target receives no source credentials; redirects are rejected before following.
- [ ] Open EPUB/audio remotely and PDF/comic through the available local materialization path.
- [ ] Confirm malformed XML containing a DTD/external entity is rejected by the Android platform parser test on the target API level.
- [ ] Confirm server-side progress, reading status, ratings, and offline metadata-cache controls are absent or explicitly unavailable.
- [ ] Confirm a WebDAV source remains usable after app process restart and that source credentials are restored without re-entering them.
- [x] User-confirmed: a downloaded EPUB with saved reading progress appears in Currently Reading after swiping the app away and reopening (2026-12-22, SM-S931B, build `2.3.2-issue-553-test.1` / versionCode 40). This confirms only the reported Home shelf behavior, not live authentication or server-side progress sync.

## Automated evidence

Current JVM coverage includes WebDAV path/XML/client behavior, source serialization, per-source folder organization, source/path URL-scope validation, folder catalog navigation/detail projection, and provider resolver identity. The Android platform parser security test has compiled but not been executed on a device/API level. Kotlin main, unit-test, and Android-test source compilation are separate gates. All other device and live WebDAV behavior remains unverified beyond the scoped user-confirmed shelf check above.
