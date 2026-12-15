package com.vangeaux.lagrange.provider.opds

import com.vangeaux.lagrange.BookSummary
import com.vangeaux.lagrange.LibrarySummary
import com.vangeaux.lagrange.MediaKind
import com.vangeaux.lagrange.UserFacingException
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OpdsCatalogModuleTest {
    @Test
    fun followsServerNextLinkAndMapsNavigationAcquisitionsAndMetadata() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""
                <link rel="next" href="/proxy/catalog?page=2"/>
                <entry><id>urn:book:one</id><title>First</title><author><name>A. Author</name></author>
                  <summary>A summary.</summary><dc:publisher>Test Press</dc:publisher>
                  <link rel="http://opds-spec.org/image" href="/covers/one.jpg"/>
                  <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" length="1234" href="/acquire/one.epub"/>
                  <link rel="http://opds-spec.org/acquisition/open-access" type="application/pdf" href="/acquire/one.pdf"/>
                </entry>
                <entry><id>nav:fiction</id><title>Fiction</title><link rel="subsection" type="application/atom+xml;profile=opds-catalog" href="/proxy/fiction"/></entry>
            """))
            server.enqueue(atomFeed("""
                <entry><id>urn:book:two</id><title>Second</title>
                  <link rel="http://opds-spec.org/acquisition" type="application/pdf" href="/acquire/two.pdf"/>
                </entry>
            """))
            val rootUrl = server.url("/proxy/catalog?view=main").toString()
            val module = OpdsCatalogModule({ rootUrl })

            module.loadLibraries()
            val first = module.loadBooksPage(OPDS_ROOT_LIBRARY_ID, 0)
            val navigation = first.navigationEntries.single()
            val second = module.loadBooksPage(OPDS_ROOT_LIBRARY_ID, 1)
            val detail = module.loadBookDetail(first.items.single())

            assertEquals("/proxy/catalog?view=main", server.takeRequest().path)
            assertEquals("/proxy/catalog?page=2", server.takeRequest().path)
            assertEquals("First", first.items.single().title)
            assertEquals("A. Author", first.items.single().author)
            assertEquals("/covers/one.jpg", java.net.URI(first.items.single().coverUrl).path)
            assertEquals("Fiction", navigation.title)
            assertEquals("/proxy/fiction", java.net.URI(navigation.targetId).path)
            assertEquals("Second", second.items.single().title)
            assertTrue(second.isComplete)
            assertEquals(2, detail?.availableFiles?.size)
            assertEquals(1234L, detail?.availableFiles?.first()?.sizeBytes)
            assertEquals(1234L, detail?.totalSizeBytes)
            assertEquals("A summary.", detail?.synopsis)
            assertEquals("Test Press", detail?.publisher)
            val missingSizeProbe = server.takeRequest()
            assertEquals("HEAD", missingSizeProbe.method)
            assertEquals("/acquire/one.pdf", missingSizeProbe.path)
        }
    }

    @Test
    fun exposesRootNavigationEntriesAsLibrariesAndLoadsTheSelectedFeed() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""
                <entry><id>nav:fiction</id><title>Fiction</title>
                  <link rel="subsection" type="application/atom+xml;profile=opds-catalog" href="fiction"/>
                </entry>
                <entry><id>nav:history</id><title>History</title>
                  <link rel="subsection" type="application/atom+xml;profile=opds-catalog" href="history"/>
                </entry>
            """))
            server.enqueue(atomFeed("""
                <entry><id>urn:book:fiction</id><title>Fiction book</title>
                  <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/acquire/fiction.epub"/>
                </entry>
            """, title = "Fiction"))
            val rootUrl = server.url("/opds/catalog").toString()
            val module = OpdsCatalogModule({ rootUrl })

            val libraries = module.loadLibraries()
            val selectedFeed = module.loadBooksPage(libraries.first().id, 0)

            assertEquals(OPDS_ROOT_LIBRARY_ID, module.catalogRootTargetId)
            assertEquals(
                listOf(
                    LibrarySummary(server.url("/opds/fiction").toString(), "Fiction"),
                    LibrarySummary(server.url("/opds/history").toString(), "History")
                ),
                libraries
            )
            assertEquals("Fiction book", selectedFeed.items.single().title)
            assertEquals("/opds/catalog", server.takeRequest().path)
            assertEquals("/opds/fiction", server.takeRequest().path)
        }
    }

    @Test
    fun usesTheFeedRootAsLibraryWhenItAdvertisesNoNavigationEntries() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""
                <entry><id>urn:book:root</id><title>Root publication</title>
                  <link rel="http://opds-spec.org/acquisition" type="application/pdf" href="/acquire/root.pdf"/>
                </entry>
            """))
            val rootUrl = server.url("/opds/catalog").toString()
            val module = OpdsCatalogModule({ rootUrl })

            assertEquals(listOf(LibrarySummary(OPDS_ROOT_LIBRARY_ID, "Test catalog")), module.loadLibraries())
            assertEquals("/opds/catalog", server.takeRequest().path)
        }
    }

    @Test
    fun projectsSeriesLinkIntoTheBookSummaryUsedByBookDetail() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""
                <entry><id>urn:book:first</id><title>First</title>
                  <link rel="https://catalog.example/relations/series" title="Test Saga" href="/proxy/series/saga"/>
                  <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/proxy/acquire/first.epub"/>
                </entry>
            """))
            val feedUrl = server.url("/proxy/catalog").toString()
            val module = OpdsCatalogModule({ feedUrl })

            val library = module.loadLibraries().single()
            val book = module.loadBooksPage(library.id, 0).items.single()

            assertEquals("Test Saga", book.seriesName)
            assertEquals(server.url("/proxy/series/saga").toString(), book.seriesId)
        }
    }

    @Test
    fun bookDetailRetainsSeriesContextWhenAnotherFeedReusesThePublicationId() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""
                <entry><id>urn:book:shared</id><title>Shared volume</title>
                  <link rel="https://catalog.example/relations/series" title="Test Saga" href="/proxy/series/saga"/>
                  <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" length="10" href="/proxy/acquire/shared.epub"/>
                </entry>
            """))
            server.enqueue(atomFeed("""
                <entry><id>urn:book:shared</id><title>Shared volume</title>
                  <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" length="10" href="/proxy/acquire/shared.epub"/>
                </entry>
            """))
            val feedUrl = server.url("/proxy/opds").toString()
            val seriesUrl = server.url("/proxy/series/saga").toString()
            val module = OpdsCatalogModule({ feedUrl })

            val seriesBook = module.loadBooksPage(seriesUrl, 0).items.single()
            module.loadBooksPage(OPDS_ROOT_LIBRARY_ID, 0)
            val detail = module.loadBookDetail(seriesBook)

            assertEquals("Test Saga", detail?.book?.seriesName)
            assertEquals(seriesUrl, detail?.book?.seriesId)
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun seriesDetailPrefersFeedTitleOverBookTitleSeriesRelationTitle() = runBlocking {
        MockWebServer().use { server ->
            val feedUrl = server.url("/proxy/opds").toString()
            val seriesPath = "/proxy/catalog?seriesId=123"
            val seriesTarget = server.url(seriesPath).toString()
            server.enqueue(atomFeed("""
                <entry><id>urn:book:first</id><title>First volume</title>
                  <link rel="http://opds-spec.org/sort/series" title="First volume" href="$seriesPath"/>
                  <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/proxy/acquire/first.epub"/>
                </entry>
            """, title = "Test Saga"))
            val module = OpdsCatalogModule({ feedUrl })

            val publication = module.loadBooksPage(seriesTarget, 0).items.single()
            assertEquals("First volume", publication.title)
            assertEquals(seriesTarget, publication.seriesId)
            assertEquals(null, publication.seriesName)

            val detail = module.loadSeriesDetail(seriesTarget)

            assertEquals("Test Saga", detail.name)
            assertEquals(1, detail.bookCount)
            assertEquals("First volume", detail.books.single().title)
            assertEquals(seriesTarget, detail.books.single().seriesId)
            assertEquals("Test Saga", detail.books.single().seriesName)
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun seriesDetailUsesGenericNameWhenFeedTitleAndRelationHintAreBookTitle() = runBlocking {
        MockWebServer().use { server ->
            val seriesPath = "/proxy/catalog?seriesId=123"
            val seriesTarget = server.url(seriesPath).toString()
            server.enqueue(atomFeed("""
                <entry><id>urn:book:first</id><title>First volume</title>
                  <link rel="http://opds-spec.org/sort/series" title="First volume" href="$seriesPath"/>
                  <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/proxy/acquire/first.epub"/>
                </entry>
            """, title = ""))
            val module = OpdsCatalogModule({ server.url("/proxy/opds").toString() })

            val detail = module.loadSeriesDetail(seriesTarget)

            assertEquals("Series", detail.name)
            assertEquals("First volume", detail.books.single().title)
            assertEquals(seriesTarget, detail.books.single().seriesId)
            assertEquals(null, detail.books.single().seriesName)
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun seriesNavigationFeedsAndBookDetailResolveAllSeriesBooks() = runBlocking {
        MockWebServer().use { server ->
            val authorization = opdsBasicAuthorization("reader", "test-password")
            server.enqueue(atomFeed("""
                <entry><id>nav:series</id><title>Series</title>
                  <link rel="subsection" type="application/atom+xml;profile=opds-catalog" href="/proxy/series"/>
                </entry>
            """))
            server.enqueue(atomFeed("""
                <entry><id>nav:saga</id><title>Test Saga</title>
                  <link rel="subsection" type="application/atom+xml;profile=opds-catalog" href="/proxy/catalog?seriesId=123"/>
                </entry>
            """))
            server.enqueue(atomFeed("""
                <link rel="next" href="/proxy/catalog?seriesId=123&amp;page=2"/>
                <entry><id>urn:book:first</id><title>First volume</title><author><name>A. Author</name></author>
                  <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/proxy/acquire/first.epub"/>
                </entry>
            """, title = "Test Saga"))
            server.enqueue(atomFeed("""
                <entry><id>urn:book:second</id><title>Second volume</title><author><name>B. Author</name></author>
                  <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/proxy/acquire/second.epub"/>
                </entry>
            """, title = "Test Saga"))
            val feedUrl = server.url("/proxy/opds").toString()
            val module = OpdsCatalogModule(
                feedUrl = { feedUrl },
                client = OpdsFeedClient(authorization = { authorization })
            )

            val rootPage = module.loadBooksPage(OPDS_ROOT_LIBRARY_ID, 0)
            val seriesIndex = module.loadBooksPage(rootPage.navigationEntries.single().targetId, 0)
            val seriesTarget = seriesIndex.navigationEntries.single().targetId
            val firstPage = module.loadBooksPage(seriesTarget, 0)
            val detail = module.loadSeriesDetail(seriesTarget)

            assertEquals("First volume", firstPage.items.single().title)
            assertEquals(false, firstPage.isComplete)
            assertEquals("Test Saga", detail.name)
            assertEquals(2, detail.bookCount)
            assertEquals(listOf("First volume", "Second volume"), detail.books.map { it.title })
            assertEquals(listOf("A. Author", "B. Author"), detail.authors)
            assertEquals(listOf(seriesTarget, seriesTarget), detail.books.map { it.seriesId })
            assertEquals(listOf("Test Saga", "Test Saga"), detail.books.map { it.seriesName })
            assertEquals(4, server.requestCount)
            val requests = (0 until 4).map { server.takeRequest() }
            assertEquals(
                listOf("/proxy/opds", "/proxy/series", "/proxy/catalog?seriesId=123", "/proxy/catalog?seriesId=123&page=2"),
                requests.map { it.path }
            )
            requests.forEach { assertEquals(authorization, it.getHeader("Authorization")) }
        }
    }

    @Test
    fun advertisedOpenSearchReturnsMappedResultsAndFollowsServerPages() = runBlocking {
        MockWebServer().use { server ->
            val feedUrl = server.url("/proxy/opds?view=main").toString()
            val authorization = "Basic dGVzdDp0ZXN0"
            server.enqueue(atomFeed("""
                <link rel="search" type="application/opensearchdescription+xml" href="/proxy/opensearch.xml"/>
            """))
            server.enqueue(openSearchDescription("/proxy/search?q={searchTerms}"))
            server.enqueue(atomFeed("""
                <link rel="next" href="/proxy/search?q=Moby%20%26%20Dick&amp;page=2"/>
                <entry><id>urn:book:first</id><title>First result</title>
                  <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/proxy/acquire/first.epub"/>
                </entry>
            """))
            server.enqueue(atomFeed("""
                <entry><id>urn:book:second</id><title>Second result</title>
                  <link rel="http://opds-spec.org/acquisition" type="application/pdf" href="/proxy/acquire/second.pdf"/>
                </entry>
            """))
            val module = OpdsCatalogModule(
                feedUrl = { feedUrl },
                client = OpdsFeedClient(authorization = { authorization })
            )

            assertTrue(module.isSearchAvailable())
            val results = module.searchBooks("Moby & Dick")

            assertEquals(listOf("First result", "Second result"), results.map { it.title })
            assertEquals(listOf("epub", "pdf"), results.map { it.format })
            val requests = (0 until 4).map { server.takeRequest() }
            assertEquals(
                listOf(
                    "/proxy/opds?view=main",
                    "/proxy/opensearch.xml",
                    "/proxy/search?q=Moby%20%26%20Dick",
                    "/proxy/search?q=Moby%20%26%20Dick&page=2"
                ),
                requests.map { it.path }
            )
            assertEquals("application/opensearchdescription+xml, application/xml;q=0.9", requests[1].getHeader("Accept"))
            requests.forEach { assertEquals(authorization, it.getHeader("Authorization")) }
        }
    }

    @Test
    fun ignoresAnExternalOpenSearchDescriptionWithoutMakingASecondRequest() = runBlocking {
        MockWebServer().use { server ->
            val authorization = "Basic dGVzdDp0ZXN0"
            server.enqueue(atomFeed("""
                <link rel="search" type="application/opensearchdescription+xml" href="https://attacker.invalid/opensearch.xml"/>
            """))
            val feedUrl = server.url("/proxy/opds").toString()
            val module = OpdsCatalogModule(
                feedUrl = { feedUrl },
                client = OpdsFeedClient(authorization = { authorization })
            )

            assertTrue(!module.isSearchAvailable())
            assertEquals(1, server.requestCount)
            assertEquals(authorization, server.takeRequest().getHeader("Authorization"))
        }
    }

    @Test
    fun hidesSearchWhenRootFeedHasNoSupportedSearchAdvertisement() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""<entry><id>urn:book:one</id><title>One</title></entry>"""))
            val feedUrl = server.url("/proxy/opds").toString()
            val module = OpdsCatalogModule({ feedUrl })

            assertTrue(!module.isSearchAvailable())
            assertEquals(1, server.requestCount)
            assertEquals("/proxy/opds", server.takeRequest().path)
        }
    }

    @Test
    fun searchFailsExplicitlyWhenRootFeedDoesNotAdvertiseSearch() {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""<entry><id>urn:book:one</id><title>One</title></entry>"""))
            val feedUrl = server.url("/proxy/opds").toString()
            val module = OpdsCatalogModule({ feedUrl })

            val error = assertThrows(UserFacingException::class.java) {
                runBlocking { module.searchBooks("keyword") }
            }

            assertTrue(error.message.orEmpty().contains("Search"))
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun downloadedBookPrefersItsLocalCoverBeforeTheFeedCover() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("OPDS feed cover"))
            val feedUrl = server.url("/catalog").toString()
            val localPath = "/downloads/book.epub"
            var localCoverRequested = false
            val module = OpdsCatalogModule(
                feedUrl = { feedUrl },
                localCoverLoader = { book ->
                    localCoverRequested = book.localPath == localPath
                    "local file cover".toByteArray()
                }
            )
            val book = BookSummary(
                libraryId = "opds-root",
                id = "book-one",
                fileId = "acquire-one",
                title = "Book One",
                mediaKind = MediaKind.EPUB,
                coverUrl = server.url("/covers/book-one.jpg").toString(),
                localPath = localPath
            )

            val cover = module.loadBookCover(book)

            assertEquals("local file cover", cover?.toString(Charsets.UTF_8))
            assertTrue(localCoverRequested)
            assertEquals(0, server.requestCount)
        }
    }

    @Test
    fun downloadedComicPrefersItsLocalCoverBeforeTheFeedCover() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("OPDS feed cover"))
            val feedUrl = server.url("/catalog").toString()
            var localCoverRequested = false
            val module = OpdsCatalogModule(
                feedUrl = { feedUrl },
                localCoverLoader = {
                    localCoverRequested = true
                    "local comic cover".toByteArray()
                }
            )
            val book = BookSummary(
                libraryId = "opds-root",
                id = "comic-one",
                fileId = "acquire-comic",
                title = "Comic One",
                mediaKind = MediaKind.COMIC,
                coverUrl = server.url("/covers/comic-one.jpg").toString(),
                localPath = "/downloads/comic-one.cbz"
            )

            val cover = module.loadBookCover(book)

            assertEquals("local comic cover", cover?.toString(Charsets.UTF_8))
            assertTrue(localCoverRequested)
            assertEquals(0, server.requestCount)
        }
    }

    @Test
    fun feedCoverIsUsedWhenLocalExtractionFails() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("OPDS feed cover"))
            val feedUrl = server.url("/catalog").toString()
            var localCoverRequested = false
            val module = OpdsCatalogModule(
                feedUrl = { feedUrl },
                localCoverLoader = {
                    localCoverRequested = true
                    null
                }
            )
            val book = BookSummary(
                libraryId = "opds-root",
                id = "book-one",
                fileId = "acquire-one",
                title = "Book One",
                mediaKind = MediaKind.PDF,
                coverUrl = server.url("/covers/book-one.jpg").toString(),
                localPath = "/downloads/book-one.pdf"
            )

            val cover = module.loadBookCover(book)

            assertEquals("OPDS feed cover", cover?.toString(Charsets.UTF_8))
            assertTrue(localCoverRequested)
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun audiobookCoverDoesNotUseTheLocalBookCoverExtractor() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("OPDS feed cover"))
            val feedUrl = server.url("/catalog").toString()
            var localCoverRequested = false
            val module = OpdsCatalogModule(
                feedUrl = { feedUrl },
                localCoverLoader = {
                    localCoverRequested = true
                    "unexpected local cover".toByteArray()
                }
            )
            val book = BookSummary(
                libraryId = "opds-root",
                id = "audio-one",
                fileId = "acquire-audio",
                title = "Audio Book",
                mediaKind = MediaKind.AUDIO,
                coverUrl = server.url("/covers/audio-one.jpg").toString(),
                localPath = "/downloads/audio-one.m4b"
            )

            val cover = module.loadBookCover(book)

            assertEquals("OPDS feed cover", cover?.toString(Charsets.UTF_8))
            assertTrue(!localCoverRequested)
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun legacyCwaProfileKeepsAcquisitionIdentityAndIgnoresAudiobooks() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""
                <entry><id>book-42</id><title>Existing Title</title>
                  <link rel="subsection" title="All books" href="/proxy/opds/books/all"/>
                </entry>
            """))
            server.enqueue(atomFeed("""
                <entry><id>book-42</id><title>Existing Title</title>
                  <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/proxy/get/42.epub"/>
                  <link rel="http://opds-spec.org/acquisition" type="audio/mpeg" href="/proxy/get/42.mp3"/>
                </entry>
            """))
            val feedUrl = server.url("/proxy/opds").toString()
            val module = OpdsCatalogModule({ feedUrl }, legacyCwa = true)

            assertTrue(module.catalogRootTargetId == null)
            val library = module.loadLibraries().single()
            val books = module.loadBooksPage(library.id, 0)
            val detail = module.loadBookDetail(books.items.single())
            val acquisition = server.takeRequest().path
            val page = server.takeRequest().path

            assertEquals("/proxy/opds", acquisition)
            assertEquals("/proxy/opds/books/all", page)
            assertEquals("book-42:${server.url("/proxy/get/42.epub")}", books.items.single().fileId)
            assertEquals("Existing Title.epub", books.items.single().filename)
            assertEquals(library.id, books.items.single().libraryId)
            assertEquals(1, detail?.availableFiles?.size)
        }
    }

    @Test
    fun rejectsCrossOriginNavigationAndAcquisitionLinks() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""
                <entry><id>urn:book:one</id><title>First</title>
                  <link rel="http://opds-spec.org/acquisition" href="https://attacker.invalid/book.epub"/>
                  <link rel="subsection" href="https://attacker.invalid/feed"/>
                </entry>
            """))
            val rootUrl = server.url("/catalog").toString()
            val module = OpdsCatalogModule({ rootUrl })
            val libraryId = module.loadLibraries().single().id
            val page = module.loadBooksPage(libraryId, 0)

            assertTrue(page.items.isEmpty())
            assertTrue(page.navigationEntries.isEmpty())
            assertEquals("/catalog", server.takeRequest().path)
        }
    }

    @Test
    fun rejectsCrossOriginRedirectWithoutFollowingIt() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "https://attacker.invalid/next"))
            val rootUrl = server.url("/catalog").toString()
            val client = OpdsFeedClient()

            val error = assertThrows(java.io.IOException::class.java) {
                runBlocking { client.fetchFeed(rootUrl, rootUrl) }
            }

            assertTrue(error.message.orEmpty().contains("outside the configured origin"))
            assertEquals(1, server.requestCount)
            assertEquals("/catalog", server.takeRequest().path)
        }
    }

    @Test
    fun sendsConfiguredLegacyBasicAuthorizationOnlyToTrustedOrigin() {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""<entry><id>book</id><title>Book</title></entry>"""))
            val feedUrl = server.url("/proxy/opds").toString()
            val client = OpdsFeedClient(authorization = { legacyCwaBasicAuthorization("reader", "secret") })

            runBlocking { client.fetchFeed(feedUrl, feedUrl) }

            assertEquals("Basic cmVhZGVyOnNlY3JldA==", server.takeRequest().getHeader("Authorization"))
        }
    }

    @Test
    fun reportsAuthenticationRequiredInsteadOfTreatingUnauthorizedFeedAsEmpty() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(401))
            val rootUrl = server.url("/catalog").toString()
            val client = OpdsFeedClient()

            val error = assertThrows(OpdsHttpStatusException::class.java) {
                runBlocking { client.fetchFeed(rootUrl, rootUrl) }
            }

            assertEquals(401, error.statusCode)
            assertTrue(error.message.orEmpty().contains("requires authentication"))
            assertEquals(1, server.requestCount)
            assertEquals("/catalog", server.takeRequest().path)
        }
    }

    @Test
    fun distinguishesForbiddenFeedAccessFromAuthenticationFailure() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(403))
            val feedUrl = server.url("/catalog").toString()
            val client = OpdsFeedClient()

            val error = assertThrows(OpdsHttpStatusException::class.java) {
                runBlocking { client.fetchFeed(feedUrl, feedUrl) }
            }

            assertEquals(403, error.statusCode)
            assertTrue(error.message.orEmpty().contains("forbidden"))
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun genericBasicCredentialsAreSentToFeedImagesAndAcquisitions() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("<entry><id>root</id><title>Catalog</title></entry>"))
            server.enqueue(MockResponse().setBody("cover bytes"))
            server.enqueue(MockResponse().setBody("book bytes"))
            val feedUrl = server.url("/api/v1/opds").toString()
            val imageUrl = server.url("/api/v1/opds/book/cover").toString()
            val acquisitionUrl = server.url("/api/v1/opds/book/download").toString()
            val client = OpdsFeedClient {
                opdsBasicAuthorization("opds-reader", "test-password")
            }

            client.fetchFeed(feedUrl, feedUrl)
            assertEquals("cover bytes", client.fetchImage(imageUrl, feedUrl)?.toString(Charsets.UTF_8))
            client.streamBlocking(acquisitionUrl, feedUrl, consume = { input, _ -> input.copyTo(java.io.ByteArrayOutputStream()) })

            val expected = "Basic b3Bkcy1yZWFkZXI6dGVzdC1wYXNzd29yZA=="
            repeat(3) { assertEquals(expected, server.takeRequest().getHeader("Authorization")) }
        }
    }

    @Test
    fun streamsAcquisitionBodyAndPreservesConfiguredFeedPrefix() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("book bytes"))
            val rootUrl = server.url("/proxy/catalog").toString()
            val acquisitionUrl = server.url("/proxy/acquire/book.epub").toString()
            val client = OpdsFeedClient()
            val received = java.io.ByteArrayOutputStream()

            client.streamBlocking(acquisitionUrl, rootUrl, consume = { input, length ->
                assertEquals(10L, length)
                input.copyTo(received)
            })

            assertEquals("book bytes", received.toString(Charsets.UTF_8.name()))
            assertEquals("/proxy/acquire/book.epub", server.takeRequest().path)
        }
    }

    @Test
    fun bookDetailLoadsMissingAcquisitionSizesWithAuthenticatedHeadAndCachesTheResult() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""
                <entry><id>urn:book:one</id><title>First</title>
                  <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/acquire/one.epub"/>
                </entry>
            """))
            server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Length", "8192"))
            val feedUrl = server.url("/proxy/catalog").toString()
            val authorization = opdsBasicAuthorization("reader", "test-password")
            val module = OpdsCatalogModule(
                feedUrl = { feedUrl },
                client = OpdsFeedClient(authorization = { authorization })
            )

            val library = module.loadLibraries().single()
            val book = module.loadBooksPage(library.id, 0).items.single()
            val detail = module.loadBookDetail(book)

            assertEquals(8192L, detail?.availableFiles?.single()?.sizeBytes)
            assertEquals(8192L, detail?.totalSizeBytes)
            assertEquals("GET", server.takeRequest().method)
            val head = server.takeRequest()
            assertEquals("HEAD", head.method)
            assertEquals("/acquire/one.epub", head.path)
            assertEquals(authorization, head.getHeader("Authorization"))

            val cachedDetail = module.loadBookDetail(book)
            assertEquals(8192L, cachedDetail?.availableFiles?.single()?.sizeBytes)
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun cachedBookDetailDoesNotProbeMissingSizesOverTheNetwork() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""
                <entry><id>urn:book:one</id><title>First</title>
                  <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/acquire/one.epub"/>
                </entry>
            """))
            val feedUrl = server.url("/proxy/catalog").toString()
            val module = OpdsCatalogModule({ feedUrl })

            val library = module.loadLibraries().single()
            val book = module.loadBooksPage(library.id, 0).items.single()
            val detail = module.loadCachedBookDetail(book)

            assertEquals(1, server.requestCount)
            assertEquals("GET", server.takeRequest().method)
            assertEquals("First", detail?.book?.title)
            assertEquals(null, detail?.availableFiles?.single()?.sizeBytes)
        }
    }

    @Test
    fun unsupportedOrMalformedHeadLengthsLeaveDetailAvailableWithoutInventingSizes() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""
                <entry><id>urn:book:one</id><title>First</title>
                  <link rel="http://opds-spec.org/acquisition" href="/acquire/one.epub"/>
                </entry>
                <entry><id>urn:book:two</id><title>Second</title>
                  <link rel="http://opds-spec.org/acquisition" href="/acquire/two.epub"/>
                </entry>
            """))
            server.enqueue(MockResponse().setResponseCode(405))
            server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Length", "not-a-size"))
            val feedUrl = server.url("/catalog").toString()
            val module = OpdsCatalogModule({ feedUrl })

            val library = module.loadLibraries().single()
            val books = module.loadBooksPage(library.id, 0).items
            val unavailable = module.loadBookDetail(books[0])
            val malformed = module.loadBookDetail(books[1])

            assertEquals("First", unavailable?.book?.title)
            assertEquals(null, unavailable?.availableFiles?.single()?.sizeBytes)
            assertEquals(null, unavailable?.totalSizeBytes)
            assertEquals("Second", malformed?.book?.title)
            assertEquals(null, malformed?.availableFiles?.single()?.sizeBytes)
            assertEquals(null, malformed?.totalSizeBytes)
            assertEquals(3, server.requestCount)
            assertEquals("GET", server.takeRequest().method)
            assertEquals("HEAD", server.takeRequest().method)
            assertEquals("HEAD", server.takeRequest().method)
        }
    }

    @Test
    fun rejectsCrossOriginSizeRedirectWithoutContactingTheRedirectTarget() = runBlocking {
        MockWebServer().use { catalog ->
            MockWebServer().use { target ->
                catalog.enqueue(atomFeed("""
                    <entry><id>urn:book:one</id><title>First</title>
                      <link rel="http://opds-spec.org/acquisition" href="/acquire/one.epub"/>
                    </entry>
                """))
                catalog.enqueue(MockResponse().setResponseCode(302).addHeader("Location", target.url("/file.epub")))
                val feedUrl = catalog.url("/catalog").toString()
                val module = OpdsCatalogModule({ feedUrl })

                val library = module.loadLibraries().single()
                val book = module.loadBooksPage(library.id, 0).items.single()
                val detail = module.loadBookDetail(book)

                assertEquals(null, detail?.availableFiles?.single()?.sizeBytes)
                assertEquals(2, catalog.requestCount)
                assertEquals(0, target.requestCount)
                assertEquals("GET", catalog.takeRequest().method)
                assertEquals("HEAD", catalog.takeRequest().method)
            }
        }
    }

    @Test
    fun followsSameOriginSizeRedirectAndRetainsConfiguredAuthorization() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(atomFeed("""
                <entry><id>urn:book:one</id><title>First</title>
                  <link rel="http://opds-spec.org/acquisition" href="/proxy/acquire/one.epub"/>
                </entry>
            """))
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/proxy/files/one.epub"))
            server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Length", "4096"))
            val feedUrl = server.url("/proxy/catalog").toString()
            val authorization = opdsBasicAuthorization("reader", "test-password")
            val module = OpdsCatalogModule(
                feedUrl = { feedUrl },
                client = OpdsFeedClient(authorization = { authorization })
            )

            val library = module.loadLibraries().single()
            val book = module.loadBooksPage(library.id, 0).items.single()
            val detail = module.loadBookDetail(book)

            assertEquals(4096L, detail?.availableFiles?.single()?.sizeBytes)
            assertEquals("GET", server.takeRequest().method)
            val initialHead = server.takeRequest()
            assertEquals("HEAD", initialHead.method)
            assertEquals("/proxy/acquire/one.epub", initialHead.path)
            assertEquals(authorization, initialHead.getHeader("Authorization"))
            val redirectedHead = server.takeRequest()
            assertEquals("HEAD", redirectedHead.method)
            assertEquals("/proxy/files/one.epub", redirectedHead.path)
            assertEquals(authorization, redirectedHead.getHeader("Authorization"))
        }
    }

    private fun openSearchDescription(template: String) = MockResponse()
        .setHeader("Content-Type", "application/opensearchdescription+xml; charset=utf-8")
        .setBody("""
            <?xml version="1.0" encoding="UTF-8"?>
            <OpenSearchDescription xmlns="http://a9.com/-/spec/opensearch/1.1/">
              <Url type="application/atom+xml;profile=opds-catalog" template="$template"/>
            </OpenSearchDescription>
        """.trimIndent())

    private fun atomFeed(entries: String, title: String = "Test catalog") = MockResponse()
        .setHeader("Content-Type", "application/atom+xml; charset=utf-8")
        .setBody("""
            <?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom" xmlns:dc="http://purl.org/dc/elements/1.1/">
              <id>urn:test:feed</id><title>$title</title><updated>2026-01-01T00:00:00Z</updated>
              $entries
            </feed>
        """.trimIndent())
}
