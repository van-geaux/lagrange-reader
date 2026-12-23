# EPUB text-to-speech module

EPUB text-to-speech is an independent reader capability. It is not a server-provider module because narration operates on the opened EPUB publication and local reader state rather than a provider endpoint.

## Contract

`core/EpubTtsModule.kt` defines the application boundary for:

- account/session invalidation;
- request generation and stale-request checks;
- starting and stopping the playback service;
- awaiting service shutdown during account-bound cleanup.

`epubtts/EpubTtsModuleImpl.kt` is the current application implementation. It owns the boundary to the service and request/account session guards, while the service retains Android foreground-service and MediaSession responsibilities.

## Implementation pieces

The current implementation is split across these feature files:

- `EpubTtsPlaybackService.kt`: foreground playback service, MediaSession, wake lock, service state, reader-position updates, notification actions, and lifecycle cleanup.
- `EpubTtsControls.kt`: reader playback controls and settings UI.
- `EpubTtsSettings.kt`: speed, pitch, punctuation-pause settings, normalization, and parsing.
- `EpubTtsProgress.kt`: bounded progress-queue policy.
- `PunctuationPausingTtsEngine.kt`: punctuation-aware utterance segmentation and pause behavior.
- `ReadiumEpubTtsPositionStore.kt`: EPUB TTS resume-position persistence.

The EPUB reader owns publication-specific navigation and overlays. It uses `EpubTtsModuleImpl` for service/session operations and observes the service binder for playback state, controls, and locator updates.

The EPUB reader passes both the selected text and a paragraph locator when `Listen from here` is invoked. TTS scans utterances for the normalized selected text first, so a selected word or phrase starts in the sentence containing that text rather than at the paragraph's first sentence or the chapter beginning; the paragraph selector is only a fallback when selected text is unavailable.

## PDF read aloud

A PDF with a text layer is read aloud by the same service, controls, voices, and settings. The session spec carries `mediaKind = MediaKind.PDF`; everything else about requests, account epochs, the notification, and the media session is shared.

- `PdfPageText.kt`: reads one page's text, and how its points map to the drawn page. The PDFium wrapper the viewer ships has no text functions, so the small native library `app/src/main/cpp/pdf_page_text.c` (`liblagrangepdftext.so`) looks up PDFium's `FPDFText_*` functions in the already-loaded `libpdfium.cr.so` and calls them on a page the wrapper opened. PDFium is not thread-safe: every read holds the wrapper's own lock (`PdfiumCore.lock`, kept by name in the R8 rules), so it cannot race the viewer's rendering. If the lock or the functions are ever missing, text reading reports nothing rather than running unguarded. For read aloud it also reads each character's box, rotation, and PDFium's generated and hyphen flags (`nativePageChars`), so `PdfTextLayout.kt` can build lines that know where they sit on the page; without those functions it falls back to the plain text.
- `PdfTextLayout.kt`: groups laid-out lines into paragraphs by their place on the page, so a magazine-style page with captions, boxes, and sidebars is not spoken a caption line at a time or with unrelated boxes run together. A paragraph ends where the next line starts higher up the page, much further down than lines are spaced, or in another column; after a title in larger type, a heading in capitals followed by a capitalised word, or a line that ends its sentence well short of its block; and before a bullet. Type size is judged by each line's tallest character, because many PDFs set every character at size 1 and scale it, and PDFium sometimes runs two printed lines into one. Text set sideways, such as a spine label or the marks on a scale, is not read. Bullets, and the stray comma or letter a symbol font's caption arrow comes out as, are not spoken. The paragraphs are then put in reading order, since a PDF stores text in the order it was drawn: a title in much larger type at the top first, then the page is cut in two at its widest gap that no paragraph crosses, a gutter between columns or a space between rows at least a line tall, and each part is cut again. Columns go from the left unless one starts well above the others; a table of single lines side by side reads a row at a time; paragraphs no cut can part go from the top down. Each line also keeps where each of its letters and digits is drawn, for the highlight.
- `PdfSpeechText.kt`: turns page text into paragraphs worth speaking. Without boxes it ends a paragraph at a blank line or a line much shorter than the page's typical line. It drops running headers, footers, and lone page numbers that repeat on nearby pages, rejoins words hyphenated across lines, and finishes a sentence that runs over a page break on the page where it starts, so it is spoken in one piece and the page turns after it. The page read aloud is started on is the exception: it is spoken from its first word. A paragraph longer than Android's speech engines accept at once, such as a page of figures with no sentence in it, is cut into shorter pieces. A known limit: a heading that repeats from page to page with only its number changing ("Day 1", "Day 2") cannot be told from a running header and is not spoken.
- `PdfTextContentService.kt`: the Readium `ContentService` that Readium's PDF support lacks. `openReadiumPdf` registers it for every PDF; nothing is read from the file until read aloud starts. Each paragraph's locator carries its page as `position`. `spokenHighlight` finds the sentence Readium is speaking in its paragraph (by the locator's highlight and the text before it) and returns where its letters are drawn, a rectangle per line, as fractions of the drawn page; `nativePageToView` maps page points there with `FPDF_PageToDevice`, so the page's crop box and rotation are allowed for. The service publishes it with each sentence as `pdfHighlight`.
- `PdfReadAloud.kt`: the PDF reader's side. `Listen` in the reader controls starts at the page on screen, after the shared privacy notice. The reader turns to the page being spoken and marks the sentence being spoken in the EPUB highlight's yellow, drawn over the page through the viewer's `onDrawAll` listener. Text without known positions is spoken without a mark.

The service checks first that some page from the starting page on has text. A scanned PDF has none, and read aloud then stops with a message instead of searching every page and ending in silence. A scan with an OCR text layer is read like any other PDF.

The service keeps the PDF reader's saved page on the page being spoken, so the book reopens there if the app is closed while the screen is off. It does not queue server progress for a PDF: the reader follows the spoken page and reports progress the way it always does. Read aloud ends when the PDF reader closes, as it does for an EPUB.

Not offered for a PDF: a per-book language (the voice follows the PDF's declared language, else the device language), starting from a selected word, and the image options in the settings.

## Account and lifecycle isolation

TTS request IDs reject stale starts. Account epochs reject work belonging to a previous authenticated session. Server change, logout, and related account-bound cleanup invalidate the TTS account epoch and stop the TTS service before the old session is discarded.

The TTS module does not upload credentials or expose provider-specific network behavior. Its progress updates use the existing reader/progress boundary when the active provider supports that operation; the module itself does not assume that every provider can synchronize reading progress.

## Persistence and settings

TTS preferences are stored by `AppPreferencesStore`, separately from server profiles and credentials. The persisted settings include speed, pitch, punctuation pauses, and whether the book title appears on the lock screen. Speed and pitch use immediate fine/coarse adjustments; punctuation and lock-screen settings remain Apply-based. Custom punctuation pauses are disabled by default and their fields are shown only when enabled. EPUB TTS locator state is stored separately from normal EPUB reader position.

## Unsupported and deferred behavior

TTS requires a readable EPUB, or a PDF with a text layer, and an available Android/Readium TTS engine. It is unavailable for Preview mode and publications where the engine cannot be created. Unsupported provider progress synchronization must remain unavailable rather than being represented as a successful TTS operation.
