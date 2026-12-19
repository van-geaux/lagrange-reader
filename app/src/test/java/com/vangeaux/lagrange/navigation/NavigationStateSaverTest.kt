package com.vangeaux.lagrange.navigation

import androidx.compose.runtime.saveable.SaverScope
import com.vangeaux.lagrange.BookCollectionKind
import com.vangeaux.lagrange.HomeSection
import com.vangeaux.lagrange.OptionsCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class NavigationStateSaverTest {
    @Test
    fun `saver round trips every destination and preserves entry ids`() {
        val state = NavigationState.initial(PrimaryRoot.ME)
            .navigate(DownloadsDestination("lib-1"))
            .navigate(CollectionsDestination)
            .navigate(CollectionDetailDestination(BookCollectionKind.SMART_SCOPE, "scope-2"))
            .navigate(SeriesCatalogDestination("series:all", "lib-1"))
            .navigate(SeriesGenreListDestination("fantasy"))
            .navigate(SeriesDetailDestination("series-1", "lib-1"))
            .navigate(AuthorsCatalogDestination)
            .navigate(AuthorDetailDestination("author-1"))
            .navigate(AnnotationsDestination)
            .navigate(StatisticsDestination)
            .navigate(AchievementsDestination)
            .navigate(OptionsDestination)
            .navigate(SettingsCategoryDestination(OptionsCategory.GENERAL))
            .navigate(SettingsSubpageDestination(OptionsCategory.PLAYBACK, "android_auto"))
            .navigate(AboutDestination)
            .navigate(HomeSectionDestination(HomeSection.ON_DECK, "lib-1"))
            .navigate(GenreBooksDestination("science"))
            .navigate(BookDetailDestination("lib-1", "book-1", "file-1"))

        val restored = restoreNavigationState(saveNavigationState(state))

        assertEquals(state, restored)
    }

    @Test
    fun `compose saver preserves every serialized stack and entry id`() {
        val state = NavigationState(
            activePrimary = PrimaryRoot.HOME,
            stacks = mapOf(
                PrimaryRoot.HOME to listOf(
                    NavEntry(NavEntryId(1L), HomeDestination),
                    NavEntry(NavEntryId(2L), BookDetailDestination("lib-1", "book-1"))
                ),
                PrimaryRoot.LIBRARIES to listOf(
                    NavEntry(NavEntryId(3L), LibrariesDestination),
                    NavEntry(NavEntryId(4L), AuthorsCatalogDestination)
                )
            ),
            nextEntryId = 5L
        )
        val scope = object : SaverScope {
            override fun canBeSaved(value: Any): Boolean = true
        }

        val saved = with(NavigationStateSaver) { scope.save(state) }

        assertNotNull(saved)
        assertEquals(state, NavigationStateSaver.restore(saved!!))
    }

    @Test
    fun `corrupt or incomplete save falls back to a clean initial state`() {
        assertEquals(
            NavigationState.initial(PrimaryRoot.ME),
            restoreNavigationState(
                listOf(
                    "ME",
                    5L,
                    listOf(listOf("ME", listOf(listOf(1L, listOf("unknown")))))
                )
            )
        )
        assertEquals(
            NavigationState.initial(),
            restoreNavigationState(listOf("not-a-root", 2L, emptyList<Any>()))
        )
    }
}
