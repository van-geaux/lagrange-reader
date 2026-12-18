package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubNavigationChapterTest {
    @Test
    fun `navigation entries use toc order and preserve toc indexes`() {
        val toc = listOf(
            EpubNavigationTocEntry("Cover", "p-cover.xhtml"),
            EpubNavigationTocEntry("Chapter One", "p-007.xhtml#toc-001"),
            EpubNavigationTocEntry("Chapter Two", "p-008.xhtml#toc-002")
        )
        val readingOrder = listOf(
            "p-cover.xhtml",
            "p-001.xhtml",
            "p-007.xhtml",
            "p-008.xhtml"
        )

        val chapters = epubNavigationChapterSpecs(toc, readingOrder) { "Fallback $it" }

        assertEquals(listOf("Cover", "Chapter One", "Chapter Two"), chapters.map { it.title })
        assertEquals(listOf(0, 2, 3), chapters.map { it.spineIndex })
        assertEquals(listOf(0, 1, 2), chapters.map { it.tocIndex })
    }

    @Test
    fun `missing or unusable toc entries are ignored`() {
        val toc = listOf(
            EpubNavigationTocEntry("Missing", "not-in-spine.xhtml"),
            EpubNavigationTocEntry(null, "p-002.xhtml#toc-002")
        )
        val readingOrder = listOf("p-001.xhtml", "p-002.xhtml")

        val chapters = epubNavigationChapterSpecs(toc, readingOrder) { "Fallback $it" }

        assertEquals(listOf("Fallback 1"), chapters.map { it.title })
        assertEquals(listOf(1), chapters.map { it.spineIndex })
    }

    @Test
    fun `anchors do not prevent reading order matching`() {
        val toc = listOf(EpubNavigationTocEntry("Chapter", "p-007.xhtml#toc-001"))
        val readingOrder = listOf("p-007.xhtml")

        val chapters = epubNavigationChapterSpecs(toc, readingOrder) { "Fallback $it" }

        assertEquals(1, chapters.size)
        assertEquals(0, chapters.single().spineIndex)
    }

    @Test
    fun `current chapter follows the last toc entry at or before the spine`() {
        val spines = listOf(0, 2, 7)

        assertEquals(0, navigationChapterIndexForSpine(0, spines))
        assertEquals(0, navigationChapterIndexForSpine(1, spines))
        assertEquals(1, navigationChapterIndexForSpine(2, spines))
        assertEquals(2, navigationChapterIndexForSpine(9, spines))
        assertEquals(0, navigationChapterIndexForSpine(0, emptyList()))
    }

    @Test
    fun `current chapter uses spine order even when toc order is not sorted`() {
        val spines = listOf(7, 0, 2)

        assertEquals(1, navigationChapterIndexForSpine(0, spines))
        assertEquals(2, navigationChapterIndexForSpine(3, spines))
        assertEquals(0, navigationChapterIndexForSpine(9, spines))
    }

    @Test
    fun `unusable toc leaves no specs for the caller to fall back`() {
        val toc = listOf(EpubNavigationTocEntry("Missing", "not-in-spine.xhtml"))

        val chapters = epubNavigationChapterSpecs(toc, listOf("p-001.xhtml")) { "Fallback $it" }

        assertEquals(emptyList<EpubNavigationChapterSpec>(), chapters)
    }

    @Test
    fun `chapter picker is enabled only when multiple usable TOC entries exist`() {
        val readingOrder = listOf("p-001.xhtml", "p-002.xhtml")
        val noToc = epubNavigationChapterSpecs(emptyList(), readingOrder) { "Fallback $it" }
        val unusableToc = epubNavigationChapterSpecs(
            listOf(EpubNavigationTocEntry("Missing", "not-in-spine.xhtml")),
            readingOrder
        ) { "Fallback $it" }
        val oneTocEntry = epubNavigationChapterSpecs(
            listOf(EpubNavigationTocEntry("Only chapter", "p-001.xhtml")),
            readingOrder
        ) { "Fallback $it" }
        val multipleTocEntries = epubNavigationChapterSpecs(
            listOf(
                EpubNavigationTocEntry("Chapter one", "p-001.xhtml"),
                EpubNavigationTocEntry("Chapter two", "p-002.xhtml")
            ),
            readingOrder
        ) { "Fallback $it" }

        assertFalse(shouldEnableEpubChapterPicker(noToc.size))
        assertFalse(shouldEnableEpubChapterPicker(unusableToc.size))
        assertFalse(shouldEnableEpubChapterPicker(oneTocEntry.size))
        assertTrue(shouldEnableEpubChapterPicker(multipleTocEntries.size))
    }
}
