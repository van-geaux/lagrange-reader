# Roadmap

This document contains current project direction only. Historical work orders and dated implementation logs are preserved in [`docs/roadmap-archive.md`](roadmap-archive.md).

## Current status

- Release: Lagrange 2.2.0 was published as [`v2.2.0`](https://github.com/van-geaux/lagrange-reader/releases/tag/v2.2.0). See [`release-notes/v2.2.0.md`](release-notes/v2.2.0.md).
- Product direction: maintain Lagrange while expanding provider support beyond BookOrbit. BookOrbit, Komga, Kavita, Grimmory, and Audiobookshelf are the integration surfaces. Grimmory and Audiobookshelf live authentication/device behavior and successful live token refresh remain unverified; additional providers require a focused contract and validation plan.
- Current release capabilities include EPUB 3 read-along narration, BookOrbit OIDC WebView sign-in, immersive reader controls, audiobook speed/progress controls, grouped physical-file downloads, and client-side offline CBR/CB7 extraction.
- Grimmory now has a provider-owned OIDC module wired into the existing embedded sign-in flow; password login is unchanged. Live server/identity-provider and device validation remain pending.
- Audiobookshelf now has provider-owned OIDC/SSO sign-in, gated by its reported authentication methods and mobile redirect allow-list; username/password login is unchanged. Live server/identity-provider and device validation remain pending.
- Issue [#554](https://github.com/van-geaux/lagrange-reader/issues/554) adds local-folder and WebDAV libraries with independent sources, a fixed book-folder layout, and OPDS-like nested Library navigation. Source and automated verification are complete; live WebDAV, SAF-grant, and reader behavior still need device validation.
- Series and library bulk-download selection now use context-specific `Download series`/`Download library` actions, `Continue` confirmation actions, reachable bounded sheets, and expected aggregate download-size feedback ([#375](https://github.com/van-geaux/lagrange-reader/issues/375)); the user confirmed the final behavior.
- Download location selection now supports writable internal shared-storage folders and mounted SD-card folders through persisted Android system-picker access. New downloads use the selected folder's managed `Lagrange Reader/account-*` directory, while existing downloads remain in place; the user confirmed the selected-folder flow works.
- Multiple named accounts can now be saved for the same provider and normalized server URL, with profile-scoped local books, downloads, browser snapshots, and account state.
- Audiobook playback now prefers the provider's `medium=audio` cover endpoint, falls back to the generic cover, and preserves the square audiobook-cover presentation in compact and full players ([#311](https://github.com/van-geaux/lagrange-reader/issues/311)).
- Issue [#411](https://github.com/van-geaux/lagrange-reader/issues/411) is complete: custom audiobook notification refreshes call `NotificationManager.notify` after Media3's superclass update instead of calling `ServiceCompat.startForeground`. Focused instrumentation covered the notification-ID/object dispatch seam, and the user confirmed the fixed APK worked on Samsung SM-S931B for the reported backgrounded outgoing-WhatsApp-call scenario; this is not a claim that all call or audio-focus states were revalidated.
- MOBI, AZW, AZW3, and FB2 remain explicitly unsupported. Native AppAuth/Custom Tabs remains deferred until upstream mobile-redirect support is deployed.

## Active validation and follow-up

- Issue [#379](https://github.com/van-geaux/lagrange-reader/issues/379): the foreground lifecycle fix registers the audiobook session explicitly, routes notification refreshes through Media3, and forwards Java listener callbacks without Kotlin default-method delegation. The maintainer reports the previous fix appears to work; collect broader affected-device feedback on the rebased prerelease before resolving the issue.

1. [ ] Validate native AppAuth/Custom Tabs only after the upstream redirect and provider-registration prerequisites are available.
2. [ ] Validate [#118](https://github.com/van-geaux/lagrange-reader/issues/118) PDF links and unsupported-scheme fallback on a connected device or emulator; automated verification is complete.
3. [ ] Continue provider checklist validation when a provider module or server contract changes. Record user/device confirmation separately from automated checks.
4. [ ] Decide the next user-directed implementation item before opening new feature work.
5. [ ] Consider Android e-ink validation for [#25](https://github.com/van-geaux/lagrange-reader/issues/25) only when a suitable device is available; no minSdk change is currently recommended.
6. [ ] Treat broader offline archive extraction and optional device matrices as separately scoped follow-up.
7. [ ] Continue investigating issue [#378](https://github.com/van-geaux/lagrange-reader/issues/378), BookOrbit PDF progress from the web reader not always appearing on reopen; it remains unresolved in 2.2.0.
8. [ ] Investigate issue [#211](https://github.com/van-geaux/lagrange-reader/issues/211), an intermittent crash reported when starting a single-file BookOrbit download; obtain a reproducible case or logcat before fixing.
9. [x] Issue [#465](https://github.com/van-geaux/lagrange-reader/issues/465) is complete through [PR #475](https://github.com/van-geaux/lagrange-reader/pull/475). Tap-zone/swipe boundary navigation was user-confirmed on Samsung SM-S931B (Android 17/API 37); the enabled hardware volume-button boundary path was also user-confirmed working after the handoff, but device/build identifiers were not supplied. See [`CHECKLIST.md`](../CHECKLIST.md).

## Decision and documentation rules

- Use [`CHECKLIST.md`](../CHECKLIST.md) for active completion and validation status.
- Use [`docs/testing.md`](testing.md) for reusable automated and manual procedures.
- Use [`docs/architecture.md`](architecture.md), [`docs/providers/bookorbit/api.md`](providers/bookorbit/api.md), and [`docs/ui-ux.md`](ui-ux.md) for current contracts and guardrails.
- Record historical implementation detail in [`docs/roadmap-archive.md`](roadmap-archive.md), not in this active roadmap.
- Before changing roadmap priorities, confirm the product decision and update only the current sections.
