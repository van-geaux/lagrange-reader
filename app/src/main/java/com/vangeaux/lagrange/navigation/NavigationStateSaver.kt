package com.vangeaux.lagrange.navigation

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.vangeaux.lagrange.BookCollectionKind
import com.vangeaux.lagrange.HomeSection
import com.vangeaux.lagrange.OptionsCategory

internal val NavigationStateSaver: Saver<NavigationState, Any> = listSaver(
    save = { state -> saveNavigationState(state) },
    restore = { saved -> restoreNavigationState(saved) }
)

internal fun saveNavigationState(state: NavigationState): List<Any> = listOf<Any>(
    state.activePrimary.name,
    state.nextEntryId,
    state.stacks.entries.map { (root, entries) ->
        listOf<Any>(
            root.name,
            entries.map { entry ->
                listOf(entry.id.value, saveDestination(entry.destination))
            }
        )
    }
)

internal fun restoreNavigationState(saved: List<Any?>): NavigationState {
    val activePrimary = (saved.getOrNull(0) as? String)
        ?.let { name -> PrimaryRoot.entries.firstOrNull { it.name == name } }
        ?: PrimaryRoot.HOME
    val nextEntryId = (saved.getOrNull(1) as? Number)?.toLong()
    val rawStacks = saved.getOrNull(2) as? List<*> ?: return NavigationState.initial(activePrimary)

    val stacks = linkedMapOf<PrimaryRoot, List<NavEntry>>()
    for (rawStack in rawStacks) {
        val stackValues = rawStack as? List<*> ?: return NavigationState.initial(activePrimary)
        val root = (stackValues.getOrNull(0) as? String)
            ?.let { name -> PrimaryRoot.entries.firstOrNull { it.name == name } }
            ?: return NavigationState.initial(activePrimary)
        val rawEntries = stackValues.getOrNull(1) as? List<*>
            ?: return NavigationState.initial(activePrimary)
        val entries = mutableListOf<NavEntry>()
        for (rawEntry in rawEntries) {
            val entryValues = rawEntry as? List<*> ?: return NavigationState.initial(activePrimary)
            val id = (entryValues.getOrNull(0) as? Number)?.toLong()
                ?: return NavigationState.initial(activePrimary)
            val destination = restoreDestination(entryValues.getOrNull(1))
                ?: return NavigationState.initial(activePrimary)
            entries += NavEntry(NavEntryId(id), destination)
        }
        if (entries.isEmpty()) return NavigationState.initial(activePrimary)
        stacks[root] = entries
    }

    if (stacks.isEmpty() || activePrimary !in stacks) {
        return NavigationState.initial(activePrimary)
    }
    val maxId = stacks.values.flatten().maxOfOrNull { it.id.value } ?: 0L
    val restoredNextId = nextEntryId?.takeIf { it > maxId } ?: (maxId + 1L)
    return runCatching {
        NavigationState(
            activePrimary = activePrimary,
            stacks = stacks,
            nextEntryId = restoredNextId
        )
    }.getOrElse {
        NavigationState.initial(activePrimary)
    }
}

private fun saveDestination(destination: AppDestination): List<Any?> = when (destination) {
    HomeDestination -> listOf("home")
    LibrariesDestination -> listOf("libraries")
    SearchDestination -> listOf("search")
    MeDestination -> listOf("me")
    is DownloadsDestination -> listOf("downloads", destination.libraryId)
    CollectionsDestination -> listOf("collections")
    is CollectionDetailDestination -> listOf(
        "collection_detail",
        destination.collectionKind.name,
        destination.collectionId
    )
    is SeriesCatalogDestination -> listOf(
        "series_catalog",
        destination.persistenceKey,
        destination.libraryId
    )
    is SeriesGenreListDestination -> listOf("series_genre_list", destination.genre)
    is SeriesDetailDestination -> listOf(
        "series_detail",
        destination.seriesKey,
        destination.libraryId
    )
    AuthorsCatalogDestination -> listOf("authors_catalog")
    is AuthorDetailDestination -> listOf("author_detail", destination.authorId)
    AnnotationsDestination -> listOf("annotations")
    StatisticsDestination -> listOf("statistics")
    AchievementsDestination -> listOf("achievements")
    OptionsDestination -> listOf("options")
    is SettingsCategoryDestination -> listOf("settings_category", destination.category.name)
    is SettingsSubpageDestination -> listOf(
        "settings_subpage",
        destination.category.name,
        destination.subDestination
    )
    AboutDestination -> listOf("about")
    is HomeSectionDestination -> listOf(
        "home_section",
        destination.section.name,
        destination.libraryId
    )
    is GenreBooksDestination -> listOf("genre_books", destination.genre)
    is BookDetailDestination -> listOf(
        "book_detail",
        destination.libraryId,
        destination.bookId,
        destination.fileId
    )
    else -> listOf("unknown")
}

private fun restoreDestination(saved: Any?): AppDestination? {
    val values = saved as? List<*> ?: return null
    val tag = values.getOrNull(0) as? String ?: return null
    return when (tag) {
        "home" -> HomeDestination
        "libraries" -> LibrariesDestination
        "search" -> SearchDestination
        "me" -> MeDestination
        "downloads" -> DownloadsDestination(values.getOrNull(1) as? String)
        "collections" -> CollectionsDestination
        "collection_detail" -> {
            val kind = (values.getOrNull(1) as? String)
                ?.let { name -> BookCollectionKind.entries.firstOrNull { it.name == name } }
                ?: return null
            val id = values.getOrNull(2) as? String ?: return null
            CollectionDetailDestination(kind, id)
        }
        "series_catalog" -> SeriesCatalogDestination(
            persistenceKey = values.getOrNull(1) as? String ?: return null,
            libraryId = values.getOrNull(2) as? String
        )
        "series_genre_list" -> SeriesGenreListDestination(
            values.getOrNull(1) as? String ?: return null
        )
        "series_detail" -> SeriesDetailDestination(
            seriesKey = values.getOrNull(1) as? String ?: return null,
            libraryId = values.getOrNull(2) as? String
        )
        "authors_catalog" -> AuthorsCatalogDestination
        "author_detail" -> AuthorDetailDestination(
            values.getOrNull(1) as? String ?: return null
        )
        "annotations" -> AnnotationsDestination
        "statistics" -> StatisticsDestination
        "achievements" -> AchievementsDestination
        "options" -> OptionsDestination
        "settings_category" -> (values.getOrNull(1) as? String)
            ?.let { name -> OptionsCategory.entries.firstOrNull { it.name == name } }
            ?.let(::SettingsCategoryDestination)
        "settings_subpage" -> {
            val category = (values.getOrNull(1) as? String)
                ?.let { name -> OptionsCategory.entries.firstOrNull { it.name == name } }
                ?: return null
            val sub = values.getOrNull(2) as? String ?: return null
            SettingsSubpageDestination(category, sub)
        }
        "about" -> AboutDestination
        "home_section" -> (values.getOrNull(1) as? String)
            ?.let { name -> HomeSection.entries.firstOrNull { it.name == name } }
            ?.let { section ->
                HomeSectionDestination(
                    section = section,
                    libraryId = values.getOrNull(2) as? String
                )
            }
        "genre_books" -> GenreBooksDestination(
            values.getOrNull(1) as? String ?: return null
        )
        "book_detail" -> BookDetailDestination(
            libraryId = values.getOrNull(1) as? String ?: return null,
            bookId = values.getOrNull(2) as? String ?: return null,
            fileId = values.getOrNull(3) as? String
        )
        else -> null
    }
}
