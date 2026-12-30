package com.vangeaux.lagrange

import org.junit.Assert.assertEquals
import org.junit.Test

class SeriesCatalogSelectionTest {
    @Test
    fun `toggling a series adds and removes its stable id`() {
        val selected = toggledSeriesSelection(emptySet(), "series-a")

        assertEquals(setOf("series-a"), selected)
        assertEquals(emptySet<String>(), toggledSeriesSelection(selected, "series-a"))
    }

    @Test
    fun `selected series preserve catalog order`() {
        val items = listOf(
            SeriesSummary(id = "series-b", name = "B"),
            SeriesSummary(id = "series-a", name = "A")
        )

        assertEquals(
            listOf("series-b", "series-a"),
            selectSeriesItems(items, setOf("series-a", "series-b")).map { it.id }
        )
    }
}
