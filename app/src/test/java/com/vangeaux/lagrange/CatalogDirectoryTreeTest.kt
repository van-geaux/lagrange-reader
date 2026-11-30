package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogDirectoryTreeTest {
    @Test
    fun `directory rows show only the active feed folders`() {
        val root = CatalogNavigationTarget("root", "Root")
        val libraries = CatalogNavigationEntry("libraries", "Libraries", "libraries-target")
        val recent = CatalogNavigationEntry("recent", "Recent", "recent-target")
        val lightNovel = CatalogNavigationEntry("light-novel", "Light Novel", "light-novel-target")
        val activePath = listOf(CatalogNavigationTarget(libraries.targetId, libraries.title))

        val rows = buildCatalogDirectoryRows(
            root = root,
            rootEntries = listOf(libraries, recent),
            entriesByTargetId = mapOf(libraries.targetId to listOf(lightNovel)),
            activePath = activePath
        )

        assertEquals(listOf("Light Novel"), rows.map { it.title })
        assertEquals(activePath + CatalogNavigationTarget(lightNovel.targetId, lightNovel.title), rows.single().path)
        assertFalse(rows.single().isRoot)
    }

    @Test
    fun `root feed folders do not repeat the breadcrumb root as a list row`() {
        val root = CatalogNavigationTarget("root", "Root")
        val libraries = CatalogNavigationEntry("libraries", "Libraries", "libraries-target")
        val recent = CatalogNavigationEntry("recent", "Recent", "recent-target")

        val rows = buildCatalogDirectoryRows(
            root = root,
            rootEntries = listOf(libraries, recent),
            entriesByTargetId = emptyMap(),
            activePath = emptyList()
        )

        assertEquals(listOf("Libraries", "Recent"), rows.map { it.title })
        assertEquals(listOf(CatalogNavigationTarget(libraries.targetId, libraries.title)), rows.first().path)
    }
}
