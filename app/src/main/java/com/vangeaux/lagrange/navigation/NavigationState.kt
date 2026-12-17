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
 * Each primary destination owns a persistent stack. Back always pops the active stack and
 * never deduplicates destinations or derives a parent from breadcrumbs.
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

    /** Switches primary destinations while preserving every primary's page and modal stack. */
    fun selectPrimary(root: PrimaryRoot): NavigationState {
        if (root == activePrimary) return this
        val existing = stacks[root]
        if (existing != null) {
            return copy(activePrimary = root)
        }
        val rootEntry = NavEntry(
            id = NavEntryId(nextEntryId),
            destination = root.destination()
        )
        return copy(
            activePrimary = root,
            stacks = stacks + (root to listOf(rootEntry)),
            nextEntryId = nextEntryId + 1L
        )
    }

    fun snapshot(): NavigationSnapshot = NavigationSnapshot(
        activePrimary = activePrimary,
        stacks = stacks,
        nextEntryId = nextEntryId
    )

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
