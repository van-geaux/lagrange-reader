package com.vangeaux.lagrange.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationStateTest {
    private val bookA = BookDetailDestination("lib-1", "book-a")
    private val bookB = BookDetailDestination("lib-1", "book-b")
    private val authorA = AuthorDetailDestination("author-a")
    private val authorB = AuthorDetailDestination("author-b")
    private val seriesA = SeriesDetailDestination("series-a")

    @Test
    fun `initial state is a single root that delegates back to the system`() {
        val state = NavigationState.initial()

        assertEquals(PrimaryRoot.HOME, state.activePrimary)
        assertEquals(HomeDestination, state.currentEntry.destination)
        assertEquals(1, state.currentStack.size)
        assertEquals(false, state.canPop)
        assertNull(state.pop())
    }

    @Test
    fun `same destination always creates a distinct history entry`() {
        val first = NavigationState.initial().navigate(bookA)
        val second = first.navigate(bookA)

        assertEquals(listOf(HomeDestination, bookA, bookA), second.currentStack.map { it.destination })
        assertNotEquals(first.currentEntry.id, second.currentEntry.id)
        assertEquals(3, second.currentStack.map { it.id }.distinct().size)

        val popped = second.pop()!!
        assertEquals(second.currentStack[1], popped.currentEntry)
        assertEquals(listOf(HomeDestination, bookA), popped.currentStack.map { it.destination })
    }

    @Test
    fun `back unwinds repeated modal history in exact reverse order`() {
        var state = NavigationState.initial()
            .navigate(bookA)
            .navigate(authorA)
            .navigate(bookA)
            .navigate(authorA)

        assertEquals(
            listOf(HomeDestination, bookA, authorA, bookA, authorA),
            state.currentStack.map { it.destination }
        )

        state = state.pop()!!
        assertEquals(bookA, state.currentEntry.destination)
        state = state.pop()!!
        assertEquals(authorA, state.currentEntry.destination)
        state = state.pop()!!
        assertEquals(bookA, state.currentEntry.destination)
        state = state.pop()!!
        assertEquals(HomeDestination, state.currentEntry.destination)
        assertNull(state.pop())
    }

    @Test
    fun `replace top preserves origin and changes only the current content`() {
        val original = NavigationState.initial()
            .navigate(seriesA)
            .navigate(bookA)

        val replaced = original.replaceTop(bookB)

        assertEquals(
            listOf(HomeDestination, seriesA, bookB),
            replaced.currentStack.map { it.destination }
        )
        assertEquals(original.currentStack.size, replaced.currentStack.size)
        assertEquals(original.currentStack.first(), replaced.currentStack.first())
        assertEquals(original.currentStack[1], replaced.currentStack[1])
        assertNotEquals(original.currentEntry.id, replaced.currentEntry.id)
        assertEquals(seriesA, replaced.pop()!!.currentEntry.destination)
    }

    @Test
    fun `selecting a primary starts a fresh root and discards old tab progress`() {
        val homeStack = NavigationState.initial()
            .navigate(bookA)
            .navigate(authorA)

        var state = homeStack.selectPrimary(PrimaryRoot.LIBRARIES)
        assertEquals(LibrariesDestination, state.currentEntry.destination)
        assertEquals(1, state.currentStack.size)
        assertEquals(false, state.canPop)
        assertNotEquals(homeStack.currentEntry.id, state.currentEntry.id)
        assertEquals(setOf(PrimaryRoot.LIBRARIES), state.stacks.keys)

        state = state.navigate(CollectionsDestination)
        state = state.selectPrimary(PrimaryRoot.HOME)
        assertEquals(listOf(HomeDestination), state.currentStack.map { it.destination })
        assertNotEquals(homeStack.currentEntry.id, state.currentEntry.id)
        assertEquals(setOf(PrimaryRoot.HOME), state.stacks.keys)
        assertTrue(state.currentEntry.id.value > homeStack.nextEntryId)
        assertNull(state.pop())
    }

    @Test
    fun `reselecting a nested active primary returns it to a fresh root`() {
        val state = NavigationState.initial().navigate(bookA)
        val reset = state.selectPrimary(PrimaryRoot.HOME)

        assertEquals(PrimaryRoot.HOME, reset.activePrimary)
        assertEquals(listOf(HomeDestination), reset.currentStack.map { it.destination })
        assertEquals(false, reset.canPop)
        assertNotEquals(state.currentEntry.id, reset.currentEntry.id)
    }

    @Test
    fun `selecting an already active root is a no-op`() {
        val state = NavigationState.initial()

        assertEquals(state, state.selectPrimary(PrimaryRoot.HOME))
    }

    @Test
    fun `every primary navigation action resets a nested stack to a fresh root`() {
        PrimaryRoot.entries.forEach { root ->
            val nested = NavigationState.initial(root).navigate(bookA)
            val reset = nested.selectPrimary(root)

            assertEquals(root.destination(), reset.currentEntry.destination)
            assertEquals(1, reset.currentStack.size)
            assertEquals(false, reset.canPop)
            assertNotEquals(nested.currentEntry.id, reset.currentEntry.id)
        }
    }

    @Test
    fun `primary destinations cannot be pushed or used with replace top`() {
        val state = NavigationState.initial()

        assertThrows(IllegalArgumentException::class.java) {
            state.navigate(LibrariesDestination)
        }
        assertThrows(IllegalArgumentException::class.java) {
            state.replaceTop(MeDestination)
        }
        assertThrows(IllegalArgumentException::class.java) {
            state.replaceTop(bookA)
        }
    }

    @Test
    fun `snapshot preserves the active stack and never reuses an allocated entry id`() {
        val beforePop = NavigationState.initial()
            .navigate(bookA)
            .navigate(authorA)
        val popped = beforePop.pop()!!
        val restored = NavigationState.restore(popped.snapshot())

        assertEquals(popped, restored)
        assertEquals(popped.currentStack, restored.currentStack)

        val next = restored.navigate(bookB)
        assertTrue(next.currentEntry.id.value > beforePop.currentEntry.id.value)
    }

    @Test
    fun `capability changes truncate an unsupported tail back to the nearest valid page`() {
        val state = NavigationState.initial(PrimaryRoot.ME)
            .navigate(OptionsDestination)
            .navigate(SeriesCatalogDestination("series:all"))
            .navigate(seriesA)

        val sanitized = state.sanitizedForCapabilities(
            seriesCatalogAvailable = false,
            authorsAvailable = true,
            annotationsAvailable = true,
            statisticsAvailable = true,
            achievementsAvailable = true
        )

        assertEquals(
            listOf(MeDestination, OptionsDestination),
            sanitized.currentStack.map { it.destination }
        )
    }

    @Test
    fun `series detail capability is independent from the top-level series catalog`() {
        val detail = NavigationState.initial()
            .navigate(seriesA)
            .sanitizedForCapabilities(
                seriesCatalogAvailable = false,
                seriesDetailAvailable = true,
                authorsAvailable = false,
                annotationsAvailable = false,
                statisticsAvailable = false,
                achievementsAvailable = false
            )
        val catalog = NavigationState.initial()
            .navigate(SeriesCatalogDestination("series:all"))
            .sanitizedForCapabilities(
                seriesCatalogAvailable = false,
                seriesDetailAvailable = true,
                authorsAvailable = false,
                annotationsAvailable = false,
                statisticsAvailable = false,
                achievementsAvailable = false
            )

        assertEquals(listOf(HomeDestination, seriesA), detail.currentStack.map { it.destination })
        assertEquals(listOf(HomeDestination), catalog.currentStack.map { it.destination })
    }

    @Test
    fun `closing modals removes modal detours even when a page follows them`() {
        val state = NavigationState.initial()
            .navigate(bookA)
            .navigate(GenreBooksDestination("science"))
            .navigate(authorA)

        val closed = state.closeModals(MainDestinationCatalog.sitemap)

        assertEquals(
            listOf(HomeDestination, GenreBooksDestination("science")),
            closed.currentStack.map { it.destination }
        )
        assertEquals(HomeDestination, closed.pop()!!.currentEntry.destination)
    }
}
