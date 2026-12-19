package com.vangeaux.lagrange.navigation

internal data class NavEntryId(val value: Long)

/**
 * One real navigation visit. The same destination may be pushed repeatedly; each visit has
 * its own entry ID and independent page state.
 */
internal data class NavEntry(
    val id: NavEntryId,
    val destination: AppDestination
)

internal data class NavigationSnapshot(
    val activePrimary: PrimaryRoot,
    val stacks: Map<PrimaryRoot, List<NavEntry>>,
    val nextEntryId: Long
)

/**
 * Pure navigation state for the main app.
 *
 * The active primary owns the browser stack. Back always pops it and never deduplicates
 * destinations or derives a parent from breadcrumbs. Selecting a primary starts a fresh root
 * stack instead of restoring stale progress from an earlier tab visit.
 */
internal data class NavigationState(
    val activePrimary: PrimaryRoot,
    val stacks: Map<PrimaryRoot, List<NavEntry>>,
    val nextEntryId: Long
) {
    init {
        require(stacks.isNotEmpty()) { "Navigation requires at least one primary stack." }
        require(nextEntryId > 0L) { "nextEntryId must be positive." }

        val allEntries = stacks.values.flatten()
        val ids = allEntries.map { it.id.value }
        require(ids.all { it > 0L }) { "NavEntry IDs must be positive." }
        require(ids.distinct().size == ids.size) { "NavEntry IDs must be globally unique." }
        require(nextEntryId > (ids.maxOrNull() ?: 0L)) {
            "nextEntryId must be greater than every existing entry ID."
        }

        stacks.forEach { (root, entries) ->
            require(entries.isNotEmpty()) { "Primary stack $root cannot be empty." }
            require(entries.first().destination == root.destination()) {
                "Primary stack $root must start with its own primary destination."
            }
            require(entries.drop(1).none { it.destination.primaryRootOrNull() != null }) {
                "Primary destinations can only appear at the root of a primary stack."
            }
        }

        val activeStack = stacks[activePrimary]
        require(activeStack != null && activeStack.isNotEmpty()) {
            "Active primary $activePrimary must have a non-empty stack."
        }
    }

    val currentStack: List<NavEntry>
        get() = stacks.getValue(activePrimary)

    val currentEntry: NavEntry
        get() = currentStack.last()

    val canPop: Boolean
        get() = currentStack.size > 1

    fun stackFor(root: PrimaryRoot): List<NavEntry> =
        stacks[root].orEmpty()

    /** Always creates a new entry, even when an identical destination is already in history. */
    fun navigate(destination: AppDestination): NavigationState {
        require(destination.primaryRootOrNull() == null) {
            "Use selectPrimary() for primary destinations."
        }
        val entry = NavEntry(id = NavEntryId(nextEntryId), destination = destination)
        return copy(
            stacks = stacks + (activePrimary to currentStack + entry),
            nextEntryId = nextEntryId + 1L
        )
    }

    /**
     * Explicit content replacement, used only where that semantic is intended (for example,
     * moving between books in the same series). Ordinary navigation must use [navigate].
     */
    fun replaceTop(destination: AppDestination): NavigationState {
        require(destination.primaryRootOrNull() == null) {
            "A primary destination cannot replace a non-root entry."
        }
        require(currentStack.size > 1) {
            "A primary root entry cannot be replaced."
        }
        val entry = NavEntry(id = NavEntryId(nextEntryId), destination = destination)
        return copy(
            stacks = stacks + (activePrimary to (currentStack.dropLast(1) + entry)),
            nextEntryId = nextEntryId + 1L
        )
    }

    /** Pops the real previous screen. At a primary root this returns null for system Back. */
    fun pop(): NavigationState? {
        if (!canPop) return null
        return copy(stacks = stacks + (activePrimary to currentStack.dropLast(1)))
    }

    /**
     * Opens a fresh root for [root]. Primary navigation is not a history-restoring action: returning
     * to a tab starts at its root entry with a new ID so stale nested paths, scroll positions, and
     * transient form state from the previous visit cannot leak into the new visit.
     */
    fun selectPrimary(root: PrimaryRoot): NavigationState {
        if (root == activePrimary && currentStack.size == 1) return this
        val rootEntry = NavEntry(
            id = NavEntryId(nextEntryId),
            destination = root.destination()
        )
        return copy(
            activePrimary = root,
            stacks = mapOf(root to listOf(rootEntry)),
            nextEntryId = nextEntryId + 1L
        )
    }

    fun snapshot(): NavigationSnapshot = NavigationSnapshot(
        activePrimary = activePrimary,
        stacks = stacks,
        nextEntryId = nextEntryId
    )

    /**
     * Removes every modal from history while keeping primary and page entries in their original
     * order. Unlike truncating only the modal suffix, this also removes modal detours that were
     * followed by another page, so no stale account-scoped modal can become reachable again.
     */
    fun closeModals(sitemap: DestinationSitemap): NavigationState {
        val pageOnlyStacks = stacks.mapValues { (_, entries) ->
            entries.filterNot { entry ->
                sitemap.specFor(entry.destination).kind == PresentationKind.MODAL
            }
        }
        if (pageOnlyStacks == stacks) return this
        return copy(stacks = pageOnlyStacks)
    }

    fun sanitizedForCapabilities(
        seriesCatalogAvailable: Boolean,
        seriesDetailAvailable: Boolean = seriesCatalogAvailable,
        authorsAvailable: Boolean,
        annotationsAvailable: Boolean,
        statisticsAvailable: Boolean,
        achievementsAvailable: Boolean
    ): NavigationState {
        fun available(destination: AppDestination): Boolean = when (destination) {
            is SeriesCatalogDestination,
            is SeriesGenreListDestination -> seriesCatalogAvailable
            is SeriesDetailDestination -> seriesDetailAvailable
            AuthorsCatalogDestination, is AuthorDetailDestination -> authorsAvailable
            AnnotationsDestination -> annotationsAvailable
            StatisticsDestination -> statisticsAvailable
            AchievementsDestination -> achievementsAvailable
            else -> true
        }
        val sanitizedStacks = stacks.mapValues { (_, entries) ->
            entries.takeWhile { available(it.destination) }
        }
        if (sanitizedStacks == stacks) return this
        return copy(stacks = sanitizedStacks)
    }

    companion object {
        fun initial(root: PrimaryRoot = PrimaryRoot.HOME): NavigationState {
            val rootEntry = NavEntry(
                id = NavEntryId(1L),
                destination = root.destination()
            )
            return NavigationState(
                activePrimary = root,
                stacks = mapOf(root to listOf(rootEntry)),
                nextEntryId = 2L
            )
        }

        fun restore(snapshot: NavigationSnapshot): NavigationState {
            return NavigationState(
                activePrimary = snapshot.activePrimary,
                stacks = snapshot.stacks,
                nextEntryId = snapshot.nextEntryId
            )
        }
    }
}

private fun PrimaryRoot.primaryOrdinal(tabletLayoutEnabled: Boolean): Int = when (this) {
    PrimaryRoot.SEARCH -> if (tabletLayoutEnabled) 0 else 2
    PrimaryRoot.HOME -> if (tabletLayoutEnabled) 1 else 0
    PrimaryRoot.LIBRARIES -> if (tabletLayoutEnabled) 2 else 1
    PrimaryRoot.ME -> 3
}

internal fun primaryNavigationDirection(
    initial: PrimaryRoot,
    target: PrimaryRoot,
    tabletLayoutEnabled: Boolean
): Int {
    val initialOrdinal = initial.primaryOrdinal(tabletLayoutEnabled)
    val targetOrdinal = target.primaryOrdinal(tabletLayoutEnabled)
    return when {
        targetOrdinal > initialOrdinal -> 1
        targetOrdinal < initialOrdinal -> -1
        else -> 0
    }
}
