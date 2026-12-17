package com.vangeaux.lagrange.navigation

internal sealed interface BreadcrumbNode {
    data class Primary(
        val primary: PrimaryRoot,
        val titleKey: String
    ) : BreadcrumbNode

    data class Page(
        val destination: AppDestination,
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
 * Builds breadcrumbs from the current page chain and the modal suffix of the Back Stack.
 *
 * Rules:
 * 1. A primary root alone has no breadcrumb.
 * 2. Nested pages contribute their real page titles, excluding modal detours.
 * 3. While a modal is open, its modal suffix is reduced to a legal semantic chain using
 *    [ModalRelationTable]; an invalid intervening modal may be dropped so an earlier legal
 *    ancestor is retained.
 * 4. The first modal normally contributes its semantic tag; later nested modals contribute
 *    content labels only. The first tag is omitted when the current page already carries the
 *    same semantic attribute (for example, Authors -> AuthorDetail).
 * 5. When the immediate predecessor cannot parent the new modal, the chain walks backward to
 *    the nearest legal ancestor that does not already contain that modal kind. This preserves a
 *    surviving semantic ancestor such as Author while dropping an invalid intermediate Book.
 * 6. If no ancestor can parent the new modal, a fresh chain starts at the current modal.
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
        if (currentSpec.kind == PresentationKind.FLOW) {
            return BreadcrumbPath.Empty
        }

        val lastPageIndex = activeStack.indexOfLast { entry ->
            val kind = sitemap.specFor(entry.destination).kind
            kind == PresentationKind.PRIMARY || kind == PresentationKind.PAGE
        }
        if (lastPageIndex < 0) return BreadcrumbPath.Empty
        val pageEntries = activeStack
            .take(lastPageIndex + 1)
            .filter { entry ->
                val kind = sitemap.specFor(entry.destination).kind
                kind == PresentationKind.PRIMARY || kind == PresentationKind.PAGE
            }
        val pageNodes = buildList {
            pageEntries.forEachIndexed { index, entry ->
                val spec = sitemap.specFor(entry.destination)
                if (index == 0) {
                    val primary = entry.destination.primaryRootOrNull()
                        ?: return@forEachIndexed
                    add(
                        BreadcrumbNode.Primary(
                            primary = primary,
                            titleKey = spec.titleKeyFor(entry.destination)
                        )
                    )
                } else {
                    add(
                        BreadcrumbNode.Page(
                            destination = entry.destination,
                            titleKey = spec.titleKeyFor(entry.destination)
                        )
                    )
                }
            }
        }

        if (currentSpec.kind != PresentationKind.MODAL) {
            return if (pageNodes.size <= 1) {
                BreadcrumbPath.Empty
            } else {
                BreadcrumbPath(pageNodes)
            }
        }

        val modalSuffix = activeStack.drop(lastPageIndex + 1)
        val chain = longestValidModalChain(modalSuffix)
        if (chain.isEmpty()) return BreadcrumbPath.Empty

        val firstSpec = sitemap.specFor(chain.first().destination)
        val firstKind = firstSpec.modalKind ?: return BreadcrumbPath.Empty
        val lastPageSpec = sitemap.specFor(pageEntries.last().destination)
        val showFirstTag = lastPageSpec.attributeKey != firstSpec.modalTagKey

        return BreadcrumbPath(
            buildList {
                addAll(pageNodes)
                if (showFirstTag) {
                    add(
                        BreadcrumbNode.ModalTag(
                            modalKind = firstKind,
                            tagKey = firstSpec.modalTagKey ?: firstSpec.key
                        )
                    )
                }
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

        for (entry in entries) {
            val spec = sitemap.specFor(entry.destination)
            val kind = spec.modalKind
            if (spec.kind != PresentationKind.MODAL || kind == null) {
                chain = emptyList()
                continue
            }

            val parentIndex = chain.indices.reversed().firstOrNull { index ->
                val parentKind = sitemap.specFor(chain[index].destination).modalKind
                val prefix = chain.subList(0, index + 1)
                parentKind != null &&
                    modalRelations.canNest(parentKind, kind) &&
                    prefix.none { ancestor ->
                        sitemap.specFor(ancestor.destination).modalKind == kind
                    }
            }
            if (parentIndex != null) {
                chain = chain.take(parentIndex + 1) + entry
            } else {
                chain = listOf(entry)
            }
        }
        return chain
    }
}
