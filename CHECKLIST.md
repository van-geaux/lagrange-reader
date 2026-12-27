# Lagrange Reader Checklist

This is the active completion and validation checklist. Historical work orders and dated verification logs are preserved in [`docs/checklist-archive.md`](docs/checklist-archive.md).

## Current release

- [x] Lagrange 2.2.0 is published as [`v2.2.0`](https://github.com/van-geaux/lagrange-reader/releases/tag/v2.2.0), with combined and ABI-specific APK assets.
- [x] Release workflow [run 45755847866](https://github.com/van-geaux/lagrange-reader/actions/runs/45755847866) succeeded and published the signed combined and ABI-specific APK assets.

## Current implementation status

- [x] BookOrbit browsing, cache-first offline fallback, downloads, progress/status synchronization, EPUB/PDF/comic reading, audiobook playback, server reading sessions, statistics, achievements, and EPUB image/TTS tools are implemented.
- [x] Grimmory OIDC sign-in is integrated through the provider-owned server-hosted OIDC module and the existing embedded flow; username/password sign-in remains available. Live Grimmory/identity-provider and device validation remain pending.
- [x] Audiobookshelf OIDC/SSO sign-in is integrated behind the server-reported `openid` capability, using a mobile redirect, PKCE S256, encrypted profile-scoped tokens, and `/api/me` verification. Username/password login remains available; live server/identity-provider and device validation remain pending.
- [x] Provider module separation is implemented for BookOrbit, Komga, Kavita, Grimmory, and Audiobookshelf; provider-specific behavior remains behind provider-owned modules and focused contracts. Kavita, Grimmory, and Audiobookshelf manual validation remains incomplete.
- [x] Grimmory is included in the 2.2.0 release as a distinct native `/api/v1` provider with profile/repository routing, authentication, stable account identity, catalog, and download modules; device behavior and successful refresh remain pending.
- [x] Grimmory's initial-library, remaining-library, and selected-library catalog refreshes route through the resolved `BookCatalogModule`; coordinator regressions verify the compatibility repository refresh is not invoked when that module is present.
- [ ] Finish auditing incomplete/alternate resolver composition and local compatibility-cache projections; authenticated device validation and successful live token refresh remain pending.
- [x] Issue [#554](https://github.com/van-geaux/lagrange-reader/issues/554) adds independent local-folder/WebDAV libraries with fixed book-folder browsing and nested Library navigation; focused automated verification is complete, while live/device validation remains pending.
- [x] Komga catalog filtering, format sorting, scoped Recommended results, local-reader fallback, download lifecycle projection, and supported format coverage are documented in [`docs/provider-checklists/komga.md`](docs/provider-checklists/komga.md).
- [x] EPUB 3 read-along narration, BookOrbit OIDC WebView sign-in, navigation-bar controls, audiobook speed/progress controls, and grouped physical-file handling are included in 1.5.4.
- [x] CBR/CB7 offline opening uses client-side RAR4/RAR5/7z extraction into a cached CBZ; MOBI, AZW, AZW3, and FB2 remain unsupported.
- [x] Multiple named profiles may use the same provider and normalized server URL; profile-scoped browser state, downloads, and Local books prevent local content from bleeding between accounts ([#305](https://github.com/van-geaux/lagrange-reader/issues/305)).
- [x] Audiobook playback prefers the `medium=audio` cover endpoint, falls back to the generic book cover, and renders the selected audiobook cover with its square aspect ratio ([#311](https://github.com/van-geaux/lagrange-reader/issues/311)).
- [x] Issue [#375](https://github.com/van-geaux/lagrange-reader/issues/375) adds reachable Series/library bulk-download selection actions, context-specific `Download series`/`Download library` labels, `Continue` confirmation actions, and expected aggregate download-size feedback. The user confirmed the final behavior on the Android device with `Lagrange-debug-202610312225.apk`.
- [x] Download location accepts writable internal shared-storage folders as well as mounted SD-card folders through the Android system picker. The selected folder and managed download location remain visible, persisted access is reused for new downloads, and existing downloads remain in place ([#308](https://github.com/van-geaux/lagrange-reader/issues/308)). User-confirmed manual validation covers the selected-folder flow; API 26–28 broad-permission behavior remains documented separately from the SAF grant.
- [x] Issue [#411](https://github.com/van-geaux/lagrange-reader/issues/411) audiobook notification refresh no longer starts foreground service state during custom updates: Media3's update runs first, then the notification is sent through `NotificationManager.notify` with Media3's default notification ID. The focused instrumentation dispatch assertion passed, and the user confirmed the fixed APK worked on Samsung SM-S931B in the reported backgrounded outgoing-WhatsApp-call scenario; broader call/audio-focus states were not revalidated here.

## Active validation

- [ ] Validate issue [#379](https://github.com/van-geaux/lagrange-reader/issues/379) on affected phones after the Media3 lifecycle fix: explicit library-session registration, supported notification refresh entry point, and complete forwarding of Java player-listener callbacks. Four focused lifecycle instrumentation cases passed on API 35; affected-phone pause confirmation remains pending. See [`docs/issue-379-playback-diagnostics.md`](docs/issue-379-playback-diagnostics.md).

- [ ] Validate native AppAuth/Custom Tabs only after deployed BookOrbit mobile-redirect support and provider registration are available. Do not describe the existing WebView flow as native AppAuth.
- [ ] Validate issue [#118](https://github.com/van-geaux/lagrange-reader/issues/118) PDF internal navigation, HTTP/HTTPS and `mailto:` external-handler opening, and unsupported-scheme fallback on a connected device or emulator. Automated verification is complete; device execution remains unverified.
- [ ] Re-run the applicable provider checklist when a provider-specific implementation or server contract changes. Keep automated evidence separate from user/device confirmation.
- [ ] Validate issue [#554](https://github.com/van-geaux/lagrange-reader/issues/554) on a device with local-folder grants and live WebDAV, including multiple sources, fixed book-folder browsing, nested Back/breadcrumb navigation, per-source authentication, Android XML parser security, and file-opening flows; see [`docs/provider-checklists/folder-libraries.md`](docs/provider-checklists/folder-libraries.md).
- [x] Issue [#465](https://github.com/van-geaux/lagrange-reader/issues/465) tap-zone/swipe paginated comic boundary navigation was user-confirmed on Samsung SM-S931B (Android 17/API 37) with `Lagrange-debug-202612052337.apk` (SHA-256 `e1713b3419b5a951c7aec832fbeaa890da19c3b1b5abf0e410326191161ebd15`).
- [x] The enabled hardware volume-button boundary follow-up for issue #465 was user-confirmed working after PR [#475](https://github.com/van-geaux/lagrange-reader/pull/475). Device/build identifiers were not supplied; automated JVM/emulator evidence is recorded in the PR.

## Active product follow-up

- [ ] Continue investigating issue [#378](https://github.com/van-geaux/lagrange-reader/issues/378), BookOrbit PDF progress from the web reader not always appearing on reopen; it remains unresolved in 2.2.0.
- [ ] Investigate issue [#211](https://github.com/van-geaux/lagrange-reader/issues/211), an intermittent crash reported when starting a single-file BookOrbit download; collect a reproducible case or logcat before fixing.
- [ ] Select the next user-directed roadmap or issue item before implementation; no new implementation scope is approved by this checklist.
- [ ] Keep MOBI, AZW, AZW3, and FB2 unsupported unless a conversion/support plan is explicitly approved.
- [ ] Treat broader offline RAR/7z coverage, additional device matrices, and Android e-ink validation for [#25](https://github.com/van-geaux/lagrange-reader/issues/25) as separately scoped follow-up.
- [ ] Keep provider-exclusive UI unavailable when the selected provider does not supply the required capability.

## Verification handoff

Before asking for manual testing:

1. Build the R8-enabled device-test APK with `assemblePerfR8`; keep `assembleDebug` unminified for IDE development.
2. Report the exact timestamped handoff APK path and filename.
3. Use the applicable procedure in [`docs/testing.md`](docs/testing.md).
4. Distinguish compiled Android instrumentation from instrumentation executed on a connected device.
5. Preserve unrelated worktree changes and review the complete diff.
