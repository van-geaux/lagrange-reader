package com.vangeaux.lagrange.navigation

/**
 * Directed modal-to-modal relations used for breadcrumb nesting.
 *
 * The table does not restrict navigation. It decides whether a new modal may extend the current
 * semantic chain or reconnect to an earlier legal ancestor when intervening history entries
 * cannot parent it. Each resulting adjacent pair is legal, supporting chains such as
 * author -> series -> book.
 */
internal class ModalRelationTable(
    allowedChildren: Map<ModalKind, Set<ModalKind>>
) {
    private val childrenByParent: Map<ModalKind, Set<ModalKind>> =
        allowedChildren.mapValues { (_, children) -> children.toSet() }

    val edges: Set<ModalNestingEdge>
        get() = buildSet {
            childrenByParent.forEach { (parent, children) ->
                children.forEach { child -> add(ModalNestingEdge(parent, child)) }
            }
        }

    fun canNest(parent: ModalKind, child: ModalKind): Boolean =
        child in childrenByParent[parent].orEmpty()

    fun validate(sitemap: DestinationSitemap): List<String> = buildList {
        val registeredKinds = sitemap.registeredModalKinds
        edges.forEach { edge ->
            if (edge.parent !in registeredKinds) {
                add("Modal relation parent ${edge.parent} is not registered in the sitemap.")
            }
            if (edge.child !in registeredKinds) {
                add("Modal relation child ${edge.child} is not registered in the sitemap.")
            }
            if (edge.parent == edge.child) {
                add("Modal ${edge.parent} cannot nest inside itself.")
            }
            if (edge.parent != edge.child && canReach(edge.child, edge.parent)) {
                add("Modal relation cycle detected: ${edge.parent} -> ${edge.child}.")
            }
        }
    }

    private fun canReach(from: ModalKind, target: ModalKind): Boolean {
        val visited = mutableSetOf<ModalKind>()
        val pending = ArrayDeque<ModalKind>()
        pending += from
        while (pending.isNotEmpty()) {
            val current = pending.removeFirst()
            if (current == target) return true
            if (!visited.add(current)) continue
            childrenByParent[current].orEmpty().forEach { pending += it }
        }
        return false
    }
}

internal data class ModalNestingEdge(
    val parent: ModalKind,
    val child: ModalKind
)
