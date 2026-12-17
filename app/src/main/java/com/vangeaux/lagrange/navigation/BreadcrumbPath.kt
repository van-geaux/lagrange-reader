package com.vangeaux.lagrange.navigation

internal sealed interface BreadcrumbNode {
    data class Primary(
        val primary: PrimaryRoot,
        val titleKey: String
    ) : BreadcrumbNode

    data class ModalTag(
        val modalKind: ModalKind,
        val tagKey: String
    ) : BreadcrumbNode

    data class ModalContent(
        val entryId: NavEntryId,
        val destination: AppDestination,
        val label: String?,
        val fallbackTitleKey: String
    ) : BreadcrumbNode
}

internal data class BreadcrumbPath(
    val nodes: List<BreadcrumbNode>
) {
    val isEmpty: Boolean get() = nodes.isEmpty()

    companion object {
        val Empty = BreadcrumbPath(emptyList())
    }
}

internal fun interface ModalContentLabelProvider {
    fun labelFor(entry: NavEntry): String?

    companion object {
        val None = ModalContentLabelProvider { null }
    }
}

/**
 * Builds breadcrumbs from the active primary destination and the consecutive modal suffix of
 * the Back Stack.
 *
 * Rules:
 * 1. Breadcrumbs exist only while the current entry is a modal.
 * 2. The first node is always the active primary context; intermediate pages are omitted.
 * 3. Every adjacent pair in the modal suffix is checked against [ModalRelationTable].
 * 4. The first modal contributes its tag; legally nested modals contribute content labels only.
 * 5. An invalid edge or repeated modal kind starts a fresh chain at the current modal.
 */
internal class BreadcrumbPathBuilder(
    private val sitemap: DestinationSitemap,
    private val modalRelations: ModalRelationTable
) {
    fun build(
        state: NavigationState,
        labels: ModalContentLabelProvider = ModalContentLabelProvider.None
    ): BreadcrumbPath {
        val activeStack = state.currentStack
        val currentSpec = sitemap.specFor(state.currentEntry.destination)
        if (currentSpec.kind != PresentationKind.MODAL) {
            return BreadcrumbPath.Empty
        }

        val modalSuffix = activeStack.takeLastWhile { entry ->
            sitemap.specFor(entry.destination).kind == PresentationKind.MODAL
        }
        val chain = longestValidModalChain(modalSuffix)
        if (chain.isEmpty()) return BreadcrumbPath.Empty

        val rootDestination = state.activePrimary.destination()
        val rootTitleKey = sitemap.titleKeyFor(rootDestination)
        val firstSpec = sitemap.specFor(chain.first().destination)
        val firstKind = firstSpec.modalKind ?: return BreadcrumbPath.Empty

        return BreadcrumbPath(
            buildList {
                add(
                    BreadcrumbNode.Primary(
                        primary = state.activePrimary,
                        titleKey = rootTitleKey
                    )
                )
                add(
                    BreadcrumbNode.ModalTag(
                        modalKind = firstKind,
                        tagKey = firstSpec.modalTagKey ?: firstSpec.key
                    )
                )
                chain.forEach { entry ->
                    val spec = sitemap.specFor(entry.destination)
                    add(
                        BreadcrumbNode.ModalContent(
                            entryId = entry.id,
                            destination = entry.destination,
                            label = labels.labelFor(entry),
                            fallbackTitleKey = spec.titleKeyFor(entry.destination)
                        )
                    )
                }
            }
        )
    }

    internal fun longestValidModalChain(entries: List<NavEntry>): List<NavEntry> {
        var chain = emptyList<NavEntry>()
        var usedKinds = emptySet<ModalKind>()

        for (entry in entries) {
            val spec = sitemap.specFor(entry.destination)
            val kind = spec.modalKind
            if (spec.kind != PresentationKind.MODAL || kind == null) {
                chain = emptyList()
                usedKinds = emptySet()
                continue
            }

            val previousKind = chain.lastOrNull()?.let { previous ->
                sitemap.specFor(previous.destination).modalKind
            }
            val canAppend = chain.isNotEmpty() &&
                previousKind != null &&
                modalRelations.canNest(previousKind, kind) &&
                kind !in usedKinds

            if (canAppend) {
                chain = chain + entry
                usedKinds = usedKinds + kind
            } else {
                chain = listOf(entry)
                usedKinds = setOf(kind)
            }
        }
        return chain
    }
}
