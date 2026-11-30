package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogDirectoryTreeTest {
    @Test
    fun `directory rows keep root choices visible and expand only the active branch`() {
        val root = CatalogNavigationTarget("root", "OPDS catalog")
        val allBooks = CatalogNavigationEntry("all", "All books", "all-target")
        val recent = CatalogNavigationEntry("recent", "Recent books", "recent-target")
        val fiction = CatalogNavigationEntry("fiction", "Fiction", "fiction-target")

        val rows = buildCatalogDirectoryRows(
            root = root,
            rootEntries = listOf(allBooks, recent),
            entriesByTargetId = mapOf(allBooks.targetId to listOf(fiction)),
            activePath = listOf(CatalogNavigationTarget(allBooks.targetId, allBooks.title))
        )

        assertEquals(listOf("OPDS catalog", "All books", "Fiction", "Recent books"), rows.map { it.title })
        assertEquals(listOf(CatalogNavigationTarget(allBooks.targetId, allBooks.title)), rows[1].path)
        assertEquals(listOf(CatalogNavigationTarget(allBooks.targetId, allBooks.title), CatalogNavigationTarget(fiction.targetId, fiction.title)), rows[2].path)
        assertEquals(2, rows[2].depth)
        assertTrue(rows[1].isCurrent)
        assertFalse(rows[3].isCurrent)
        assertTrue(rows[0].isRoot)
    }

    @Test
    fun `directory rows stop when a navigation target cycles to an ancestor`() {
        val root = CatalogNavigationTarget("root", "OPDS catalog")
        val loop = CatalogNavigationEntry("loop", "Loop", root.targetId)

        val rows = buildCatalogDirectoryRows(
            root = root,
            rootEntries = listOf(loop),
            entriesByTargetId = mapOf(root.targetId to listOf(loop)),
            activePath = listOf(CatalogNavigationTarget(loop.targetId, loop.title))
        )

        assertEquals(listOf("OPDS catalog", "Loop"), rows.map { it.title })
    }
}
