package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogDirectoryTreeTest {
    @Test
    fun `directory rows show root siblings and expand only the active branch`() {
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

        assertEquals(listOf("Root", "Libraries", "Light Novel", "Recent"), rows.map { it.title })
        assertEquals(activePath, rows[1].path)
        assertEquals(activePath + CatalogNavigationTarget(lightNovel.targetId, lightNovel.title), rows[2].path)
        assertEquals(2, rows[2].depth)
        assertTrue(rows[1].isCurrent)
        assertFalse(rows[3].isCurrent)
        assertTrue(rows[0].isRoot)
    }

    @Test
    fun `directory rows stop when a target cycles to an ancestor`() {
        val root = CatalogNavigationTarget("root", "Root")
        val loop = CatalogNavigationEntry("loop", "Loop", root.targetId)

        val rows = buildCatalogDirectoryRows(
            root = root,
            rootEntries = listOf(loop),
            entriesByTargetId = mapOf(root.targetId to listOf(loop)),
            activePath = listOf(CatalogNavigationTarget(loop.targetId, loop.title))
        )

        assertEquals(listOf("Root", "Loop"), rows.map { it.title })
    }
}
