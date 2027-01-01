package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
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
    fun bookCoverProgressOverlayUsesTheThemePrimaryAccent() {
        val book = BookSummary(
            libraryId = "books",
            id = "progress-cover",
            fileId = "progress-file",
            title = "Progress cover",
            progressPercent = 50f
        )
        var expectedAccent = Color.Unspecified
        composeRule.setContent {
            BookOrbitTheme {
                expectedAccent = androidx.compose.material3.MaterialTheme.colorScheme.primary
                Box(Modifier.width(120.dp)) { BookCardCoverSlot(book, { null }) }
            }
        }

        val progress = composeRule.onNodeWithTag("book-cover-progress-overlay", useUnmergedTree = true)
        progress.assertIsDisplayed()
        val pixels = progress.captureToImage().toPixelMap()
        assertEquals(expectedAccent, pixels[pixels.width / 2, pixels.height / 2])
    }

    @Test
    fun bookCardCoverSlotOmitsUnreadMarkerWithoutChangingLayout() {
        val plain = BookSummary("books", "plain", "file-plain", "Plain", readStatus = BookReadStatus.UNREAD)
        val grid = plain.copy(id = "grid", title = "Grid", coverAspectRatio = CoverAspectRatio.SQUARE)
        val read = androidx.compose.runtime.mutableStateOf(false)
        val selected = androidx.compose.runtime.mutableStateOf(false)
        composeRule.setContent {
            BookOrbitTheme {
                Row {
                    Box(Modifier.width(80.dp)) { BookCardCoverSlot(plain, { null }) }
                    Box(Modifier.width(80.dp)) {
                        BookPosterCard(grid.copy(isRead = read.value), { null }, onClick = {},
                            onMarkAsRead = {}, isSelected = selected.value)
                    }
                }
            }
        }
        val menu = composeRule.onNodeWithContentDescription("More options for Grid")
        val selectedCard = composeRule.onNodeWithTag("book_card_grid", useUnmergedTree = true)
        val marker = composeRule.onNodeWithTag("unread-book-marker", useUnmergedTree = true)
        var unselectedCardBounds: androidx.compose.ui.unit.DpRect? = null
        var unselectedCoverBounds: androidx.compose.ui.unit.DpRect? = null
        for (isSelected in listOf(false, true)) {
            composeRule.runOnIdle { selected.value = isSelected }
            val cardBounds = selectedCard.getUnclippedBoundsInRoot()
            val coverBounds = composeRule.onNodeWithTag("book-cover-grid", useUnmergedTree = true).getUnclippedBoundsInRoot()
            if (!isSelected) {
                unselectedCardBounds = cardBounds
                unselectedCoverBounds = coverBounds
            } else {
                assertEquals(unselectedCardBounds, cardBounds)
                assertEquals(unselectedCoverBounds, coverBounds)
            }
            marker.assertDoesNotExist()
            menu.assertIsDisplayed()
        }
        val menuBounds = menu.getUnclippedBoundsInRoot()
        composeRule.runOnIdle { read.value = true }
        marker.assertDoesNotExist()
        assertEquals(menuBounds, menu.getUnclippedBoundsInRoot())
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
    fun libraryBookCardKeepsSeriesIndexVisibleWhenSeriesNameIsLong() {
        val book = BookSummary(
            "books",
            "indexed-long-series",
            "file-indexed-long-series",
            "Volume",
            seriesName = "A very long series name that must be truncated",
            seriesIndex = 12.0
        )
        composeRule.setContent {
            BookOrbitTheme {
                Box(Modifier.width(80.dp)) {
                    BookPosterCard(book, { null }, onClick = {})
                }
            }
        }

        val tile = composeRule.onNodeWithContentDescription("Volume", useUnmergedTree = true)
        val number = composeRule.onNodeWithText("#12 ·", useUnmergedTree = true)
        val tileBounds = tile.getUnclippedBoundsInRoot()
        val numberBounds = number.assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Series index must remain inside the card", numberBounds.left >= tileBounds.left)
        assertTrue("Series index must remain inside the card", numberBounds.right <= tileBounds.right)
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

    @Test
    fun verticalGridRowsUseTheTallestCoverAspectRatioInEachRow() {
        val books = listOf(
            BookSummary("audio", "square-a", null, "Square A", coverAspectRatio = CoverAspectRatio.SQUARE),
            BookSummary("audio", "square-b", null, "Square B", coverAspectRatio = CoverAspectRatio.SQUARE),
            BookSummary("books", "mixed-portrait", null, "Mixed Portrait"),
            BookSummary("audio", "mixed-square", null, "Mixed Square", coverAspectRatio = CoverAspectRatio.SQUARE),
            BookSummary("books", "portrait-a", null, "Portrait A"),
            BookSummary("books", "portrait-b", null, "Portrait B")
        )
        composeRule.setContent {
            BookOrbitTheme {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.width(240.dp).height(700.dp),
                    contentPadding = PaddingValues(0.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(books, key = { it.id }) { book ->
                        Box(Modifier.fillMaxWidth().testTag("grid-slot-${book.id}")) {
                            BookCardCoverSlot(
                                book = book,
                                coverLoader = { null },
                                useBookAspectRatioForSlot = true
                            )
                        }
                    }
                }
            }
        }

        val squareA = composeRule.onNodeWithTag("grid-slot-square-a").getUnclippedBoundsInRoot()
        val squareB = composeRule.onNodeWithTag("grid-slot-square-b").getUnclippedBoundsInRoot()
        val mixedPortrait = composeRule.onNodeWithTag("grid-slot-mixed-portrait").getUnclippedBoundsInRoot()
        val mixedSquare = composeRule.onNodeWithTag("grid-slot-mixed-square").getUnclippedBoundsInRoot()
        val portraitA = composeRule.onNodeWithTag("grid-slot-portrait-a").getUnclippedBoundsInRoot()
        val portraitB = composeRule.onNodeWithTag("grid-slot-portrait-b").getUnclippedBoundsInRoot()
        val squareHeight = (squareA.bottom - squareA.top).value
        val mixedPortraitHeight = (mixedPortrait.bottom - mixedPortrait.top).value
        val mixedSquareHeight = (mixedSquare.bottom - mixedSquare.top).value
        val portraitAHeight = (portraitA.bottom - portraitA.top).value
        val portraitBHeight = (portraitB.bottom - portraitB.top).value

        assertEquals(squareA.top.value, squareB.top.value, 0.5f)
        assertEquals(squareA.bottom.value, squareB.bottom.value, 0.5f)
        assertEquals(squareHeight, portraitAHeight, 0.5f)
        assertEquals(squareA.bottom.value + 12f, mixedPortrait.top.value, 0.5f)

        assertEquals(mixedPortrait.top.value, mixedSquare.top.value, 0.5f)
        assertEquals(mixedPortraitHeight, mixedSquareHeight, 0.5f)
        assertEquals(mixedPortrait.bottom.value + 12f, portraitA.top.value, 0.5f)
        assertEquals(portraitA.top.value, portraitB.top.value, 0.5f)
        assertEquals(portraitAHeight, portraitBHeight, 0.5f)
    }
}
