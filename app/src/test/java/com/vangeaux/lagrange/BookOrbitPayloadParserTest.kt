package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookOrbitPayloadParserTest {
    @Test
    fun `parseCollections keeps book counts and optional descriptions`() {
        val collections = BookOrbitPayloadParser.parseCollections(
            """{"data":{"collections":[
              {"id":"favorites","name":"Favorites","booksCount":7,"description":"Picked books"},
              {"collectionId":"recent","title":"Recent","totalBooks":2}
            ]}}"""
        )

        assertEquals(2, collections.size)
        assertEquals("Favorites", collections[0].name)
        assertEquals(7, collections[0].bookCount)
        assertEquals("Picked books", collections[0].description)
        assertEquals(2, collections[1].bookCount)
        assertNull(collections[1].description)
    }

    @Test
    fun `parseSmartScopes keeps book counts and descriptions`() {
        val scopes = BookOrbitPayloadParser.parseSmartScopes(
            """{"items":[
              {"id":42,"name":"Unread","totalBooks":11,"description":"Not finished"},
              {"id":43,"name":"Recent"}
            ]}"""
        )

        assertEquals(2, scopes.size)
        assertEquals(11, scopes[0].bookCount)
        assertEquals("Not finished", scopes[0].description)
        assertNull(scopes[1].bookCount)
        assertNull(scopes[1].description)
    }

    @Test
    fun `synced BookOrbit up next setting is authoritative`() {
        val preferences = BookOrbitPayloadParser.parseHomeShelfPreferences(
            """
            {"user":{"settings":{"dashboardShelfConfig":{
              "syncAcrossSessions":true,
              "scrollers":[
                {"type":"currently-reading","enabled":true},
                {"type":"up-next-in-series","enabled":true}
              ]
            }}}}
            """.trimIndent()
        )

        assertTrue(preferences.onDeckEnabled)
        assertEquals(HomeShelfPreferenceSource.SERVER_SYNCHRONIZED, preferences.source)
        assertTrue(preferences.effectiveOnDeckEnabled(localFallbackEnabled = false))
    }

    @Test
    fun `unsynchronized BookOrbit settings select the local default-on fallback`() {
        val payloads = listOf(
            "{}",
            """{"settings":{"dashboardShelfConfig":{"syncAcrossSessions":false,"scrollers":[{"type":"up-next-in-series","enabled":false}]}}}"""
        )

        payloads.forEach { payload ->
            val preferences = BookOrbitPayloadParser.parseHomeShelfPreferences(payload)
            assertEquals(HomeShelfPreferenceSource.LOCAL_FALLBACK, preferences.source)
            assertTrue(preferences.effectiveOnDeckEnabled(localFallbackEnabled = true))
            assertTrue(!preferences.effectiveOnDeckEnabled(localFallbackEnabled = false))
        }
    }

    @Test
    fun `synchronized disabled and unavailable settings do not become local fallback`() {
        val disabled = BookOrbitPayloadParser.parseHomeShelfPreferences(
            """{"settings":{"dashboardShelfConfig":{"syncAcrossSessions":true,"scrollers":[{"type":"up-next-in-series","enabled":false}]}}}"""
        )
        val malformed = BookOrbitPayloadParser.parseHomeShelfPreferences("not json")

        assertEquals(HomeShelfPreferenceSource.SERVER_SYNCHRONIZED, disabled.source)
        assertTrue(!disabled.effectiveOnDeckEnabled(localFallbackEnabled = true))
        assertEquals(HomeShelfPreferenceSource.UNAVAILABLE, malformed.source)
        assertTrue(!malformed.effectiveOnDeckEnabled(localFallbackEnabled = true))
    }

    @Test
    fun `an empty server On deck shelf remains server provided`() {
        val shelves = HomeShelfData(booksBySection = mapOf(HomeSection.ON_DECK to emptyList()))

        assertTrue(shelves.providesBooks(HomeSection.ON_DECK))
        assertTrue(!shelves.providesBooks(HomeSection.CURRENTLY_READING))
    }

    @Test
    fun `provider-owned shelves remain visible when BookOrbit preferences are unavailable`() {
        val unavailable = HomeShelfPreferences()
        val synchronizedDisabled = HomeShelfPreferences(
            onDeckEnabled = false,
            source = HomeShelfPreferenceSource.SERVER_SYNCHRONIZED
        )
        val localDisabled = HomeShelfPreferences(
            source = HomeShelfPreferenceSource.LOCAL_FALLBACK
        )

        assertTrue(
            unavailable.effectiveOnDeckEnabled(
                localFallbackEnabled = false,
                hasProviderOwnedShelves = true
            )
        )
        assertTrue(
            !unavailable.effectiveOnDeckEnabled(
                localFallbackEnabled = true,
                hasProviderOwnedShelves = false
            )
        )
        assertTrue(
            !synchronizedDisabled.effectiveOnDeckEnabled(
                localFallbackEnabled = true,
                hasProviderOwnedShelves = true
            )
        )
        assertTrue(
            !localDisabled.effectiveOnDeckEnabled(
                localFallbackEnabled = false,
                hasProviderOwnedShelves = true
            )
        )
    }

    @Test
    fun annotationBookSummaryPreservesBookAndFileIdentity() {
        val annotation = BookAnnotation(
            id = "a1",
            bookId = "b1",
            jumpFileId = "f1",
            jumpFileFormat = "pdf",
            bookTitle = "Book",
            author = "Author"
        )

        val book = annotation.toBookSummary()

        assertEquals("b1", book.id)
        assertEquals("f1", book.fileId)
        assertEquals(MediaKind.PDF, book.mediaKind)
        assertEquals("Book", book.title)
    }

    @Test
    fun parsesAnnotationHubItemsAndPaging() {
        val result = BookOrbitPayloadParser.parseAnnotations("""
            {"items":[{"id":"a1","bookId":"b1","text":"hello","note":"remember","cfi":"epubcfi(/6/2)","jumpFileId":"f1","pageno":4,"bookTitle":"Book","author":"Author"}],"total":1,"page":1,"pageSize":30}
        """.trimIndent())

        assertEquals(1, result.total)
        assertEquals("a1", result.items.single().id)
        assertEquals("hello", result.items.single().text)
        assertEquals("f1", result.items.single().jumpFileId)
        assertEquals(4, result.items.single().pageno)
    }

    @Test
    fun parsesCreatedAnnotationResponse() {
        val result = BookOrbitPayloadParser.parseAnnotation(
            """{"id":"a1","bookId":"b1","cfi":"epubcfi(/6/2)","text":"hello","color":"yellow","style":"highlight"}"""
        )

        assertEquals("a1", result.id)
        assertEquals("b1", result.bookId)
        assertEquals("hello", result.text)
        assertEquals("yellow", result.color)
    }

    @Test
    fun annotationsPathEncodesBookId() {
        assertEquals("/api/v1/books/book%20one/annotations", annotationsPath("book one"))
    }

    @Test
    fun annotationPathEncodesBookAndAnnotationId() {
        assertEquals(
            "/api/v1/books/book%20one/annotations/local%3Aabc",
            annotationPath("book one", "local:abc")
        )
    }

    @Test
    fun buildCreateAnnotationPayloadIncludesRequiredFieldsAndOmitsBlankBookFileId() {
        val payload = buildCreateAnnotationPayload(
            AnnotationMutationPayload(
                annotationId = "local:a",
                bookId = "b1",
                op = AnnotationMutationOp.CREATE,
                cfi = "epubcfi(/6/2)",
                bookFileId = "42",
                text = "hello",
                color = "yellow",
                style = "highlight",
                note = "remember",
                chapterTitle = "Chapter 1"
            )
        )

        assertEquals("epubcfi(/6/2)", payload.getString("cfi"))
        assertEquals(42, payload.getInt("bookFileId"))
        assertEquals("hello", payload.getString("text"))
        assertEquals("yellow", payload.getString("color"))
        assertEquals("highlight", payload.getString("style"))
        assertEquals("remember", payload.getString("note"))
        assertEquals("Chapter 1", payload.getString("chapterTitle"))
    }

    @Test
    fun buildCreateAnnotationPayloadOmitsNonNumericBookFileId() {
        val payload = buildCreateAnnotationPayload(
            AnnotationMutationPayload(
                annotationId = "local:a",
                bookId = "b1",
                op = AnnotationMutationOp.CREATE,
                bookFileId = "not-a-number",
                text = "hello",
                color = "yellow",
                style = "highlight"
            )
        )

        assertTrue(!payload.has("bookFileId"))
    }

    @Test
    fun buildUpdateAnnotationPayloadOmitsUnsetFields() {
        val payload = buildUpdateAnnotationPayload(
            AnnotationMutationPayload(
                annotationId = "server-1",
                bookId = "b1",
                op = AnnotationMutationOp.UPDATE,
                note = "updated note",
                noteSpecified = true
            )
        )

        assertEquals("updated note", payload.getString("note"))
        assertTrue(!payload.has("color"))
        assertTrue(!payload.has("style"))
    }

    @Test
    fun `pending annotation overlay masks deletes and applies updates`() {
        val page = BookAnnotationsPage(
            items = listOf(
                BookAnnotation("server-1", "b1", text = "old", color = "yellow", style = "highlight"),
                BookAnnotation("server-2", "b1", text = "remove")
            )
        )
        val result = overlayPendingAnnotations(
            page,
            listOf(
                AnnotationMutationPayload(
                    annotationId = "server-1",
                    bookId = "b1",
                    op = AnnotationMutationOp.UPDATE,
                    note = "new note",
                    noteSpecified = true,
                    color = "blue",
                    updatedAtMillis = 2L
                ),
                AnnotationMutationPayload(
                    annotationId = "server-2",
                    bookId = "b1",
                    op = AnnotationMutationOp.DELETE,
                    updatedAtMillis = 3L
                )
            ),
            emptyMap()
        )

        assertEquals(1, result.items.size)
        assertEquals("new note", result.items.single().note)
        assertEquals("blue", result.items.single().color)
    }

    @Test
    fun `pending create is visible with local id until server hydration catches up`() {
        val result = overlayPendingAnnotations(
            BookAnnotationsPage(),
            listOf(
                AnnotationMutationPayload(
                    annotationId = "local:a",
                    bookId = "b1",
                    op = AnnotationMutationOp.CREATE,
                    cfi = "epubcfi(/6/2)",
                    text = "new",
                    updatedAtMillis = 4L
                )
            ),
            emptyMap()
        )

        assertEquals("local:a", result.items.single().id)
        assertEquals("new", result.items.single().text)
    }
    @Test
    fun `parseLibraries retains square covers and defaults unknown values to portrait`() {
        val libraries = BookOrbitPayloadParser.parseLibraries(
            """
                [
                  {"id":"portrait","name":"Books","coverAspectRatio":"2/3"},
                  {"id":"square","name":"Audio","coverAspectRatio":"1/1"},
                  {"id":"legacy","name":"Legacy"},
                  {"id":"invalid","name":"Invalid","coverAspectRatio":"wide"}
                ]
            """.trimIndent()
        )

        assertEquals(
            listOf(
                CoverAspectRatio.PORTRAIT,
                CoverAspectRatio.SQUARE,
                CoverAspectRatio.PORTRAIT,
                CoverAspectRatio.PORTRAIT
            ),
            libraries.map { it.coverAspectRatio }
        )
    }

    @Test
    fun `parsePrimaryFileId prefers the current primary readable file`() {
        assertEquals(
            "file-new",
            BookOrbitPayloadParser.parsePrimaryFileId(
                """
                    {
                      "id":"book-1",
                      "files":[
                        {"id":"file-secondary","format":"pdf"},
                        {"id":"file-new","format":"epub","role":"primary"}
                      ]
                    }
                """.trimIndent()
            )
        )
    }

    @Test
    fun `parseLibraryBooksPage retains response pagination metadata`() {
        val page = BookOrbitPayloadParser.parseLibraryBooksPage(
            libraryId = "lib-1",
            payload = """
                {
                  "items": [{"id":"book-1","title":"First"}],
                  "total": 5012,
                  "seriesCount": 321,
                  "page": 2,
                  "size": 50
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals(5012, page.total)
        assertEquals(321, page.seriesTotal)
        assertEquals(2, page.page)
        assertEquals(50, page.size)
        assertEquals(listOf("book-1"), page.items.map { it.id })
    }

    @Test
    fun `parseLibraryJumpBuckets retains server absolute indexes`() {
        val response = BookOrbitPayloadParser.parseLibraryJumpBuckets(
            """
                {
                  "buckets": [
                    {"key":"#","label":"#","index":0},
                    {"key":"A","label":"A","index":12},
                    {"key":"M","label":"M","index":143}
                  ],
                  "total": 5012
                }
            """.trimIndent()
        )

        assertEquals(5012, response.total)
        assertEquals(listOf("#", "A", "M"), response.buckets.map { it.key })
        assertEquals(listOf(0, 12, 143), response.buckets.map { it.index })
    }

    @Test
    fun `parseBooks prefers the primary file and maps reading progress`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-1",
            payload = """
                {
                  "results": [
                    {
                      "id": "book-1",
                      "title": "Example EPUB",
                      "authors": [{"name": "Ada Lovelace"}],
                      "hasCover": true,
                      "files": [
                        {"id": "file-secondary", "format": "application/pdf"},
                        {"id": "file-primary", "format": "application/epub+zip", "role": "primary"}
                      ],
                      "readingProgress": {
                        "percentage": 42.5,
                        "pageNumber": 7,
                        "positionSeconds": 12.75
                      }
                    }
                  ]
                }
            """.trimIndent(),
            downloads = mapOf(
                "file-primary" to DownloadRecord(
                    serverUrl = "https://example.test",
                    fileId = "file-primary",
                    bookId = "book-1",
                    title = "Example EPUB",
                    localPath = "/tmp/example.epub",
                    mediaKind = MediaKind.EPUB
                )
            ),
            serverBase = "https://example.test"
        )

        val book = books.single()
        assertEquals("file-primary", book.fileId)
        assertEquals(MediaKind.EPUB, book.mediaKind)
        assertEquals("Ada Lovelace", book.author)
        assertEquals("https://example.test/api/v1/books/files/file-primary/serve", book.streamUrl)
        assertEquals("https://example.test/api/v1/books/book-1/cover", book.coverUrl)
        assertEquals("/tmp/example.epub", book.localPath)
        assertEquals("42.5%", book.progressLabel)
        assertEquals(42.5f, book.progressPercent)
        assertEquals(12_750L, book.progressPositionMs)
        assertEquals(6, book.progressPageIndex)
    }

    @Test
    fun `parseBooks preserves an audiobook-specific cover from the audio file`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-1",
            payload = """
                {
                  "items": [{
                    "id": "book-1",
                    "title": "Multi-format book",
                    "coverUrl": "/covers/portrait.jpg",
                    "files": [{
                      "id": "audio-file",
                      "format": "m4b",
                      "role": "primary",
                      "audiobookCoverUrl": "/covers/audio-square.jpg"
                    }]
                  }]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals("https://example.test/covers/portrait.jpg", books.single().coverUrl)
        assertEquals("https://example.test/covers/audio-square.jpg", books.single().audiobookCoverUrl)
    }

    @Test
    fun `parseBooks selects audio-labeled cover from cover list`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-1",
            payload = """
                {
                  "items": [{
                    "id": "book-1",
                    "title": "Multi-format book",
                    "coverUrl": "/covers/portrait.jpg",
                    "covers": [
                      {"type": "portrait", "url": "/covers/portrait.jpg"},
                      {"type": "audiobook", "url": "/covers/audio-square.jpg"}
                    ],
                    "files": [{"id": "audio-file", "format": "m4b", "role": "primary"}]
                  }]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals("https://example.test/covers/audio-square.jpg", books.single().audiobookCoverUrl)
    }

    @Test
    fun `parseBooks uses the audio file cover when ebook is primary`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-1",
            payload = """
                {
                  "items": [{
                    "id": "book-1",
                    "title": "EPUB and audiobook",
                    "coverUrl": "/covers/portrait.jpg",
                    "files": [
                      {"id": "epub-file", "format": "epub", "role": "primary"},
                      {"id": "audio-file", "format": "m4b", "filename": "book.m4b", "coverUrl": "/covers/audio-square.jpg"}
                    ]
                  }]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test",
            preferredFileId = "audio-file"
        )

        assertEquals(MediaKind.AUDIO, books.single().mediaKind)
        assertEquals("https://example.test/covers/audio-square.jpg", books.single().audiobookCoverUrl)
    }

    @Test
    fun `parseBooks projects every completed downloaded format available on the book`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-1",
            payload = """
                {
                  "items": [{
                    "id": "book-1",
                    "title": "Multi-format book",
                    "files": [
                      {"id": "file-epub", "format": "epub", "role": "primary"},
                      {"id": "file-pdf", "format": "application/pdf"},
                      {"id": "file-cbz", "format": "cbz"}
                    ]
                  }]
                }
            """.trimIndent(),
            downloads = mapOf(
                "file-pdf" to DownloadRecord(
                    serverUrl = "https://example.test",
                    fileId = "file-pdf",
                    bookId = "book-1",
                    title = "Multi-format book",
                    localPath = "/tmp/book.pdf",
                    mediaKind = MediaKind.PDF
                ),
                "file-cbz" to DownloadRecord(
                    serverUrl = "https://example.test",
                    fileId = "file-cbz",
                    bookId = "book-1",
                    title = "Multi-format book",
                    localPath = "/tmp/book.cbz",
                    mediaKind = MediaKind.COMIC
                )
            ),
            serverBase = "https://example.test"
        )

        assertEquals(listOf("PDF", "CBZ"), books.single().downloadedFormats)
    }

    @Test
    fun `parseBooks preserves server missing resource state separately from reading status`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "library-missing",
            payload = """
                {
                  "items": [
                    {
                      "id": "book-file-missing",
                      "title": "Unavailable file",
                      "files": [{"id":"file-missing","format":"epub","role":"primary","status":"missing"}]
                    },
                    {
                      "id": "book-book-missing",
                      "title": "Unavailable book",
                      "files": [{"id":"file-book-missing","format":"epub","role":"primary"}],
                      "state": "missing"
                    },
                    {
                      "id": "book-normal",
                      "title": "Available book",
                      "files": [{"id":"file-normal","format":"epub","role":"primary","status":"ready"}]
                    }
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals(listOf(true, true, false), books.map { it.isServerMissing })
        assertEquals(null, books[0].readStatus)
    }

    @Test
    fun `parseBooks routes bare BookOrbit comic file formats`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-manga",
            payload = """
                {
                  "items": [
                    {"id":"book-cbz","title":"ZIP Comic","files":[{"id":"101","format":"cbz","role":"primary"}]},
                    {"id":"book-cbr","title":"RAR Comic","files":[{"id":"102","format":"cbr","role":"primary"}]},
                    {"id":"book-cb7","title":"7z Comic","files":[{"id":"103","format":"cb7","role":"primary"}]}
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals(listOf(MediaKind.COMIC, MediaKind.COMIC, MediaKind.COMIC), books.map { it.mediaKind })
        assertEquals(listOf("cbz", "cbr", "cb7"), books.map { it.format })
    }

    @Test
    fun `parseBooks falls back through nested ids and nullable fields`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-2",
            payload = """
                {
                  "data": [
                    {
                      "_id": "book-2",
                      "displayName": "Loose PDF",
                      "creator": {"name": "Author Name"},
                      "bookFile": {"id": 987},
                      "format": "pdf",
                      "cover": {"path": "/images/covers/book-2.jpg"}
                    }
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        val book = books.single()
        assertEquals("book-2", book.id)
        assertEquals("987", book.fileId)
        assertEquals(MediaKind.PDF, book.mediaKind)
        assertEquals("Loose PDF", book.title)
        assertEquals("Author Name", book.author)
        assertEquals("https://example.test/images/covers/book-2.jpg", book.coverUrl)
    }

    @Test
    fun `parseBooks prefers the best supported file when no primary role is present`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-3",
            payload = """
                {
                  "books": [
                    {
                      "id": "book-3",
                      "title": "Mixed Attachments",
                      "files": [
                        {"id": "raw-bin", "format": "application/octet-stream", "filename": "artifact.bin"},
                        {"id": "ebook", "format": "application/octet-stream", "filename": "mixed-attachments.epub"},
                        {"id": "pdf-copy", "format": "application/pdf", "filename": "mixed-attachments.pdf"}
                      ]
                    }
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        val book = books.single()
        assertEquals("ebook", book.fileId)
        assertEquals(MediaKind.EPUB, book.mediaKind)
        assertEquals("https://example.test/api/v1/books/files/ebook/download", book.downloadUrl)
    }

    @Test
    fun `parseBooks preserves low server percentages and formats seconds`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-4",
            payload = """
                {
                  "results": [
                    {
                      "id": "book-4",
                      "title": "Progress Label Example",
                      "files": [
                        {"id": "file-4", "format": "application/epub+zip"}
                      ],
                      "readingProgress": {
                        "percentage": 0.375,
                        "positionSeconds": 3723
                      }
                    },
                    {
                      "id": "book-5",
                      "title": "Page Label Example",
                      "files": [
                        {"id": "file-5", "format": "application/pdf"}
                      ],
                      "readingProgress": {
                        "pageNumber": 9
                      }
                    }
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals("0.38%", books[0].progressLabel)
        assertEquals(0.375f, books[0].progressPercent)
        assertEquals("Page 9", books[1].progressLabel)
        assertEquals(8, books[1].progressPageIndex)
    }

    @Test
    fun `parseBooks with progress but no read status keeps the book in Home currently reading`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "library",
            payload = """
                {"items":[
                  {
                    "id":"sao-volume-22",
                    "title":"Sword Art Online 22",
                    "readingProgress":32.58
                  }
                ]}
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertNull(books.single().readStatus)
        assertEquals(listOf("sao-volume-22"), currentlyReadingBooks(books, limit = null).map { it.id })
    }

    @Test
    fun `parseBooks accepts current scalar reading progress and read status contract`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-current-contract",
            payload = """
                {
                  "items": [
                    {
                      "id": 41,
                      "title": "Server Progress",
                      "authors": ["Server Author"],
                      "files": [{"id": 88, "format": "epub", "role": "primary"}],
                      "readingProgress": 42.5,
                      "readStatus": {
                        "status": "reading",
                        "source": "auto",
                        "startedAt": "2026-07-10T12:34:56Z",
                        "finishedAt": null
                      }
                    },
                    {
                      "id": 42,
                      "title": "Server Finished",
                      "files": [{"id": 89, "format": "epub", "role": "primary"}],
                      "readingProgress": 100,
                      "readStatus": {
                        "status": "read",
                        "source": "auto",
                        "startedAt": "2026-07-01T00:00:00Z",
                        "finishedAt": "2026-07-11T00:00:00Z"
                      }
                    }
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals(42.5f, books[0].progressPercent)
        assertEquals("42.5%", books[0].progressLabel)
        assertEquals(1_783_686_896_000L, books[0].lastReadAtMillis)
        assertEquals(BookReadStatus.READING, books[0].readStatus)
        assertEquals(false, books[0].isRead)
        assertEquals(100f, books[1].progressPercent)
        assertEquals(BookReadStatus.READ, books[1].readStatus)
        assertTrue(books[1].isRead)
        assertEquals(1_783_728_000_000L, books[1].lastReadAtMillis)
    }

    @Test
    fun `parseBooks prefers authoritative last read timestamp over progress and status updates`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "library",
            payload = """
                {"items": [
                  {
                    "id": "scalar",
                    "title": "Scalar progress",
                    "readingProgress": 25,
                    "lastReadAt": "2026-07-10T12:00:00Z",
                    "readStatus": {"status": "reading", "startedAt": "2026-07-01T00:00:00Z"}
                  },
                  {
                    "id": "object",
                    "title": "Object progress",
                    "readingProgress": {
                      "percentage": 25,
                      "updatedAt": "2026-07-12T12:00:00Z",
                      "lastReadAt": "2026-07-11T12:00:00Z"
                    },
                    "lastReadAt": "2026-07-10T12:00:00Z",
                    "readStatus": {"status": "reading", "startedAt": "2026-07-01T00:00:00Z"}
                  },
                  {
                    "id": "nested",
                    "title": "Nested progress",
                    "readingProgress": {
                      "percentage": 25,
                      "updatedAt": "2026-07-12T12:00:00Z",
                      "lastReadAt": "2026-07-11T12:00:00Z"
                    },
                    "readStatus": {"status": "reading"}
                  }
                ]}
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals(java.time.Instant.parse("2026-07-10T12:00:00Z").toEpochMilli(), books[0].lastReadAtMillis)
        assertEquals(books[0].lastReadAtMillis, books[1].lastReadAtMillis)
        assertEquals(java.time.Instant.parse("2026-07-11T12:00:00Z").toEpochMilli(), books[2].lastReadAtMillis)
        assertEquals(books[0].lastReadAtMillis, books[0].serverLastReadAtMillis)
        assertEquals(books[2].lastReadAtMillis, books[2].serverLastReadAtMillis)
    }

    @Test
    fun `reading activity parses file ids and file last read timestamp`() {
        assertEquals(
            listOf("7", "9"),
            BookOrbitPayloadParser.parseReadingActivityFileIds(
                """[{"fileId":7,"percentage":0},{"fileId":9},{"fileId":7}]"""
            )
        )
        assertEquals(
            java.time.Instant.parse("2026-07-10T12:00:00Z").toEpochMilli(),
            BookOrbitPayloadParser.parseFileLastReadAt(
                """{"updatedAt":"2026-07-11T12:00:00Z","lastReadAt":"2026-07-10T12:00:00Z"}"""
            )
        )
        assertNull(BookOrbitPayloadParser.parseFileLastReadAt("""{"updatedAt":"2026-07-11T12:00:00Z"}"""))
    }

    @Test
    fun `reading activity returns the latest explicit file and its own progress`() {
        val requests = mutableListOf<String>()
        val result = loadBookReadingActivity("42") { path ->
            requests += path
            assertEquals("/api/v1/books/42/progress", path)
            """[
                {"fileId":7,"percentage":12.5,"updatedAt":"2026-07-10T12:00:00Z"},
                {"fileId":9,"percentage":53.53,"updatedAt":"2026-07-11T12:00:00Z"}
            ]"""
        }
        assertEquals(
            BookReadingActivity(
                fileId = "9",
                lastReadAtMillis = java.time.Instant.parse("2026-07-11T12:00:00Z").toEpochMilli(),
                progressPercent = 53.53f
            ),
            result
        )
        assertEquals(listOf("/api/v1/books/42/progress"), requests)
    }

    @Test
    fun `audiobook playback state maps manifest asset and captured activity time to its physical file`() {
        val activity = BookOrbitPayloadParser.parseAudiobookReadingActivity(
            playbackPayload = """{"assetId":"asset-b","positionMs":535300,"percentage":53.53,"capturedAt":"2026-07-12T12:00:00Z","revision":4}""",
            manifestPayload = """{"assets":[
                {"assetId":"asset-b","sequence":2,"format":"m4b"},
                {"assetId":"asset-a","sequence":1,"format":"mp3"}
            ]}""",
            audioFileIds = listOf("audio-track-a", "audio-track-b")
        )

        assertEquals(
            BookReadingActivity(
                fileId = "audio-track-b",
                lastReadAtMillis = java.time.Instant.parse("2026-07-12T12:00:00Z").toEpochMilli(),
                progressPercent = 53.53f
            ),
            activity
        )
        assertEquals(
            activity,
            combineBookReadingActivities(
                fileActivity = BookReadingActivity("ebook", 2_000L, 22.0f),
                audioActivity = activity
            )
        )
    }

    @Test
    fun `newer server audiobook activity outranks older file reading activity`() {
        val paths = mutableListOf<String>()
        val activity = loadBookReadingActivity(
            bookId = "42",
            audioFileIds = listOf("8", "9")
        ) { path ->
            paths += path
            when (path) {
                "/api/v1/books/42/progress" -> """[
                    {"fileId":"7","percentage":22.0,"updatedAt":"2026-07-11T12:00:00Z"}
                ]"""
                "/api/v1/audiobooks/42/playback-state" ->
                    """{"assetId":"asset-b","positionMs":535300,"percentage":53.53,"capturedAt":"2026-07-12T12:00:00Z","revision":4}"""
                "/api/v1/audiobooks/42/manifest" -> """{"assets":[
                    {"assetId":"asset-b","sequence":2,"format":"m4b"},
                    {"assetId":"asset-a","sequence":1,"format":"mp3"}
                ]}"""
                else -> error("Unexpected request: $path")
            }
        }

        assertEquals(
            BookReadingActivity(
                fileId = "9",
                lastReadAtMillis = java.time.Instant.parse("2026-07-12T12:00:00Z").toEpochMilli(),
                progressPercent = 53.53f
            ),
            activity
        )
        assertEquals(
            listOf(
                "/api/v1/books/42/progress",
                "/api/v1/audiobooks/42/playback-state",
                "/api/v1/audiobooks/42/manifest"
            ),
            paths
        )
    }

    @Test
    fun `reading activity with equal cross-format timestamps remains ambiguous`() {
        val timestamp = java.time.Instant.parse("2026-07-12T12:00:00Z").toEpochMilli()
        assertNull(
            combineBookReadingActivities(
                fileActivity = BookReadingActivity("ebook", timestamp, 22.0f),
                audioActivity = BookReadingActivity("audio", timestamp, 53.53f)
            )
        )
        assertNull(
            combineBookReadingActivities(
                fileActivity = BookReadingActivity("ebook", timestamp, 22.0f),
                audioActivity = BookReadingActivity("audio", null, 53.53f)
            )
        )
    }

    @Test
    fun `reading activity does not guess a file without a unique timestamp owner`() {
        assertTrue(runCatching {
            BookOrbitPayloadParser.parseReadingActivityFileIds("""[{"fileId":"../7"}]""")
        }.isFailure)
        assertNull(
            BookOrbitPayloadParser.parseLatestReadingActivity(
                """[
                    {"fileId":7,"percentage":22.5,"updatedAt":null},
                    {"fileId":9,"percentage":51.0,"updatedAt":null}
                ]"""
            )
        )
        assertNull(
            BookOrbitPayloadParser.parseLatestReadingActivity(
                """[
                    {"fileId":7,"percentage":22.5,"updatedAt":"2026-07-10T12:00:00Z"},
                    {"fileId":9,"percentage":51.0,"updatedAt":"2026-07-10T12:00:00Z"}
                ]"""
            )
        )
        assertTrue(runCatching {
            loadBookLastReadAt("42") { throw java.io.IOException("progress request failed") }
        }.isFailure)
    }

    @Test
    fun `parseBooks does not treat an unread status update as reading activity`() {
        val book = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-reset",
            payload = """
                {
                  "items": [{
                    "id": "book-reset",
                    "title": "Removed From Currently Reading",
                    "files": [{"id": "file-reset", "format": "epub", "role": "primary"}],
                    "readingProgress": {
                      "percentage": 0,
                      "pageNumber": 12,
                      "positionSeconds": 600,
                      "updatedAt": "2026-07-15T10:00:00Z"
                    },
                    "lastReadAt": "2026-07-15T09:00:00Z",
                    "readStatus": {
                      "status": "unread",
                      "startedAt": null,
                      "finishedAt": null,
                      "updatedAt": "2026-07-15T10:01:00Z"
                    }
                  }]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        ).single()

        assertEquals(0f, book.progressPercent)
        assertNull(book.progressLabel)
        assertNull(book.progressPositionMs)
        assertNull(book.progressPageIndex)
        assertNull(book.lastReadAtMillis)
        assertEquals(BookReadStatus.UNREAD, book.readStatus)
        assertTrue(currentlyReadingBooks(listOf(book)).isEmpty())
    }

    @Test
    fun `parseBooks retains every exact BookOrbit read state and rejects unknown states`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-statuses",
            payload = """
                {
                  "items": [
                    {"id":"unread","title":"Unread","readStatus":{"status":"unread"}},
                    {"id":"want","title":"Want","readStatus":{"status":"want_to_read"}},
                    {"id":"reading","title":"Reading","readStatus":{"status":"reading"}},
                    {"id":"hold","title":"Hold","readStatus":{"status":"on_hold"}},
                    {"id":"rereading","title":"Rereading","readStatus":{"status":"rereading"}},
                    {"id":"read","title":"Read","readStatus":{"status":"read"}},
                    {"id":"skimmed","title":"Skimmed","readStatus":{"status":"skimmed"}},
                    {"id":"abandoned","title":"Abandoned","readStatus":{"status":"abandoned"}},
                    {"id":"unknown","title":"Unknown","readStatus":{"status":"paused"}},
                    {"id":"missing","title":"Missing"}
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals(
            BookReadStatus.entries + listOf(null, null),
            books.map { it.readStatus }
        )
    }

    @Test
    fun `parseBooks accepts alternate progress containers and percentage names`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-progress",
            payload = """
                {
                  "items": [
                    {
                      "id": "book-progress",
                      "title": "Alternate Progress",
                      "files": [{"id":"file-progress","format":"epub"}],
                      "progress": {"progressPercent": 42}
                    }
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals(42f, books.single().progressPercent)
        assertEquals("42%", books.single().progressLabel)
    }

    @Test
    fun `parseBooks falls back to cover endpoint when cover metadata exists without a url`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-5",
            payload = """
                {
                  "items": [
                    {
                      "id": "book-6",
                      "title": "Derived Cover",
                      "files": [
                        {"id": "file-6", "format": "application/epub+zip"}
                      ],
                      "coverImage": {"id": "cover-asset"}
                    }
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals("https://example.test/api/v1/books/book-6/cover", books.single().coverUrl)
    }

    @Test
    fun `parseBooks resolves a cover endpoint from cover source metadata`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-cover",
            payload = """{"items":[{"id":"book-cover","title":"Covered","coverSource":"extracted"}]}""",
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals("https://example.test/api/v1/books/book-cover/cover", books.single().coverUrl)
    }

    @Test
    fun `parseBooks maps series read state and shelf timestamps`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "lib-6",
            payload = """
                {
                  "items": [{
                    "id": "book-7",
                    "title": "Orbit Two",
                    "files": [{"id": "file-7", "format": "epub"}],
                    "series": {"id": "series-1", "name": "Orbit Saga", "position": 2},
                    "createdAt": "2026-07-01T10:00:00Z",
                    "updatedAt": "2026-07-02T10:00:00Z",
                    "readingProgress": {
                      "percentage": 100,
                      "completedAt": "2026-07-03T10:00:00Z"
                    }
                  }]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        val book = books.single()
        assertEquals("series-1", book.seriesId)
        assertEquals("Orbit Saga", book.seriesName)
        assertEquals(2.0, book.seriesIndex)
        assertTrue(book.isRead)
        assertTrue(book.addedAtMillis != null)
        assertTrue(book.updatedAtMillis!! > book.addedAtMillis!!)
        assertTrue(book.lastReadAtMillis!! > book.updatedAtMillis!!)
    }

    @Test
    fun `parseReaderProgress hydrates the matching ebook file`() {
        val book = BookSummary(
            libraryId = "lib-progress",
            id = "book-progress",
            fileId = "file-primary",
            title = "Progress EPUB",
            mediaKind = MediaKind.EPUB
        )

        val hydrated = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """
                [
                  {"fileId":"file-secondary","percentage":12.0,"pageNumber":2},
                  {"fileId":"file-primary","percentage":63.5,"pageNumber":17}
                ]
            """.trimIndent()
        )

        assertEquals(63.5f, hydrated.progressPercent)
        assertEquals(16, hydrated.progressPageIndex)
        assertEquals("63.5%", hydrated.progressLabel)
    }

    @Test
    fun `parseReaderProgress records the server percent only from the matching entry`() {
        val book = BookSummary(
            libraryId = "lib-progress",
            id = "book-progress",
            fileId = "file-primary",
            title = "Progress EPUB",
            mediaKind = MediaKind.EPUB,
            progressPercent = 10f
        )

        val hydrated = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """[{"fileId":"file-primary","percentage":63.5}]"""
        )
        val noPercentage = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """[{"fileId":"file-primary","pageNumber":4}]"""
        )
        val otherFile = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """[{"fileId":"file-secondary","percentage":63.5}]"""
        )

        assertEquals(63.5f, hydrated.serverProgressPercent)
        assertNull(noPercentage.serverProgressPercent)
        assertNull(otherFile.serverProgressPercent)
        assertEquals(10f, otherFile.progressPercent)
    }

    @Test
    fun `parseReaderProgress hydrates matching audiobook position and preserves mismatched file`() {
        val book = BookSummary(
            libraryId = "lib-progress",
            id = "audio-progress",
            fileId = "audio-file",
            title = "Progress Audiobook",
            mediaKind = MediaKind.AUDIO,
            progressPercent = 4f,
            progressPositionMs = 4_000L
        )

        val hydrated = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """{"percentage":48.25,"currentFileId":"audio-file","positionSeconds":91.375}"""
        )
        val mismatched = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """{"percentage":99,"currentFileId":"other-file","positionSeconds":999}"""
        )

        assertEquals(48.25f, hydrated.progressPercent)
        assertEquals(91_375L, hydrated.progressPositionMs)
        assertEquals("48.25%", hydrated.progressLabel)
        assertEquals(book, mismatched)
    }

    @Test
    fun `parseReaderProgress resolves currentFileId against ordered available files`() {
        val book = BookSummary(
            libraryId = "lib-progress",
            id = "audio-progress-36",
            fileId = "mp3-1",
            title = "Gone Girl",
            mediaKind = MediaKind.AUDIO,
            coverUrl = "https://example.test/cover.jpg",
            readStatus = BookReadStatus.READING,
            audioChapters = listOf(AudiobookChapter("Part One", 0L))
        )
        val availableFiles = listOf(
            BookFileOption(
                book = book.copy(fileId = "mp3-1", format = "mp3", streamUrl = "https://example.test/mp3-1"),
                filename = "01.mp3",
                durationMs = 100_000L
            ),
            BookFileOption(
                book = book.copy(fileId = "mp3-2", format = "mp3", streamUrl = "https://example.test/mp3-2"),
                filename = "02.mp3",
                durationMs = 200_000L
            )
        )

        val hydrated = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """{"percentage":40.0,"currentFileId":"mp3-2","positionSeconds":30.0}""",
            availableFiles = availableFiles
        )

        assertEquals("mp3-2", hydrated.fileId)
        assertEquals("https://example.test/mp3-2", hydrated.streamUrl)
        assertEquals(30_000L, hydrated.progressPositionMs)
        assertEquals(40.0f, hydrated.progressPercent)
        assertEquals("Gone Girl", hydrated.title)
        assertEquals("https://example.test/cover.jpg", hydrated.coverUrl)
        assertEquals(listOf(AudiobookChapter("Part One", 0L)), hydrated.audioChapters)
        assertEquals(BookReadStatus.READING, hydrated.readStatus)
    }

    @Test
    fun `parseReaderProgress falls back safely when currentFileId is unknown`() {
        val book = BookSummary(
            libraryId = "lib-progress",
            id = "audio-progress-36",
            fileId = "mp3-1",
            title = "Gone Girl",
            mediaKind = MediaKind.AUDIO
        )
        val availableFiles = listOf(
            BookFileOption(book = book.copy(fileId = "mp3-1"), durationMs = 100_000L),
            BookFileOption(book = book.copy(fileId = "mp3-2"), durationMs = 200_000L)
        )

        val hydrated = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """{"percentage":40.0,"currentFileId":"deleted-file","positionSeconds":30.0}""",
            availableFiles = availableFiles
        )

        assertEquals(book, hydrated)
    }

    @Test
    fun `parseReaderProgress preserves local fields omitted by an incomplete server response`() {
        val book = BookSummary(
            libraryId = "lib-progress",
            id = "book-progress",
            fileId = "file-primary",
            title = "Progress EPUB",
            mediaKind = MediaKind.EPUB,
            progressPositionMs = 18_000L,
            progressPageIndex = 4
        )

        val hydrated = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """[{"fileId":"file-primary","percentage":22.5}]"""
        )

        assertEquals(22.5f, hydrated.progressPercent)
        assertEquals(18_000L, hydrated.progressPositionMs)
        assertEquals(4, hydrated.progressPageIndex)
    }

    @Test
    fun `parseBookDetail maps descriptive publication and file metadata`() {
        val fallback = BookSummary(
            libraryId = "lib-7",
            id = "book-8",
            fileId = "file-8",
            title = "Fallback title",
            localPath = "/downloads/book-8.epub"
        )

        val detail = BookOrbitPayloadParser.parseBookDetail(
            fallback = fallback,
            payload = """
                {
                  "id": "book-8",
                  "libraryId": "lib-7",
                  "libraryName": "Fiction",
                  "title": "The Native Orbit",
                  "subtitle": "A Reader Story",
                  "description": "<p>A detailed <strong>synopsis</strong>.</p>",
                  "publisher": "Orbit Press",
                  "publishedDate": "2026-06-20",
                  "language": "en",
                  "pageCount": 321,
                  "isbn10": "1234567890",
                  "isbn13": "9781234567897",
                  "rating": 4.25,
                  "authors": [{"name": "Ada Reader"}],
                  "narrators": [{"name": "Nora Voice"}],
                  "audioMetadata": {
                    "chapters": [
                      {"title": "Second", "startMs": 120000},
                      {"title": "Opening", "startMs": 0}
                    ]
                  },
                  "genres": ["Science Fiction", {"name": "Adventure"}],
                  "tags": ["Owned"],
                  "files": [
                    {"id": "file-8", "role": "primary", "format": "epub", "sizeBytes": 1048576},
                    {"id": "audio-8", "format": "mp3", "sizeBytes": 2097152, "durationSeconds": 7200}
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertNull(detail.userRating)
        assertEquals("The Native Orbit", detail.book.title)
        assertEquals("Ada Reader", detail.book.author)
        assertEquals("/downloads/book-8.epub", detail.book.localPath)
        assertEquals("A Reader Story", detail.subtitle)
        assertEquals("Orbit Press", detail.publisher)
        assertEquals(321, detail.pageCount)
        assertEquals(listOf("Science Fiction", "Adventure"), detail.genres)
        assertEquals(listOf("Nora Voice"), detail.narrators)
        assertEquals(2, detail.fileCount)
        assertEquals(3_145_728L, detail.totalSizeBytes)
        assertEquals(7_200L, detail.durationSeconds)
        assertEquals(
            listOf(
                AudiobookChapter("Opening", 0L),
                AudiobookChapter("Second", 120_000L)
            ),
            detail.audioChapters
        )
        assertEquals(detail.audioChapters, detail.book.audioChapters)
    }

    @Test
    fun `parseBookDetail preserves ordered multi-file audio durations and aggregate total`() {
        val fallback = BookSummary(
            libraryId = "lib-36",
            id = "book-36",
            fileId = "mp3-1",
            title = "Fallback title"
        )

        val detail = BookOrbitPayloadParser.parseBookDetail(
            fallback = fallback,
            payload = """
                {
                  "id": "book-36",
                  "title": "Gone Girl",
                  "folderPath": "/books/test/Gone Girl",
                  "audioMetadata": {
                    "chapters": [
                      {"title": "Part One", "startMs": 0},
                      {"title": "Disc Two", "startMs": 301265},
                      {"title": "Final Part", "startMs": 651265}
                    ]
                  },
                  "files": [
                    {"id": "mp3-1", "format": "mp3", "role": "content", "filename": "01.mp3", "absolutePath": "/books/test/Gone Girl/CD 1/01.mp3", "durationSeconds": 100.765},
                    {"id": "mp3-2", "format": "mp3", "role": "content", "filename": "02.mp3", "absolutePath": "/books/test/Gone Girl/CD 1/02.mp3", "durationSeconds": 200.5},
                    {"id": "mp3-3", "format": "mp3", "role": "content", "filename": "01.mp3", "absolutePath": "/books/test/Gone Girl/CD 2/01.mp3", "durationSeconds": 50},
                    {"id": "mp3-4", "format": "mp3", "role": "content", "filename": "02.mp3", "absolutePath": "/books/test/Gone Girl/CD 2/02.mp3", "durationSeconds": 300},
                    {"id": "mp3-5", "format": "mp3", "role": "content", "filename": "03.mp3", "absolutePath": "/books/test/Gone Girl/CD 2/03.mp3", "durationSeconds": 150},
                    {"id": "m4b-alternate", "format": "m4b", "role": "content", "filename": "Gone Girl.m4b", "absolutePath": "/books/test/Gone Girl/Gone Girl.m4b", "durationSeconds": 801}
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals(
            listOf("mp3-1", "mp3-2", "mp3-3", "mp3-4", "mp3-5", "m4b-alternate"),
            detail.availableFiles.map { it.fileId }
        )
        assertEquals(
            listOf(100_765L, 200_500L, 50_000L, 300_000L, 150_000L, 801_000L),
            detail.availableFiles.map { it.durationMs }
        )
        assertEquals(
            listOf("/books/test/Gone Girl"),
            detail.availableFiles.mapNotNull { it.groupingPath }.distinct()
        )
        assertEquals(2, availableFileGroups(detail.availableFiles).size)
        assertEquals(
            listOf("mp3-1", "mp3-2", "mp3-3", "mp3-4", "mp3-5"),
            AudiobookTimeline.selectedPlaybackAudioFiles(detail.availableFiles, "mp3-2").map { it.fileId }
        )
        assertEquals(801L, detail.durationSeconds)
    }

    @Test
    fun `parseBookDetail exposes compatible available files and excludes JSON attachments`() {
        val fallback = BookSummary(
            libraryId = "lib-1",
            id = "book-25525",
            fileId = "file-epub",
            title = "Example book",
            coverAspectRatio = CoverAspectRatio.SQUARE
        )

        val detail = BookOrbitPayloadParser.parseBookDetail(
            fallback = fallback,
            payload = """
                {
                  "id": "book-25525",
                  "title": "Example book",
                  "files": [
                    {"id":"file-epub","format":"epub","role":"primary","filename":"book.epub","sizeBytes":100},
                    {"id":"file-m4b","format":"m4b","filename":"book.m4b","sizeBytes":200},
                    {"id":"file-json","format":"json","filename":"book.json","sizeBytes":30}
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals(3, detail.fileCount)
        assertEquals(listOf("file-epub", "file-m4b"), detail.availableFiles.map { it.fileId })
        assertEquals(listOf(MediaKind.EPUB, MediaKind.AUDIO), detail.availableFiles.map { it.mediaKind })
        assertEquals(CoverAspectRatio.SQUARE, detail.book.coverAspectRatio)
        assertEquals(
            listOf(CoverAspectRatio.SQUARE, CoverAspectRatio.SQUARE),
            detail.availableFiles.map { it.book.coverAspectRatio }
        )
    }

    @Test
    fun `parseBookDetail retains duplicate format metadata and disambiguates identical labels`() {
        val fallback = BookSummary(
            libraryId = "lib-1",
            id = "book-1",
            fileId = "epub-123456",
            title = "Example book"
        )

        val detail = BookOrbitPayloadParser.parseBookDetail(
            fallback = fallback,
            payload = """
                {
                  "id": "book-1",
                  "title": "Example book",
                  "files": [
                    {"id":"epub-123456","format":"epub","role":"alternate","filename":"book.epub","sizeBytes":100},
                    {"id":"epub-654321","format":"epub","role":"alternate","filename":"book.epub","sizeBytes":100},
                    {"id":"epub-revised","format":"epub","role":"alternate","filename":"book-revised.epub","sizeBytes":200}
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals(listOf("book.epub", "book.epub", "book-revised.epub"), detail.availableFiles.map { it.filename })
        assertEquals(listOf(100L, 100L, 200L), detail.availableFiles.map { it.sizeBytes })
        assertEquals(listOf("alternate", "alternate", "alternate"), detail.availableFiles.map { it.role })

        val labels = availableFileDisplayLabels(detail.availableFiles)
        assertEquals("EPUB · book.epub · file 123456", labels.getValue("epub-123456").title)
        assertEquals("Alternate · 100 B", labels.getValue("epub-123456").metadata)
        assertEquals("EPUB · book-revised.epub", labels.getValue("epub-revised").title)
        assertEquals("Alternate · 200 B", labels.getValue("epub-revised").metadata)
    }

    @Test
    fun `parseBookDetail preserves a non-primary preferred file`() {
        val fallback = BookSummary(
            libraryId = "lib-1",
            id = "book-25525",
            fileId = "file-m4b",
            title = "Example book",
            mediaKind = MediaKind.AUDIO
        )

        val detail = BookOrbitPayloadParser.parseBookDetail(
            fallback = fallback,
            payload = """
                {
                  "id": "book-25525",
                  "title": "Example book",
                  "files": [
                    {"id":"file-epub","format":"epub","role":"primary"},
                    {"id":"file-m4b","format":"m4b"}
                  ]
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals("file-m4b", detail.book.fileId)
        assertEquals("m4b", detail.book.format)
        assertEquals(MediaKind.AUDIO, detail.book.mediaKind)
    }

    @Test
    fun `CAWPILE availability requires server feature and account setting`() {
        val enabled = BookOrbitPayloadParser.parseCawpileRatingAvailability(
            """{"features":["cawpile-ratings","cawpile-half-stars"]}""",
            """{"settings":{"cawpileRatings":true}}"""
        )
        assertEquals(CawpileRatingAvailability(enabled = true, supportsHalfStarConversion = true), enabled)

        val disabledByAccount = BookOrbitPayloadParser.parseCawpileRatingAvailability(
            """{"features":["cawpile-ratings","cawpile-half-stars"]}""",
            """{"user":{"settings":{"cawpileRatings":false}}}"""
        )
        assertEquals(CawpileRatingAvailability(), disabledByAccount)

        val serverWithoutHalfStarConversion = BookOrbitPayloadParser.parseCawpileRatingAvailability(
            """{"features":["cawpile-ratings"]}""",
            """{"settings":{"cawpileRatings":true}}"""
        )
        assertEquals(CawpileRatingAvailability(enabled = true, supportsHalfStarConversion = false), serverWithoutHalfStarConversion)
    }


    @Test
    fun `parseBookDetail preserves exact supported half star ratings`() {
        val fallback = BookSummary(libraryId = "lib", id = "book", fileId = null, title = "Book")
        (1..10).forEach { halfStep ->
            val rating = halfStep / 2.0
            val detail = BookOrbitPayloadParser.parseBookDetail(
                fallback,
                """{"ratingExact":$rating}""",
                emptyMap(),
                "https://example.test"
            )
            assertEquals(rating, detail.userRating)
        }
        val preferredExactRating = BookOrbitPayloadParser.parseBookDetail(
            fallback,
            """{"ratingExact":4.5,"rating":5}""",
            emptyMap(),
            "https://example.test"
        )
        assertEquals(4.5, preferredExactRating.userRating)
        val nullExactRating = BookOrbitPayloadParser.parseBookDetail(
            fallback,
            """{"ratingExact":null,"rating":4}""",
            emptyMap(),
            "https://example.test"
        )
        assertEquals(4.0, nullExactRating.userRating)
        listOf("0", "5.25", "6", "null").forEach { rating ->
            val detail = BookOrbitPayloadParser.parseBookDetail(fallback, """{"ratingExact":$rating}""", emptyMap(), "https://example.test")
            assertNull(detail.userRating)
        }
    }

    @Test
    fun `parseBookDetail preserves a complete CAWPILE rating and rejects incomplete scores`() {
        val fallback = BookSummary(libraryId = "lib", id = "book", fileId = null, title = "Book")
        val detail = BookOrbitPayloadParser.parseBookDetail(
            fallback,
            """{"cawpile":{"variant":"fiction","scores":{"c":10,"a":8,"w":7,"p":9,"i":6,"l":8,"e":9},"score":8.1}}""",
            emptyMap(),
            "https://example.test"
        )

        assertEquals(
            CawpileRating(
                variant = CawpileVariant.FICTION,
                scores = CawpileScores(c = 10, a = 8, w = 7, p = 9, i = 6, l = 8, e = 9)
            ),
            detail.cawpile
        )
        assertEquals(8.1, detail.cawpile?.score)
        assertEquals(4.0, detail.cawpile?.derivedStars)

        val incomplete = BookOrbitPayloadParser.parseBookDetail(
            fallback,
            """{"cawpile":{"variant":"fiction","scores":{"c":10,"a":8}}}""",
            emptyMap(),
            "https://example.test"
        )
        assertNull(incomplete.cawpile)
    }


    @Test
    fun `parseSeriesDetail maps server summary and orders all books`() {
        val detail = BookOrbitPayloadParser.parseSeriesDetail(
            seriesId = "series-2",
            payload = """
                {
                  "items": [
                    {"id":"book-10","title":"Second","seriesId":"series-2","seriesName":"Orbit Run","seriesIndex":2},
                    {"id":"book-9","title":"First","seriesId":"series-2","seriesName":"Orbit Run","seriesIndex":1}
                  ],
                  "seriesInfo": {
                    "id": "series-2",
                    "name": "Orbit Run",
                    "bookCount": 3,
                    "readCount": 1,
                    "authors": ["Ada Reader", "Lin Author"],
                    "possibleGaps": [1.5, 3]
                  }
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals("Orbit Run", detail.name)
        assertEquals(3, detail.bookCount)
        assertEquals(1, detail.readCount)
        assertEquals(listOf("Ada Reader", "Lin Author"), detail.authors)
        assertEquals(listOf(1.5, 3.0), detail.possibleGaps)
        assertEquals(listOf("First", "Second"), detail.books.map { it.title })
    }

    @Test
    fun `parseSeriesDetail retains server totals when a page contains fewer books`() {
        val detail = BookOrbitPayloadParser.parseSeriesDetail(
            seriesId = "series-large",
            payload = """
                {
                  "items": [{"id":"book-1","title":"First","seriesIndex":1}],
                  "total": 125,
                  "page": 0,
                  "size": 100,
                  "seriesInfo": {
                    "id": "series-large",
                    "name": "Long Series",
                    "bookCount": 125,
                    "readCount": 37,
                    "authors": [],
                    "possibleGaps": []
                  }
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals(125, detail.bookCount)
        assertEquals(37, detail.readCount)
        assertEquals(1, detail.books.size)
    }

    @Test
    fun `parseSeriesBooksPage keeps response pagination separate from series metadata`() {
        val page = BookOrbitPayloadParser.parseSeriesBooksPage(
            seriesId = "accel-world",
            payload = """
                {
                  "items": [
                    {"id":"book-1","title":"First","seriesIndex":1},
                    {"id":"book-2","title":"Second","seriesIndex":2}
                  ],
                  "total": 27,
                  "page": 0,
                  "size": 100,
                  "seriesInfo": {
                    "id": "accel-world",
                    "name": "Accel World",
                    "bookCount": 22,
                    "readCount": 4
                  }
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals(27, page.total)
        assertEquals(0, page.page)
        assertEquals(100, page.size)
        assertEquals(27, page.seriesInfo.bookCount)
        assertEquals(27, page.seriesInfo.responseTotal)
        assertEquals(22, page.seriesInfo.metadataBookCount)
        assertEquals(2, page.books.size)
    }

    @Test
    fun `parseSeriesBooksPage applies scoped library when book cards omit ownership`() {
        val page = BookOrbitPayloadParser.parseSeriesBooksPage(
            seriesId = "cross-library-series",
            payload = """
                {
                  "items": [
                    {"id":"book-1","title":"First","seriesIndex":1},
                    {"id":"book-2","title":"Second","seriesIndex":2}
                  ],
                  "total": 2,
                  "page": 0,
                  "size": 100,
                  "seriesInfo": {
                    "id": "cross-library-series",
                    "name": "Cross-library Series",
                    "bookCount": 2,
                    "readCount": 0
                  }
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test",
            libraryId = "library-2"
        )

        assertEquals(listOf("library-2", "library-2"), page.books.map { it.libraryId })
    }

    @Test
    fun `parse catalog pages maps counts and resolves relative images`() {
        val series = BookOrbitPayloadParser.parseSeriesCatalogPage(
            payload = """
                {
                  "items": [{
                    "id": "series-1",
                    "name": "Orbit Run",
                    "authors": [{"name": "Ada Reader"}],
                    "bookCount": 8,
                    "readCount": 3,
                    "lastAddedAt": 1720000000000,
                    "cover": {"url": "/media/series-1.jpg"}
                  }],
                  "total": 1,
                  "page": 0,
                  "size": 100
                }
            """.trimIndent(),
            serverBase = "https://example.test"
        )
        assertEquals(1720000000000L, series.items.single().lastAddedAtMillis)
        val authors = BookOrbitPayloadParser.parseAuthorCatalogPage(
            payload = """
                {
                  "items": [{
                    "id": "author-1",
                    "name": "Ada Reader",
                    "bookCount": 12,
                    "photo": {"path": "images/ada.jpg"}
                  }],
                  "total": 1,
                  "page": 0,
                  "size": 100
                }
            """.trimIndent(),
            serverBase = "https://example.test"
        )

        assertEquals(1, series.total)
        assertEquals(listOf("Ada Reader"), series.items.single().authors)
        assertEquals("https://example.test/media/series-1.jpg", series.items.single().coverUrl)
        assertEquals("https://example.test/images/ada.jpg", authors.items.single().photoUrl)
        assertEquals(12, authors.items.single().bookCount)
    }

    @Test
    fun `parseAuthorBooksPage does not fabricate an author name when the response omits it`() {
        val page = BookOrbitPayloadParser.parseAuthorBooksPage(
            authorId = "author-unknown-name",
            payload = """{"items":[],"total":0}""",
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals("author-unknown-name", page.author.id)
        assertEquals("", page.author.name)
    }

    @Test
    fun `parseSeriesCatalogPage uses the representative book thumbnail from current server payloads`() {
        val series = BookOrbitPayloadParser.parseSeriesCatalogPage(
            payload = """
                {"items":[{"id":"series-fallback","name":"Fallback Series","coverBookIds":[42,57]}]}
            """.trimIndent(),
            serverBase = "https://example.test"
        )

        assertEquals(
            "https://example.test/api/v1/books/42/thumbnail",
            series.items.single().coverUrl
        )
        assertEquals("42", series.items.single().coverBookId)
    }

    @Test
    fun `parseSeriesCatalogPage does not invent a nonexistent series cover route`() {
        val series = BookOrbitPayloadParser.parseSeriesCatalogPage(
            payload = """{"items":[{"id":"series-without-cover","name":"No Cover Series"}]}""",
            serverBase = "https://example.test"
        )

        assertEquals(null, series.items.single().coverUrl)
    }

    @Test
    fun `parseReaderProgress reads one based pdf page numbers`() {
        val book = BookSummary(
            libraryId = "lib-progress",
            id = "pdf-progress",
            fileId = "pdf-file",
            title = "Progress PDF",
            mediaKind = MediaKind.PDF
        )

        val hydrated = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """[{"fileId":"pdf-file","percentage":63.5,"pageNumber":9}]"""
        )

        assertEquals(8, hydrated.progressPageIndex)
    }

    @Test
    fun `parseReaderProgress reads one based comic page numbers`() {
        val book = BookSummary(
            libraryId = "lib-progress",
            id = "comic-progress",
            fileId = "comic-file",
            title = "Progress Comic",
            mediaKind = MediaKind.COMIC
        )

        val hydrated = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """[{"fileId":"comic-file","percentage":40.0,"pageNumber":12}]"""
        )
        val firstPage = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """[{"fileId":"comic-file","pageNumber":1}]"""
        )

        assertEquals(11, hydrated.progressPageIndex)
        assertEquals(0, firstPage.progressPageIndex)
        assertEquals("Page 1", firstPage.progressLabel)
    }

    @Test
    fun `parseReaderProgress round trips the page number this app uploads`() {
        val book = BookSummary(
            libraryId = "lib-progress",
            id = "pdf-progress",
            fileId = "7",
            title = "Progress PDF",
            mediaKind = MediaKind.PDF
        )
        val uploaded = buildProgressPayload(
            ProgressUpdate(
                id = "progress-1",
                serverUrl = "https://example.test",
                bookId = "pdf-progress",
                fileId = "7",
                mediaKind = MediaKind.PDF,
                positionMs = 0L,
                pageIndex = 6,
                progressPercent = 2.1f,
                updatedAtMillis = 1L
            )
        )!!.put("fileId", "7")

        val hydrated = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = "[$uploaded]"
        )

        assertEquals(6, hydrated.progressPageIndex)
    }

    @Test
    fun `parseReaderProgress records the server page only when the entry has one`() {
        val book = BookSummary(
            libraryId = "lib-progress",
            id = "pdf-progress",
            fileId = "pdf-file",
            title = "Progress PDF",
            mediaKind = MediaKind.PDF,
            progressPercent = 3.8f,
            progressPageIndex = 10
        )

        val withPage = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """[{"fileId":"pdf-file","percentage":0.4,"pageNumber":1}]"""
        )
        val withoutPage = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = """[{"fileId":"pdf-file","percentage":0.4}]"""
        )

        assertEquals(0, withPage.serverProgressPageIndex)
        assertEquals(0, withPage.progressPageIndex)
        assertEquals(0.4f, withoutPage.serverProgressPercent)
        assertNull(withoutPage.serverProgressPageIndex)
        assertEquals(10, withoutPage.progressPageIndex)
    }

    @Test
    fun `parseReaderProgress round trips the first page this app uploads`() {
        val book = BookSummary(
            libraryId = "lib-progress",
            id = "comic-progress",
            fileId = "7",
            title = "Progress Comic",
            mediaKind = MediaKind.COMIC,
            progressPageIndex = 10
        )
        val uploaded = buildProgressPayload(
            ProgressUpdate(
                id = "progress-1",
                serverUrl = "https://example.test",
                bookId = "comic-progress",
                fileId = "7",
                mediaKind = MediaKind.COMIC,
                positionMs = 0L,
                pageIndex = 0,
                progressPercent = 0.5f,
                updatedAtMillis = 1L
            )
        )!!.put("fileId", "7")

        val hydrated = BookOrbitPayloadParser.parseReaderProgress(
            book = book,
            payload = "[$uploaded]"
        )

        assertEquals(0, hydrated.serverProgressPageIndex)
        assertEquals(0, hydrated.progressPageIndex)
    }

    @Test(expected = UserFacingException::class)
    fun `parseLibraries rejects malformed payloads with a user facing error`() {
        BookOrbitPayloadParser.parseLibraries("{not-json")
    }

    @Test
    fun `parseBookDetail keeps string provider ids and ignores null, blank and non string values`() {
        val detail = BookOrbitPayloadParser.parseBookDetail(
            fallback = BookSummary(
                libraryId = "lib-1",
                id = "book-1",
                fileId = "file-1",
                title = "Fallback Title",
                mediaKind = MediaKind.EPUB
            ),
            payload = """
                {
                  "id": "book-1",
                  "title": "Detail Title",
                  "providerIds": {
                    "google": "abc123",
                    "goodreads": "",
                    "amazon": null,
                    "openLibrary": "OL123M",
                    "aladin": "12345",
                    "hardcover": 9876
                  }
                }
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertEquals(
            setOf(
                BookProviderId("google", "abc123"),
                BookProviderId("openLibrary", "OL123M"),
                BookProviderId("aladin", "12345")
            ),
            detail.providerIds.toSet()
        )
    }

    @Test
    fun `parseBookDetail returns no provider ids when providerIds is absent`() {
        val detail = BookOrbitPayloadParser.parseBookDetail(
            fallback = BookSummary(
                libraryId = "lib-1",
                id = "book-1",
                fileId = "file-1",
                title = "Fallback Title",
                mediaKind = MediaKind.EPUB
            ),
            payload = """{"id": "book-1", "title": "Detail Title"}""",
            downloads = emptyMap(),
            serverBase = "https://example.test"
        )

        assertTrue(detail.providerIds.isEmpty())
    }

    @Test
    fun `parseBookReadingSessions preserves analytics fields and skips invalid items`() {
        val result = BookOrbitPayloadParser.parseBookReadingSessions(
            """
                {
                  "items": [
                    {
                      "id": 7,
                      "startedAt": "2026-07-26T10:00:00.000Z",
                      "endedAt": "2026-07-26T10:42:00.000Z",
                      "durationSeconds": 2520,
                      "progressDelta": 4.5,
                      "endProgress": 37.25,
                      "format": "M4B",
                      "source": "web"
                    },
                    {"title": "missing id"}
                  ],
                  "total": 1,
                  "page": 1,
                  "pageSize": 20,
                  "stats": {"totalSessions": 12, "totalSeconds": 3600, "progressDelta": 25.5}
                }
            """.trimIndent()
        )

        assertEquals(1, result.items.size)
        assertEquals("7", result.items.single().id)
        assertEquals(2520L, result.items.single().durationSeconds)
        assertEquals(37.25, result.items.single().endProgress)
        assertEquals(12, result.stats?.totalSessions)
        assertEquals(3600L, result.stats?.totalDurationSeconds)
    }

    @Test
    fun `parseReadingAttempts preserves nullable outcomes and ignores unknown fields`() {
        val result = BookOrbitPayloadParser.parseReadingAttempts(
            """
                {
                  "items": [
                    {
                      "id": 4,
                      "bookId": 9,
                      "startedOn": "2026-07-01",
                      "endedOn": null,
                      "outcome": null,
                      "origin": "bookorbit",
                      "externalProvider": null,
                      "externalId": null,
                      "totalSessions": 3,
                      "totalSeconds": 900,
                      "createdAt": "2026-07-01T10:00:00Z",
                      "updatedAt": "2026-07-02T10:00:00Z",
                      "newServerField": "ignored"
                    },
                    {"id": 5, "outcome": "completed"}
                  ],
                  "total": 2,
                  "page": 1,
                  "pageSize": 20
                }
            """.trimIndent()
        )

        assertEquals(2, result.items.size)
        assertEquals("4", result.items[0].id)
        assertEquals(null, result.items[0].outcome)
        assertEquals("9", result.items[0].bookId)
        assertEquals(ReadingAttemptOutcome.COMPLETED, result.items[1].outcome)
    }

    @Test
    fun `reading history paths clamp pagination and encode book id`() {
        assertEquals(
            "/api/v1/books/book%2F9/sessions?page=1&pageSize=1",
            bookReadingSessionsPath("book/9", page = 0, pageSize = 0)
        )
        assertEquals(
            "/api/v1/books/book%2F9/reading-attempts?page=2&pageSize=20",
            bookReadingAttemptsPath("book/9", page = 2, pageSize = 20)
        )
    }

    @Test
    fun `parse user statistics summary and daily reading`() {
        val summary = BookOrbitPayloadParser.parseUserStatisticsSummary(
            """{"trackedBooks":12,"startedBooks":8,"inProgressBooks":3,"completedBooks":5,"meanProgressPercent":42.5}"""
        )
        val daily = BookOrbitPayloadParser.parseUserDailyReading(
            """[{"day":"2026-07-26","readingSeconds":3661,"progressDelta":2.5,"eventsCount":4}]"""
        )

        assertEquals(12, summary.trackedBooks)
        assertEquals(5, summary.completedBooks)
        assertEquals(42.5, summary.meanProgressPercent, 0.001)
        assertEquals(1, daily.size)
        assertEquals("2026-07-26", daily[0].day)
        assertEquals(3661L, daily[0].readingSeconds)
        assertEquals(4, daily[0].eventsCount)
    }

    private fun fileOption(fileId: String?, localPath: String? = null) = BookFileOption(
        book = BookSummary(
            libraryId = "lib",
            id = "book-1",
            fileId = fileId,
            title = "Book",
            localPath = localPath
        )
    )

    @Test
    fun `resolveInitialSelectedFileId selects the one downloaded alternate`() {
        val availableFiles = listOf(
            fileOption("f1", localPath = null),
            fileOption("f2", localPath = "/local/f2.epub"),
            fileOption("f3", localPath = null)
        )

        val selected = resolveInitialSelectedFileId(
            availableFiles = availableFiles,
            localFilePathOverrides = emptyMap(),
            currentFileId = "f1"
        )

        assertEquals("f2", selected)
    }

    @Test
    fun `resolveInitialSelectedFileId picks first downloaded when multiple are downloaded preserving available-file order`() {
        val availableFiles = listOf(
            fileOption("f1", localPath = null),
            fileOption("f2", localPath = "/local/f2.epub"),
            fileOption("f3", localPath = "/local/f3.epub")
        )

        val selected = resolveInitialSelectedFileId(
            availableFiles = availableFiles,
            localFilePathOverrides = emptyMap(),
            currentFileId = "f1"
        )

        assertEquals("f2", selected)
    }

    @Test
    fun `resolveInitialSelectedFileId falls back to current file id when none are downloaded`() {
        val availableFiles = listOf(
            fileOption("f1", localPath = null),
            fileOption("f2", localPath = null)
        )

        val selected = resolveInitialSelectedFileId(
            availableFiles = availableFiles,
            localFilePathOverrides = emptyMap(),
            currentFileId = "f1"
        )

        assertEquals("f1", selected)
    }

    @Test
    fun `resolveInitialSelectedFileId prefers local file path override over option local path`() {
        val availableFiles = listOf(
            fileOption("f1", localPath = "/local/f1.epub"),
            fileOption("f2", localPath = null)
        )

        val selected = resolveInitialSelectedFileId(
            availableFiles = availableFiles,
            localFilePathOverrides = mapOf("f1" to null, "f2" to "/local/f2.epub"),
            currentFileId = "f1"
        )

        assertEquals("f2", selected)
    }

    @Test
    fun `resolveInitialSelectedFileId falls back to current file id when metadata is unavailable`() {
        val selected = resolveInitialSelectedFileId(
            availableFiles = emptyList(),
            localFilePathOverrides = emptyMap(),
            currentFileId = "f1"
        )

        assertEquals("f1", selected)

        val selectedBlank = resolveInitialSelectedFileId(
            availableFiles = listOf(fileOption("f1", localPath = "   ")),
            localFilePathOverrides = emptyMap(),
            currentFileId = "f1"
        )

        assertEquals("f1", selectedBlank)
    }

    @Test
    fun `parseBooks exposes supported formats in deterministic order without duplicates`() {
        val books = BookOrbitPayloadParser.parseBooks(
            libraryId = "library",
            payload = """
                {"items":[{"id":"book-1","title":"Formats","files":[
                    {"id":"audio","format":"m4b"},
                    {"id":"json","format":"json"},
                    {"id":"pdf","format":"application/pdf"},
                    {"id":"epub-a","format":"epub"},
                    {"id":"epub-b","format":"application/epub+zip"},
                    {"id":"comic","format":"cbz"}
                ]}]}
            """.trimIndent(),
            downloads = emptyMap(),
            serverBase = "https://books.example.test"
        )

        assertEquals(listOf("EPUB", "PDF", "CBZ", "AUDIO"), books.single().availableFormats)
        assertEquals("Audiobook", books.single().availableFileFormatsById["audio"])
        assertEquals("PDF", books.single().availableFileFormatsById["pdf"])
        assertEquals("EPUB", books.single().availableFileFormatsById["epub-a"])
        assertFalse(books.single().availableFileFormatsById.containsKey("json"))
    }
}
