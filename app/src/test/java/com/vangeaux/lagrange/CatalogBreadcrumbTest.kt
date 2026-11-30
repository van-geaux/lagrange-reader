package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogBreadcrumbTest {
    @Test
    fun rootPathShowsOnlyTheRootCrumb() {
        assertEquals(
            listOf(CatalogBreadcrumbSegment("Root", emptyList(), isCurrent = true)),
            buildCatalogBreadcrumbSegments("Root", emptyList())
        )
    }

    @Test
    fun nestedPathBuildsClickableAncestorPrefixesAndCurrentLeaf() {
        val libraries = CatalogNavigationTarget("libraries", "Libraries")
        val lightNovel = CatalogNavigationTarget("light-novel", "Light Novel")

        assertEquals(
            listOf(
                CatalogBreadcrumbSegment("Root", emptyList(), isCurrent = false),
                CatalogBreadcrumbSegment("Libraries", listOf(libraries), isCurrent = false),
                CatalogBreadcrumbSegment("Light Novel", listOf(libraries, lightNovel), isCurrent = true)
            ),
            buildCatalogBreadcrumbSegments("Root", listOf(libraries, lightNovel))
        )
    }
}
