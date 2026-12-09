package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class CoverAspectLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun unreadMarkerClearsCoverCornerAndOverflow() {
        val plain = BookSummary("books", "plain", "file-plain", "Plain", readStatus = BookReadStatus.UNREAD)
        val grid = plain.copy(id = "grid", title = "Grid", coverAspectRatio = CoverAspectRatio.SQUARE)
        composeRule.setContent {
            BookOrbitTheme {
                Row {
                    Box(Modifier.width(80.dp)) { BookCardCoverSlot(plain, { null }) }
                    Box(Modifier.width(80.dp)) {
                        BookPosterCard(grid, { null }, onClick = {}, onMarkAsRead = {})
                    }
                }
            }
        }
        val covers = listOf(plain, grid).map {
            composeRule.onNodeWithTag("book-cover-${it.id}", useUnmergedTree = true).getUnclippedBoundsInRoot()
        }
        val markers = composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("unread-book-marker"), useUnmergedTree = true)
        val menu = composeRule.onNodeWithContentDescription("More options for Grid")
        val menuBounds = menu.getUnclippedBoundsInRoot()
        for (index in covers.indices) {
            val cover = covers[index]
            val mark = markers[index].assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("Unread marker should clear the right edge", cover.right - mark.right >= 7.dp)
            assertTrue("Unread marker should clear the top edge", mark.top - cover.top >= 7.dp)
            assertTrue("Unread marker should stay on the artwork", mark.bottom <= cover.bottom)
            if (index == 1) {
                assertTrue("Unread marker $mark should sit below overflow button $menuBounds", mark.top >= menuBounds.bottom)
            }
        }
        menu.performClick()
        composeRule.onNodeWithText("Mark as read").assertIsDisplayed()
    }

    @Test
    fun seriesIndexClearsBottomCornerOnNormalAndSelectedTiles() {
        val book = BookSummary("books", "indexed", "file-indexed", "Volume", seriesIndex = 12.0)
        var taps = 0
        val selected = androidx.compose.runtime.mutableStateOf(false)
        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.width(80.dp)) {
                    BookPosterCard(book, { null }, onClick = { taps++ }, showSeriesIndex = true, isSelected = selected.value)
                }
            }
        }
        val tile = composeRule.onNodeWithContentDescription("Volume", useUnmergedTree = true)
        val number = composeRule.onNodeWithText("#12", useUnmergedTree = true)
        for (isSelected in listOf(false, true)) {
            composeRule.runOnIdle { selected.value = isSelected }
            val tileBounds = tile.getUnclippedBoundsInRoot()
            val textBounds = number.assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("Series label needs a start inset", textBounds.left - tileBounds.left >= 7.dp)
            assertTrue("Series label needs a bottom inset", tileBounds.bottom - textBounds.bottom >= 7.dp)
        }
        tile.performClick()
        composeRule.runOnIdle { assertEquals(1, taps) }
    }

    @Test
    fun mixedBookAndSeriesCoversHaveCorrectShapesAndAlignedBottoms() {
        val portrait = BookSummary("books", "portrait", null, "Portrait")
        val square = BookSummary("audio", "square", null, "Square", coverAspectRatio = CoverAspectRatio.SQUARE)
        composeRule.setContent {
            BookOrbitTheme {
                Column {
                    Row {
                        Box(Modifier.width(100.dp)) { BookCardCoverSlot(portrait, { null }) }
                        Box(Modifier.width(100.dp)) { BookCardCoverSlot(square, { null }) }
                    }
                    Row {
                        Box(Modifier.width(100.dp)) {
                            SeriesCatalogCover(null, "portrait series", { null }, CoverAspectRatio.PORTRAIT)
                        }
                        Box(Modifier.width(100.dp)) {
                            SeriesCatalogCover(null, "square series", { null }, CoverAspectRatio.SQUARE)
                        }
                    }
                }
            }
        }

        listOf(
            "book-cover-portrait" to "book-cover-square",
            "series-cover-portrait series" to "series-cover-square series"
        ).forEach { (portraitTag, squareTag) ->
            val portraitBounds = composeRule.onNodeWithTag(portraitTag).getUnclippedBoundsInRoot()
            val squareBounds = composeRule.onNodeWithTag(squareTag).getUnclippedBoundsInRoot()
            assertEquals(
                2f / 3f,
                (portraitBounds.right - portraitBounds.left) / (portraitBounds.bottom - portraitBounds.top),
                0.02f
            )
            assertEquals(
                1f,
                (squareBounds.right - squareBounds.left) / (squareBounds.bottom - squareBounds.top),
                0.02f
            )
            assertEquals(portraitBounds.bottom.value, squareBounds.bottom.value, 0.5f)
        }
    }
}
