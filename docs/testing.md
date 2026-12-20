# Testing

This document contains current verification gates and reusable procedures. Historical results, old APK paths, and dated validation logs are preserved in [`docs/testing-archive.md`](testing-archive.md).

## Evidence rules

- Report source/compile checks, JVM tests, lint, APK assembly, and connected-device execution as separate evidence.
- Compiled Android instrumentation is not executed instrumentation. If `adb devices -l` has no usable target, report device tests as unexecuted.
- Record exact test counts, lint findings, APK paths, freshness, device status, and remaining manual validation from the command output. Do not infer them from older reports.
- Use `assemblePerfR8` for every device-test handoff. It runs R8 and copies the minified `app-perfR8.apk` to `app/build/outputs/apk/debug/Lagrange-debug-yyyymmddhhmm.apk`. The `perfR8` variant is debug-signed but non-debuggable; use unminified `assembleDebug` for IDE breakpoints. Verify the R8 task and nonempty `app/build/outputs/mapping/perfR8/mapping.txt` when preparing a handoff.

## Automated verification

Run the narrowest relevant checks first, then the complete gate for the approved scope:

```text
./gradlew compileDebugKotlin compileDebugUnitTestKotlin compileDebugAndroidTestKotlin
./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest assemblePerfR8
```

Provider collection and catalog contract tests use MockWebServer fixtures rather than live provider accounts. They verify Komga collection/Read List discovery and book routes, Kavita collection/Want To Read resolution into series books, and complete Kavita unpaged index/detail expansion beyond the default page size. Run them with:

```text
./gradlew :app:testDebugUnitTest --tests com.vangeaux.lagrange.ProviderCollectionModuleTest
```

These tests verify the client-side endpoint and projection contract; they do not establish that a live provider server currently returns the fixture shapes.

Generic OPDS projection and navigation regressions use `OpdsCatalogModuleTest` and `AppCoordinatorTest`. The main-App navigation contract uses pure `NavigationState`, sitemap, modal-relation, breadcrumb, saver, and primary-direction tests, plus connected `BookOrbitAppInstrumentedTest` cases for breadcrumb nesting, repeated history entries, and shared header/system Back behavior. Run the focused JVM coverage with:

```text
./gradlew :app:testDebugUnitTest --tests com.vangeaux.lagrange.provider.opds.OpdsCatalogModuleTest --tests com.vangeaux.lagrange.AppCoordinatorTest --tests "com.vangeaux.lagrange.navigation.*" --tests com.vangeaux.lagrange.PrimaryNavigationAnimationTest
```

These JVM tests do not replace Android system-Back validation on a device or emulator. The relevant connected tests are:

```text
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.vangeaux.lagrange.BookOrbitAppInstrumentedTest#seriesDetailBreadcrumbUsesCatalogParentAndBothBackPathsReturnToSeriesList,com.vangeaux.lagrange.BookOrbitAppInstrumentedTest#modalRelationBreaksAtBookToAuthorButBackUnwindsTheExactHistory,com.vangeaux.lagrange.BookOrbitAppInstrumentedTest#repeatedSeriesAndBookVisitsKeepDistinctHistoryEntries
```

Run those connected tests on an emulator unless the user explicitly authorizes a physical device.

For issue #411's audiobook notification regression, run the focused connected test `AudiobookMediaNotificationInstrumentedTest#notificationPublisherRequestsManagerUpdate`. It verifies that the notification publisher forwards the notification unchanged with `DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID`; it covers the dispatch seam, not WhatsApp/call/audio-focus lifecycle simulation.

For the in-app release updater, verify both the normal release path and signer-mismatch fallback:

1. With an older official release signed by the pinned release certificate, trigger the update prompt or use About -> `Check for updates`. Tap `Download APK`; verify the signer check passes before download/cache activity, progress appears without opening a browser, and successful download opens Android's package installer.
2. With a debug-signed build, tap `Download APK`. Verify the signer mismatch warning appears at the top of the dialog, above the release notes and visible without scrolling, before any request or cache write; verify no new APK or `.part` file is created. The action should open the official GitHub release page instead of starting an in-app download.
3. Download the combined APK in the browser before switching. Back up important local data first. If Android rejects installation because the signing keys differ, manually uninstall the current copy and install the downloaded release APK; uninstalling deletes Lagrange's local data. The app must never uninstall itself.
4. Exercise the fail-closed `UNKNOWN` case through `ReleaseSignerCompatibilityTest` and the dialog instrumentation test: it must show the unknown-signer warning at the top of the dialog, above release notes and visible without scrolling, plus the manual release-page action; it must never start a download. `ReleaseSignerCompatibilityInstrumentedTest` verifies the installed debug package is detected as a signer mismatch through Android's PackageManager; compiled instrumentation alone does not prove device execution.
5. After a successful update, reopen Lagrange and verify cached APK/partial files for the installed or older versions are removed; canceling the installer should leave the newer APK available for retry.
6. On a fresh install where Lagrange is not allowed to install unknown apps, verify Android opens the per-app permission screen. Enable the permission, return to Lagrange, tap `Download APK` again, and verify Android's package installer opens.
7. Verify network/download failures show an actionable retry state, releases without the combined APK do not offer a broken download, and `Ignore` still suppresses the release.
8. Run `ReleaseApkInstallerCancellationInstrumentedTest#cancellingDuringDownloadAbortsRequestAndDoesNotHandoffInstaller` with its slow MockWebServer response. While the `.part` file exists, select `Ignore`; verify the dialog dismisses, the HTTP read stops promptly, the partial and staged APK files are absent, and no installer intent is sent. Back and outside-tap dismissal use the same cancellation callback.
9. Before staging or installer handoff, verify the downloaded APK package ID is `com.vangeaux.lagrange`, its `versionName` matches the selected GitHub release, and its single signer matches the pinned release fingerprint. Invalid, missing, multiple-signer, or mismatched metadata must discard only the new partial file, preserve any prior cached APK, and offer the official release page instead of installation. `ReleaseApkVerifierTest` covers the metadata decision; `ReleaseApkVerifierInstrumentedTest` exercises Android PackageManager parsing of an APK archive; `ReleaseApkInstallerVerificationInstrumentedTest` verifies rejection, cache preservation, and zero installer handoffs.

The release workflow compares the built combined APK's certificate fingerprint with `app/src/main/assets/release-signer-sha256.txt`. The release signer is expected to remain stable; a signing-key rotation needs a separately designed migration for already-installed clients, changing the pin and passing CI alone is not sufficient. Android's package installer remains the final authority on whether a downloaded APK can replace the installed app.

This requires a real older signed build and a device/emulator; parser tests, unit tests, lint, compilation, and debug APK assembly do not validate package installation or signing-key compatibility.

For release work, also verify the approved release assembly/workflow and the release asset naming policy. For PDFium packaging, verify the built APK is `arm64-v8a`-only, run `zipalign -P 16 -c`, and inspect packaged native libraries for `p_align=0x4000`. These checks do not replace connected UI tests.

## Issue #411 manual regression procedure

1. Build and install the timestamped R8-enabled debug handoff APK from the final worktree using `assemblePerfR8`.
2. Start audiobook playback and leave Lagrange backgrounded.
3. Place an outgoing WhatsApp call while playback/notification updates are active.
4. Confirm the audiobook notification update does not trigger a foreground-service-start exception and that the reported playback/notification behavior remains usable.
5. Record the device model, Android version, APK filename, and SHA-256. Treat this as physical validation of the exercised scenario only; do not infer that every WhatsApp call, audio-focus, or process-lifecycle state was revalidated.

The verified issue #411 handoff used `app/build/outputs/apk/debug/Lagrange-debug-202611111842.apk` with SHA-256 `9d41c90b6517d945eee66ec14e0dc7854fe78d4bf71ac7dc921f5af5f4475120`; the user confirmed it worked on Samsung SM-S931B.

## Debug APK handoff

1. Run `assemblePerfR8` from the final worktree; do not hand off the unminified `assembleDebug` artifact.
2. Report the exact generated timestamped path and filename.
3. Copy the same verified handoff APK to the main checkout when an issue worktree is used, then compare SHA-256 hashes before reporting both paths.
4. Use the applicable manual procedure below and distinguish user confirmation from assistant-side execution.

## Current validation priorities

### Provider switching and capability routing

On a connected device, switch between configured BookOrbit, Komga, Kavita, and Grimmory servers without restarting the app. Verify each provider rebinds its supported modules, audiobook playback opens only where supported, and unsupported providers show an explicit unavailable state instead of stale callbacks or empty success. Repeat after sign-out/server change and after process recreation.

Use [`docs/provider-checklists/komga.md`](provider-checklists/komga.md), [`docs/provider-checklists/kavita.md`](provider-checklists/kavita.md), [`docs/provider-checklists/grimmory.md`](provider-checklists/grimmory.md), and [`docs/provider-checklists/audiobookshelf.md`](provider-checklists/audiobookshelf.md) for provider-specific catalog, series detail/navigation, format, progress, download, authentication, and offline-reader validation. Use [`docs/provider-checklists/module-function-matrix.md`](provider-checklists/module-function-matrix.md) to confirm provider-exclusive actions remain unavailable when the selected provider lacks the capability.

### Generic OPDS setup and navigation

With a generic OPDS server and its exact feed URL, choose OPDS during server setup; verify Calibre-Web Automated is not offered as a new provider. On Home, confirm My Libraries lists the configured root feed's navigation entries and that selecting one opens its linked feed with a path back to the configured root. Tap the Root breadcrumb and verify the configured root feed opens, then enter the same Home entry again and press Android system Back: it should return to the configured root. From the root, Android Back returns Home. If the root feed advertises no navigation entries, verify the root catalog remains selectable. Open nested navigation entries and press Android system Back repeatedly: each press returns exactly one feed level. Verify a legacy saved CWA profile remains available without appearing as a new setup choice, and confirm other providers' library selection and Back behavior are unchanged. Record the server/provider, device/build, and each exercised route; JVM tests do not establish physical system-Back behavior.

### Reading Home and library shortcuts

Main-App navigation regression procedure:

1. Open Book → Series → Book and a repeated Book → Author → Book → Author chain where the provider exposes those links. Confirm each visit changes Back behavior and that repeated visits do not overwrite the previous entry's scroll/query/content state.
2. Verify the top-left arrow and Android gesture/Back both return to the exact previous visit. At Home, Libraries, Search, and Me roots with no overlay or nested catalog path, Back is not intercepted by the browser.
3. Confirm breadcrumbs show the real page path, first modal type tag, and content names. Legal chains (`Author → Series → Book`, `Series → Book`, `Collection → Series → Book`) omit later type tags. From `Author → Book → Series` or `Collection → Book → Series`, confirm the preceding Author/Collection survives while the invalid Book parent is omitted. An unsupported chain with no legal ancestor, or an extension that would repeat a modal kind, starts a fresh chain without changing Back order.
4. Confirm clicking any primary navigation button starts a fresh root entry: nested paths, search text, scroll positions, and transient page/modal state from the previous visit are not restored. Confirm switching server/profile/session removes every account-scoped modal while keeping page entries.
5. On tablet, confirm the rail stays visible outside the modal content surface and does not participate in the Back stack.
6. Open `Me → Options → Playback → Android Auto` and confirm the breadcrumb contains every canonical page segment. Press Back or the header arrow repeatedly, including during an unfinished transition, and confirm every pop keeps its return animation and restores the preceding path one level at a time.

With an active book and populated shelves, open Home from the bottom bar. Check that Now Reading and Also in progress appear above My Libraries, with no recommendation shelves on Home. Tap a book to open Book Detail, then press Back to return to the same scroll position. Confirm the Home title sits close to “Your reading room” while later shelf spacing remains unchanged. For My Libraries artwork, verify that enabling Reduce Motion alone or selecting the Colour e-ink theme alone shows the bookshelf placeholder without rotating/loading cover artwork; with both settings off, verify cover artwork can load and the existing rotation behavior remains. Tap a tile in each mode and confirm it still opens the selected library. In Libraries, confirm the title/library row is closer to the Recommended/Browse tabs; select Recommended, then tap Libraries in the bottom navigation or rail and verify Browse is selected by default. Confirm Recommended remains selectable and scoped to the selected library. Swipe across the wide library cards and tap a different library to verify it opens that library’s Browse tab. Verify More does not list Discover and the library tiles are available with no reading progress. With Reduce Motion off, select Colour e-ink and confirm bottom/rail page changes, subpage entry/return, tab switches, and jump-rail jumps update immediately without slide, parallax, or scroll animations; switch to another theme and verify navigation animations return.

### Book Detail primary actions

Open an unread EPUB and confirm the labeled Read action shares one row with icon-only Preview, Download, and Mark as controls when those actions are available. Verify each icon has a useful TalkBack name, Preview opens Preview, the download control starts/cancels the applicable transfer, and Mark as opens the provider-supported status choices. Confirm the three-dot button is absent when no overflow text actions are available and appears for local deletion, update, or cancel actions. When audiobook session history is eligible, confirm its History icon appears in the action row, not inside the three-dot menu. While a download is active, confirm its progress text and bar are directly beneath the action row, with no intervening metadata or series controls. Repeat with an audiobook, a downloaded item, a provider with limited status capabilities, and a narrow window or larger font scale; state-dependent actions and overflow actions must remain reachable without overlap.

### Settings and reader options

Verify Settings contains Appearance, General, Playback, Library, Downloads & Offline, Network & Sync, and Permissions without duplicate About or Account & Server entries. Open Playback and verify `Open full audiobook player by default` is enabled by default. Turn it off and confirm starting an audiobook from Home Continue, Series Continue, and Book Detail Play opens the compact dock; turn it on and confirm each opens the full player. Confirm the compact player can still be explicitly expanded, and seek confirmation/interruption controls remain together with speed scaling and Android Auto. Open Network & Sync and verify background refresh remains there. Change a library reader preference and confirm it remains scoped to that library after reopening.

Open the in-reader options root for EPUB, PDF, and comics. Confirm the root has no `Continue reading` or `Close book` action and no Typography/Appearance group; verify Back and tapping outside dismiss it, while the separate reader-chrome close action remains available. Open Typography and Appearance from their dedicated reader controls and confirm each sheet shows only that category, with no reader-exit actions. EPUB Typography exposes text, margins, and typesetting controls; PDF and comic Typography expose their page-gap controls. The EPUB root retains its EPUB spread controls; the PDF root exposes layout, `Remove gap between pages`, and color-inversion controls; the comic root exposes CBR/CBZ layout and comic spread controls. Confirm changes apply live and persist after closing/reopening the reader. In the EPUB reader, verify the per-library `Show page progress`, `Show time and battery`, and `Show current chapter` options are independent and persist after closing/reopening the reader. Use the EPUB footer regression procedure below to verify renderability, responsive arrangement, footer height/reserved space, and controls/options layering. With a library that has no saved reader settings, confirm the secondary rows default off with phone layout and on with tablet layout; then change each toggle and confirm the saved per-library choices do not change when tablet layout mode changes. For paginated PDFs, confirm the gap option defaults off, is enabled only for paginated layout, and changes only the native PDFium page spacing. Confirm Readium/PDFium retains ownership of page rendering, zoom, swipe gestures, page snapping, animation, and landscape behavior. Confirm no custom facing-page pairing or custom swipe-axis behavior appears. Confirm continuous PDFs retain their page-gap control and native vertical layout. For a PDF with a white page, enable `Invert PDF colors` and verify every page pixel inverts uniformly, including text-only pages and pages containing images, while reader controls and overlays remain readable; disable it and verify the original colors return. The feature intentionally does not distinguish text from images, because content-aware inference would require a separate out-of-scope page-analysis method.

Verify `Immersive reading: hide navigation bar` persists and applies to EPUB, PDF, and comics. When disabled, content, progress, and reader menus remain above the visible Android navigation-bar inset. Audiobook behavior is unchanged.

For Downloads & Offline → Download location, first verify the default app-private location is shown. Choose a writable subfolder under internal shared storage, accept Android's folder-access prompt, and confirm the selected folder name and available space remain visible after leaving and reopening Settings. Download a book and verify the completed file appears below the managed `Lagrange Reader` folder for the active account. Repeat with a mounted SD-card subfolder when available. Confirm existing downloads remain in their previous locations, and that Android 8–9 uses the persisted folder grant for this flow rather than requiring a separate broad storage-permission prompt. On Android 11 and newer, choose a permitted subfolder instead of the storage-volume root or `Download` root.

### Library responsive layout

On the Library screen, verify the Library title sits close to the Recommended/Browse tabs and the book/series count sits close to the Browse heading. Keep the count beside the tabs only when their measured widths fit on one row; otherwise place it below. Verify Filter/Sort use icons whenever the full heading and action cluster do not fit, and show text labels only when they do, including with larger system font scales. Confirm Filter and Sort remain immediately before the three-dot trigger. The Download library, Collapse/Expand series, and Delete local books actions must be absent before opening the trigger and available only in its popup. Confirm the heading uses the remaining width and truncates with an ellipsis only when needed.

With an incomplete catalog, navigate to Library → Browse and select a nested feed/path. Verify the `More books are available` notice and `Load more` action share a row below the filter toolbar, with `Load more` aligned to the notice's right. Confirm the Filter and Sort controls remain visible and tappable, the Load more action does not overlap the toolbar at narrow widths or larger text scales, and its callback continues loading the catalog. The notice/action row is hidden while catalog sync is active and after completion.

### Download and offline lifecycle

On Home, Library, Search, Series, Authors, Genre, and Local books, verify:

- remote idle books show `Download local`;
- active transfers show `Cancel` and progress;
- failed transfers show `Retry` and `Clear`;
- downloaded books expose `Delete local`;
- Local books shows active/failed Downloads rows only when needed;
- for Komga, Library → Browse shows paginated books from the selected library rather than Series cards, More → Series remains visible while the initial Library catalog is deferred, and tapping a letter represented beyond the first Series page opens the target page without walking through all preceding Series pages;
- for Kavita, Library → Browse starts a complete selected-library scan automatically while keeping initial cards visible; verify all books/counts and full-library search, filters, and jump-rail data after completion without tapping `Load more`, and confirm a failed scan retains partial cards without marking the catalog complete;
- for series/library bulk downloads, verify the selection sheet uses `Download series` or `Download library` as its primary action, shows the selected file count with the expected aggregate size, and the subsequent confirmation uses `Continue` before dispatch;
- `Clear` and `Clear all` remove failed state without cancelling active transfers;
- force-closing during a transfer restores a failed row with `Retry` and `Clear`;
- a failed first download stays out of Local books;
- a failed update preserves the previous local copy and exposes `Update local` plus `Delete local`;
- a downloaded book with missing source-version metadata does not offer `Update local` solely because the catalog version is unknown, while a strictly newer comparable source version does;
- in Book Detail, a direct trash action replaces More when Delete local is the only trailing action; when Update local or Cancel update is also available, More retains Delete local.
- after a completed Kavita download, refresh while online and confirm the book remains downloaded; disable network access and open it from Home, Browse, and Local books using the retained local copy;
- for Kavita PDFs, open an online PDF that is not already downloaded and confirm Readium opens it from a readable local file and a managed download is recorded; reopen the completed local copy while online and offline; if no completed local copy exists in an explicitly offline open, confirm no server request/download starts and an unavailable-offline error is shown;
- for Kavita, mark one book read and then unread; confirm only that book changes, its progress resets, and the action succeeds without the series-scope error.
- for Kavita, open a previously visited Book Detail with network access disabled; confirm the cached metadata shell opens, the selected file identity remains correct, and a completed local copy remains available.
- for BookOrbit, download two adjacent comic volumes in one series. Open each from Local books through Book Detail → Read and confirm its displayed content is the selected volume, then disable network access and reopen both to verify each uses its matching local copy.
- for Kavita, switch between two profiles that use the same server or server origin; confirm the active profile's JWT/cookie is the only session used, and that restoring one profile cannot authenticate requests as the other.
- for Kavita background cache warming, verify each continuation advances one catalog page and does not restart a complete-library scan; confirm a server/profile change stops the old worker without writing into the new profile's cache.

For book and series catalogs with multi-column vertical grids, compare square-only rows, portrait-only rows, and mixed rows: square-only rows should advance at square-cover height, portrait-only rows should retain portrait proportions, and mixed rows should match the tallest tile. Confirm horizontal shelves retain portrait slots and bottom alignment, including for square-cover items.

For book thumbnails on Home, Library, Search, Series, Authors, Genre, and Local books, verify that an untouched unread book shows a small yellow folded-corner marker at the top-right of its cover. Books with any reading progress, books marked read, and missing-server books must not show the marker. Confirm the marker does not change thumbnail dimensions, obscure the missing-book overlay, or become a separate click target, and that accessibility semantics identify the book as unread.

- Download EPUB, PDF, CBZ, CBR, and CB7 samples. Reopen valid local files with the network disabled. Connected CBR/CB7 should use server page extraction; downloaded CBR/CB7 should use the client-side RAR4/RAR5/7z extractor. For a Kavita EPUB downloaded into a user-selected SAF folder, confirm a file whose stream contains a stored directory data descriptor still promotes only when `META-INF/container.xml` is present, while an invalid archive remains failed. Unsupported ebook formats must show the explicit unsupported-format state. Confirm no partial file is promoted after cancellation or failure.

### Reader and media regression checks

When the affected scope requires it, verify normal versus Preview launch isolation, exact normal resume, Preview starting without persisted progress, progress on close, offline local fallback, orientation lock, keep-awake, themes, accessibility, and large-text behavior.

For normal EPUB reading, exercise `Show page progress`, `Show time and battery`, and `Show current chapter` independently. With page progress off but time/battery or an available chapter title on, confirm only selected renderable rows appear; the footer remains visible when any row is renderable and disappears when none are. Confirm the page-progress row stays absent while controls or options are open, and that those layers remain above any visible footer. Verify footer height and reserved content space follow the displayed rows, and opening controls/options does not change reading geometry. At narrow widths, multiple items use separate rows and the chapter row is omitted before time/battery when width requires; on a sufficiently wide tablet, all enabled items share one horizontal row. The chapter row stays absent until title data is available, and page progress stays absent until position data is ready. With page progress as the only enabled row, background the app and return without force-stopping it; confirm the footer and its 30dp reservation remain visible without opening controls or turning a page. Automated coverage: `EpubReaderStatusLayoutTest`, `ReaderFooterPresentationTest`, `EpubReaderProgressFooterInstrumentedTest`, and `ReadiumEpubOpenInstrumentedTest#centerTapOpensLightweightReaderChrome`.

For EPUB, PDF, and comic readers, Preview replaces the normal footer with a compact tap-to-enable banner in the existing reserved slot, including when ordinary page progress is disabled; EPUB Preview uses a one-row footer height. The banner retains its primary-container surface, groups its label and live reading percentage, and includes page progress only when it fits on one line. The top status/header layout stays unchanged. The independent row options and row-derived layout apply only to normal EPUB reading; normal PDF and comic footer behavior is unchanged. The audiobook Preview card remains separate with its existing layout and pause behavior.

For the lightweight reader controls, verify the Light/Dark icon button switches modes directly and its accessible action/state descriptions update. When narration is available and the actions fit inline, confirm the order is Chapters, Listen, Typography, Appearance, and Listen uses the RecordVoiceOver icon with the accessible label `Listen to narration`. When overflow is needed, confirm the toggle stays immediately before More, Typography and Appearance are labeled there, and no Light/Dark entries remain in the menu. When all actions fit, More is absent rather than opening an empty menu. Also verify that the EPUB Chapters control stays visible but disabled with zero or one usable TOC entry, is enabled with multiple usable entries, and that the comic Pages control stays visible but disabled while page-progress navigation remains available. Confirm the PDF page-list control remains enabled. For an EPUB with hundreds of chapters, confirm the right-side stepper shows the localized chapter label and compact current/total count on separate lines, the count fits in the narrow rail, the combined accessible description remains available, and the page counter and footer summary content remain unchanged.

|- For continuous EPUB mode, open a reflowable EPUB with multiple spine resources and verify the page is one uninterrupted vertical stream across resource boundaries. Automatic section navigation is on by default; turn it off and verify upward/downward pulls at section boundaries move only after the pull, in both directions, with the previous section restored at its end. Toggle the setting while reading and verify the exact locator is preserved. Verify configured tap zones, confirm app-owned horizontal margins follow the same setting as paginated mode, including zero, and distinguish any remaining EPUB-authored spacing; verify chapter selection, volume-button movement, font/theme/spacing changes, exact resume after rotation and reopen, and locator/progress updates across chapters. Confirm paginated EPUB and fixed-layout EPUB still use the legacy navigator. The experimental continuous route does not expose EPUB narration/TTS or text-selection actions; switch back to paginated mode to verify those remain available.
- For continuous comics, enable the per-library continuous layout and open a middle book in a series with readable adjacent books. Verify same-series books appear in deterministic reading order in one vertical stream, the selected book/page is the initial position, and each book's progress is recorded against its source. With automatic navigation on, scroll forward until the next book becomes active, tap the center to open reader controls, and verify the title shows the active volume; verify transition rows touch adjacent comic pages without an external gutter; verify each automatic transition panel has symmetric viewport-relative vertical padding, at least 50dp per side and growing to at most half the reader viewport combined (the minimum takes precedence below 200dp), while the configured page gap remains between ordinary adjacent pages and spacing within each heading group is unchanged; then close the reader and confirm each completed source reaches its final page, its provider status becomes Read after successful progress sync, and it remains Read after a server refresh; the active book retains its own progress. Rotate while the stream is displaying a different source from the originally selected book and verify the active book/page plus accumulated per-book progress survive recreation. Scroll backward across a boundary and confirm it does not falsely mark the volume being left as complete. Turn automatic navigation off and verify ordinary boundary scrolling does not open adjacent sources; pull down at the top or up at the bottom to request the previous/next book, and confirm a dialog names that volume before any source or progress change. Cancel and verify the active book/page/progress remain unchanged; confirm and verify the target opens at its correct boundary page and the reader now displays only that book and the lightweight controls show its title, with no direct scrolling back into the book just left; returning to either previously visited book still requires its own pull and confirmation. At the series ends, verify a pull shows the no-adjacent-book notice and stays on the current source. Confirm a missing or unreadable adjacent book is skipped without blocking the selected book, and that failed discovery is retried at a later boundary. Confirm Preview and paginated layouts do not load adjacent books. For a locally downloaded selected volume, verify its first page appears before remote adjacent-page metadata is requested; then scroll toward each boundary and confirm adjacent sources load in order without losing the selected page or per-volume progress. Verify the setting is on by default, is available only for continuous EPUB/comic layouts, and persists per library. Verify Previous/Next book and ordinary paginated comic behavior remain unchanged. In continuous mode, confirm the content-height transition row appears between books with direction-appropriate finished/next or previous/current labels stacked together in reading order with a small inter-group gap; confirm the row does not occupy a full viewport. Confirm the transition does not change page counts, saved progress, resume position, or navigation.
- For cross-volume continuous EPUB navigation, enable continuous layout and Automatic section navigation, then open a multi-volume series and scroll to the end of a volume. Confirm the adjacent volume opens automatically at its beginning and that the outgoing volume progress is retained. Scroll backward from a later volume start and confirm the previous volume opens at its end. Use chapter selection or a saved locator to jump directly to a final/first resource and confirm it does not hand off until the reader approaches that boundary by scrolling. Verify the first/last series boundaries do not hand off, resume survives rotation/reopen, and Preview, paginated EPUB, PDF, and comics remain unchanged. For offline coverage, ensure both adjacent volumes are downloaded; when the next volume is absent, confirm no handoff or download starts.
- For EPUB, verify chapter/page navigation, continuous active-resource seeking, text size, margins, reading direction, custom/accessibility fonts, image handling, and optional read-along narration. When Android TTS is available, long-press a word and a sentence, choose `Listen from here`, and confirm playback starts at the selected word/sentence rather than the chapter beginning; on EPUB 3 media-overlay books, confirm `Play narration` remains a separate action. Open TTS settings during playback, confirm the Voice selector lists only voices compatible with the EPUB language, selecting a voice changes subsequent speech, the choice persists after reopening the reader, and `Default Android voice` clears the override. Force a selected voice failure and confirm playback stops, the failed override is cleared, the player returns with `Default Android voice` selected and paused, the reading locator is preserved, and no automatic speech starts until Play is pressed. Confirm network-dependent voices are identified and the existing missing-voice-data action opens Android voice installation. With a third-party Android TTS engine that reports unsupported voice metadata (for example, quality 0), verify a warning appears before speech starts. Confirm `Continue` preserves the selected engine and voice and starts speech only after acceptance; `Cancel` closes TTS without closing the EPUB reader. Verify ordinary supported voice metadata does not show the warning, and that media-session Play is unavailable while the warning is pending. Verify read-along speed changes apply immediately through the five adjustment controls and that `Apply` is disabled. Verify TTS speed and pitch apply immediately, custom punctuation pauses are hidden by default and appear only after enabling the switch, and punctuation/lock-screen changes require `Apply`. Verify `Prefer server progress when reopening` is off by default, persists per library, keeps the exact local locator when off, and when enabled follows clearly newer server progress without moving backward or treating this device's own progress write as another-device progress. Repeat once in Preview and confirm the listen actions are unavailable. For PDF and comics, verify page navigation, progress, links where applicable, layout modes, page gaps, and reader chrome. For audiobook playback, verify compact/full players, chapters, seeking, speed, sleep timer, session history, notification controls, backgrounding, screen lock, audio focus, and process/task recreation.
- On BookOrbit, open an EPUB, move to a saved mid-chapter point, and add a bookmark at the current CFI. Move elsewhere in the same chapter before selecting the bookmark, then use `Open` and verify the saved point or range CFI resolves through its text context and returns to the saved location rather than the chapter start. With repeated or otherwise ambiguous matching text, verify the reader uses the bookmark's snapped progression fallback; if no usable target can be resolved, verify the reader restores the location held before opening the bookmark. Also verify the bookmark control lists records for the active file, edit title/note (including clearing the note), delete with confirmation, and persists after reopening the reader. Repeat creation at the same CFI to confirm there is no duplicate live entry. Disable network access and confirm bookmark actions fail visibly without local success or queued mutations. Confirm the control is absent in Preview and on Komga.
- On BookOrbit, verify the reader-dialog theme independently from the rendered page: open the bookmark list, actions, create/edit forms, and delete confirmation in Light, Dark, and OLED; verify rows and editable actions still follow provider capability, blank titles are rejected, and Cancel/Back/outside tap do not mutate bookmarks. Trigger the TTS privacy notice in each theme; verify the title/message contrast is readable, Cancel or dismissal does not acknowledge or start speech, and Continue acknowledges once and starts the selected TTS request. Open the Listen choice dialog with both TTS actions available in Light, Dark, and OLED; verify its surface/text follow the selected reader palette, and Cancel/Back/outside dismissal leaves playback unchanged. Also verify the TTS player card and its Settings/Voice dialogs follow the selected reader palette in Light, Dark, and OLED, independently of the app theme; verify the rendered EPUB page and separate media-overlay narration controls are unchanged.
- On Kavita, open a downloaded EPUB and verify PToC bookmarks list/create/open/delete for the active chapter, including mapping Kavita's page number to the corresponding XHTML reading-order resource and `BookScrollId` to the saved Readium structural selector. Confirm an unmappable location fails visibly, title/note edit actions are absent, Preview does not expose bookmarks, and the action is absent on Komga.

- Automated coverage: `VolumeButtonNavigationTest` (JVM) plus connected `ReadiumComicOpenInstrumentedTest#paginatedVolumeButtonsShowConfirmationAtEitherBoundary` and `ReadiumComicOpenInstrumentedTest#paginatedVolumeButtonsKeepInteriorTurnsAndRespectDisabledOrMissingNeighbors` cover direction/reverse mapping, both boundaries, interior turns, disabled-setting passthrough, and a missing readable neighbor. These tests do not replace physical-device validation.
- For a paginated comic in a multi-volume series, turn backward from the first page and forward from the last page using outward tap-zone turns, predominantly horizontal swipes, and enabled hardware volume buttons; repeat on single-page and unfolded two-page spreads when available. Verify a confirmation names the adjacent readable volume; cancel and confirm the same book/page remains open, then confirm and verify navigation. Repeat in both directions with a target that has saved progress and one without it (NEXT starts at the first page; PREVIOUS at the last). With volume paging enabled, verify the default Volume Down/Up mapping, repeat with `Swap volume button actions`, and confirm interior turns stay within the current volume. With volume paging disabled, confirm hardware keys retain normal Android volume behavior. Verify the current volume progress is retained, the target resumes its own saved progress, and the handoff keeps the current local/remote source without starting a download. With no readable neighbor in the selected source, verify no dialog or book change occurs. Confirm the behavior is absent in Preview and continuous comics, and that EPUB, PDF, and audiobook navigation is unchanged. The user reported that the delivered hardware volume-button boundary behavior works; device/build identifiers were not supplied. Use this matrix to validate any unreported device/source/progress combinations; JVM tests do not establish hardware-key, gesture, or dialog behavior.

### Foldable spreads (EPUB and comics)

Automated coverage: `ReaderSpreadPolicyTest`, `EpubSpreadPreferencesTest` (JVM); `EpubSpreadWebViewInstrumentedTest`, `EpubSpreadActivityInstrumentedTest` (connected). Spread assertions need a large horizontal window, such as the Android Studio Pixel Fold AVD unfolded (2208×1840, 420 dpi). On phone-sized devices they are skipped through a JUnit assumption. Run connected tests on a non-English host with `JAVA_TOOL_OPTIONS="-Duser.language=en -Duser.country=US"`: several existing parser tests assert `.`-formatted percentages.

On an unfolded foldable or a large landscape tablet:

- In landscape, paginated EPUB shows two columns. A page turn advances both columns.
- Rotate to portrait, fold to the cover screen, open split-screen, switch to continuous layout, or turn off `Two-page spread when unfolded`: each shows one column.
- Margins: each page has the same margin on its outer and inner side, and the gap between the pages is twice that. Raising or lowering the left/right margin widens or narrows all four page edges at once, without reopening the book. Uneven left/right settings use their mean. At the largest settings each page still keeps half its width for text.
- A fixed-layout EPUB shows two facing pages, and the left/right margin setting still applies around the spread.
- Line spacing, word spacing, font size and font family change both pages identically and reflow text across both columns.
- Confirm the following still work: resume position after fold/unfold or rotation, TTS sentence highlighting and auto page-turn across columns, highlights spanning the column boundary, and tap zones.
- PDF stays single-page.

Comics (automated: `ComicSpreadPairingTest`, `ComicSpreadLayoutTest` (JVM); `ComicSpreadReaderInstrumentedTest`, `ComicSpreadPostureInstrumentedTest`, `ComicSpreadActivityInstrumentedTest` (connected)):

- Unfolded, paginated CBZ/CBR shows the cover alone, then facing pairs. A double-page image is shown alone, and the pairs after it re-align.
- Right-to-left libraries put the earlier page on the right and advance leftwards. `Shift page pairs` moves the pairing by one page; `Show cover alone` off pairs the cover too.
- Pinch-zoom works on the spread; long-pressing a half exports that page. Tap zones, volume buttons and the page list all move by spread. The footer reads `Pages N–M of T`.
- Folding reopens on the first page of the spread; unfolding reopens on the spread containing the saved page. Turning off `Two-page spread when unfolded` restores the single-page navigator immediately.
- Reopening a book keeps the pairs found for a double-page image. The same book on another server profile pairs from scratch.

### OLED EPUB theme

Automated coverage: `EpubOledThemeTest` (JVM); `EpubOledWebViewInstrumentedTest`, `EpubOledActivityInstrumentedTest` (connected).

- Choosing `OLED black` shows pure white text and links on pure black.
- The following are all black, with white primary content and hairline edges: the status-bar strip, reader chrome, options sheet, chapter list, TTS/read-along panels, and system dialogs.
- Text selection is white with black text, and illustrations keep their original colours.
- Switching the Menu & options theme into or out of OLED reopens the reader at the same position.
- White links, rules and selection belong to the OLED black reading background: with OLED menus over a Light, Sepia or custom page, links keep that page's colours. Changing the reading background into or out of OLED black switches them without reopening the book.
- PDF and comics are unaffected.

### EPUB text alignment and hyphenation

Automated coverage: `EpubTypesettingPreferencesTest` (JVM); `EpubTypesettingActivityInstrumentedTest`, `ReadiumEpubOpenInstrumentedTest`, `EpubReaderOptionsOverlayInstrumentedTest` (connected).

- Left with Auto hyphenation (the default) is ragged and unhyphenated, as before.
- Justified hyphenates long words and gives flush lines.
- Hyphenation Off removes hyphens; Left with On hyphenates ragged text.
- Changes apply without reopening the book, from the reader options and from the library reader settings.
- A book whose metadata declares no language is hyphenated in the device language.
- Book language (in-book options → This book): Auto shows the source (book or device). Choosing another language switches read-aloud voices immediately, even while playing, and changes hyphenation; it is remembered for that book on that server profile only: the same book on another server or account keeps its own choice. Auto restores the book's language. Automated: `EpubBookLanguageInstrumentedTest` (voice list per language with the system speech engine, page language, persistence), `EpubBookLanguageTest` (JVM).

### EPUB Image Library

For a downloaded EPUB, verify the EPUB-only Image Library action, document-order image listing, duplicate suppression, SVG exclusion, minimum-size filtering, thumbnail navigation, bounded zoom/pan, outside-tap and Back dismissal, and original-image export. For an online EPUB, consent must start the normal durable selected-file download; the gallery opens only after download success. Offline missing content must report unavailable without a consent prompt.

### Refresh, cache, and lifecycle

On Book Detail, Series, Authors, Local books, Statistics, and Achievements:

- explicit pull-to-refresh keeps its indicator visible through completion;
- content remains usable while loading;
- duplicate gestures do not create duplicate requests;
- failed refresh preserves the last successful content where applicable;
- Local books refresh does not interrupt active downloads or destructive actions;
- automatic/background synchronization remains silent.

For cached catalogs, confirm complete cached content appears before network refresh finishes, additions/deletions/progress changes reconcile after refresh, and an interrupted refresh retains the last complete usable snapshot. For Continue reading, open a book from a library, remove that library on the server, then refresh; verify its cached books disappear from Home while books from remaining libraries stay visible. If a stale Continue reading card remains before refresh, choose `Remove from Currently reading` and verify a server 404 is treated as already removed; unrelated reset failures must still show an error. For Kavita cache restart coverage, while online open Home, enter Browse and Series, open several books, force-close the app, disable network access, and reopen it. Confirm the cached Home shelves, visited book cards, and visited series/catalog pages remain available, while uncached pages use an explicit unavailable or incomplete state rather than an empty successful result. Repeat after switching profiles or servers and confirm their snapshots do not mix. For orientation/process recreation, confirm one reader navigator remains active, the exact locator/page is restored, Preview remains isolated, and explicit Close is distinguished from recreation.

### Malformed EPUB XHTML recovery

Open an EPUB containing HTML-style attributes in XHTML, such as `<img alt />` or `<img alt class="cover" />`. Confirm the affected illustration/title pages render without the WebView XML error page, the source EPUB remains byte-for-byte unchanged, ordinary XHTML is unaffected, and `<script>`/`<style>` raw bodies are not rewritten. `MalformedXhtmlNormalizerTest` covers missing and unquoted attribute values, raw-text preservation, comments/CDATA, and ordering before publisher-script sanitation; `PublisherScriptSanitizerTest` covers the existing script policy in the same per-resource transformation pipeline.

For an EPUB whose contents page wraps chapter titles and subtitles in block-level links, open the contents page on a touch device and confirm each link's clickable/highlighted area shrinks to the text width rather than the full row, while the chapter layout remains readable and ordinary chapter, footnote, external, and image links keep their original hit areas. Verify the original EPUB is unchanged. `TocTouchTargetNormalizerTest` covers the text-dominance heuristic, exclusions, injected CSS, and idempotence; `ReadiumEpubOpenInstrumentedTest#tocTouchTargetsAreCompactedDuringPublicationReadWithoutSourceMutation` covers the in-memory Readium transform; `TocTouchTargetWebViewInstrumentedTest` verifies the actual coarse-pointer WebView geometry.

### Authentication and account isolation

Verify password login, `/api/v1/auth/me` bootstrap where applicable, and for Grimmory verify `GET /api/v1/users/me` returns a stable account ID before downloads are enabled. Verify sign-out/session reset, session-expiry recovery, and pending-destination recovery. For BookOrbit and Kavita OIDC, verify provider discovery, callback/state protections, callback exchange, session verification, and recovery in the server-hosted WebView. For Audiobookshelf OIDC, verify `GET /status` capability gating, the allow-listed mobile redirect, PKCE/state checks, session-cookie forwarding, callback exchange, `/api/me` identity verification, and profile isolation. These are in-app WebView flows, not native AppAuth; live redirect validation remains pending until completed on a configured server/device.

With profiles for the supported providers configured, sign in to each provider and switch between BookOrbit, Komga, Kavita, Grimmory, and Audiobookshelf in both directions. Confirm each switch opens the saved provider without showing login when its saved session is still valid, including after waiting at least five minutes. Confirm an actually expired or rejected session still requires login, and that the target provider's libraries and selected library are not replaced by the previous provider's state. Issue [#268](https://github.com/van-geaux/lagrange-reader/issues/268) was user-confirmed for the BookOrbit/Komga path on Samsung SM-S931B / Android 16 over ADB with `Lagrange-debug-202610092219.apk`; Grimmory and Audiobookshelf device validation remain pending.

After logout or account switch, confirm account-owned progress, sessions, annotations, catalogs, detail state, and queued progress are not reused by the next account. Confirm completed downloaded media remains available to its owning profile's Local books. Repeat with compact/full audiobook playback and a preparing session.

For two named profiles using the same provider and normalized server URL, confirm saving the second profile does not replace the first. Switch between the profiles and verify each account's credentials/session, browser state, downloads, and Local books remain isolated. Confirm a local book downloaded under one profile is absent from the other profile's Local books until it is downloaded there independently.

## R8 performance comparison

Build the matched ARM64 test APKs with `./gradlew :app:assemblePerfControl :app:assemblePerfR8`. Both are non-debuggable, use the debug signing key, and share the app's package ID. Use only a test device with a compatible debug-signed install; preserve app data and restore the original APK after the comparison. `perfControl` is unminified. `perfR8` and `release` enable R8 code optimization without resource shrinking. Retain the exact `app/build/outputs/mapping/release/mapping.txt` for each distributed release so crash traces can be decoded.

At 60 Hz, repeat the same scroll gestures with the same catalog and warmed covers. Compare jank, p99 frame time, and missed vsync. Smoke-test reader, playback, and download paths separately before considering a production rollout. For PDFs, include page navigation, color inversion, internal links, HTTP/HTTPS/`mailto:` links, and unsupported-scheme fallback.

## Verification reporting

Every final verification report should state:

- commands executed and actual results;
- focused/full test counts and lint findings;
- generated APK paths, freshness, size, and SHA-256 when required;
- `git diff --check` and CRLF-aware whitespace results;
- ADB/device and instrumentation status;
- remaining manual validation;
- preserved unrelated worktree changes.
