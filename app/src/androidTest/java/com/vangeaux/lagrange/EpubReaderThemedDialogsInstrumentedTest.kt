package com.vangeaux.lagrange

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EpubReaderThemedDialogsInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val bookmark = EpubBookmark(
        id = "bookmark-1",
        bookId = "book-1",
        cfi = null,
        title = "Chapter 7",
        note = "A saved note"
    )

    @Test
    fun bookmarkListShowsItemsAndTransitionsToItsActions() {
        val dialog = mutableStateOf<EpubReaderDialogContent?>(
            EpubReaderDialogContent.BookmarkList(listOf(bookmark), supportsEditing = true)
        )
        var selectedId: String? = null
        var editId: String? = null

        composeRule.setContent {
            EpubReaderDialogHost(
                theme = EpubReaderTheme.Light,
                dialog = dialog.value,
                onDismiss = { dialog.value = null },
                onSelectBookmark = { selected ->
                    selectedId = selected.id
                    dialog.value = EpubReaderDialogContent.BookmarkActions(selected, supportsEditing = true)
                },
                onEditBookmark = { selected ->
                    editId = selected.id
                    dialog.value = EpubReaderDialogContent.BookmarkEdit(selected)
                },
                onDeleteBookmark = { selected ->
                    dialog.value = EpubReaderDialogContent.BookmarkDelete(selected)
                }
            )
        }

        composeRule.onNodeWithText("Bookmarks").assertIsDisplayed()
        composeRule.onNodeWithText("Chapter 7").assertIsDisplayed()
        composeRule.onNodeWithText("A saved note").assertIsDisplayed()
        composeRule.onNodeWithText("Bookmark this location").assertIsDisplayed()
        composeRule.onNodeWithTag("epub-reader-bookmark-row-0").performClick()
        composeRule.onNodeWithText("Open").assertIsDisplayed()
        composeRule.onNodeWithText("Edit title or note").performClick()

        composeRule.runOnIdle {
            assertEquals("bookmark-1", selectedId)
            assertEquals("bookmark-1", editId)
        }
        composeRule.onNodeWithText("Edit title or note").assertIsDisplayed()
        composeRule.onNodeWithTag("epub-reader-bookmark-title-input").assertIsDisplayed()

        composeRule.runOnIdle {
            dialog.value = EpubReaderDialogContent.BookmarkActions(bookmark, supportsEditing = false)
        }
        composeRule.onAllNodesWithText("Edit title or note").assertCountEquals(0)
        composeRule.onNodeWithText("Delete").performClick()
        composeRule.onNodeWithText("Delete this bookmark?").assertIsDisplayed()
    }

    @Test
    fun bookmarkFormsValidateTitleAndSubmitCreateAndEditValues() {
        val dialog = mutableStateOf<EpubReaderDialogContent?>(
            EpubReaderDialogContent.BookmarkCreate(initialTitle = "Chapter 7")
        )
        var createdTitle: String? = null
        var updatedTitle: String? = null
        var updatedNote: String? = null

        composeRule.setContent {
            EpubReaderDialogHost(
                theme = EpubReaderTheme.Dark,
                dialog = dialog.value,
                onDismiss = { dialog.value = null },
                onCreateBookmark = { createdTitle = it },
                onUpdateBookmark = { _, title, note ->
                    updatedTitle = title
                    updatedNote = note
                }
            )
        }

        val titleField = composeRule.onNodeWithTag("epub-reader-bookmark-title-input")
        titleField.performTextClearance()
        composeRule.onNodeWithTag("epub-reader-dialog-confirm").performClick()
        composeRule.runOnIdle { assertEquals(null, createdTitle) }

        titleField.performTextInput("My bookmark")
        composeRule.onNodeWithTag("epub-reader-dialog-confirm").performClick()
        composeRule.runOnIdle { assertEquals("My bookmark", createdTitle) }

        composeRule.runOnIdle { dialog.value = EpubReaderDialogContent.BookmarkEdit(bookmark) }
        composeRule.onNodeWithTag("epub-reader-bookmark-title-input").performTextClearance()
        composeRule.onNodeWithTag("epub-reader-bookmark-title-input").performTextInput("Edited title")
        composeRule.onNodeWithTag("epub-reader-bookmark-note-input").performTextClearance()
        composeRule.onNodeWithTag("epub-reader-bookmark-note-input").performTextInput("Edited note")
        composeRule.onNodeWithTag("epub-reader-dialog-confirm").performClick()
        composeRule.runOnIdle {
            assertEquals("Edited title", updatedTitle)
            assertEquals("Edited note", updatedNote)
        }
    }

    @Test
    fun ttsPrivacyNoticeOffersContinueAndCancelWithoutAutoContinuing() {
        val dialog = mutableStateOf<EpubReaderDialogContent?>(EpubReaderDialogContent.TtsPrivacy)
        var continueCount = 0
        var dismissCount = 0

        composeRule.setContent {
            EpubReaderDialogHost(
                theme = EpubReaderTheme.Light,
                dialog = dialog.value,
                onDismiss = {
                    dismissCount++
                    dialog.value = null
                },
                onTtsContinue = {
                    continueCount++
                    dialog.value = null
                }
            )
        }

        composeRule.onNodeWithText("Text-to-speech privacy").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Lagrange uses the Android text-to-speech engine selected on this device. " +
                "Some voices use a network service and may send the book text they speak to that provider."
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Continue").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle {
            assertEquals(0, continueCount)
            assertEquals(1, dismissCount)
        }
        composeRule.onAllNodesWithText("Text-to-speech privacy").assertCountEquals(0)

        composeRule.runOnIdle { dialog.value = EpubReaderDialogContent.TtsPrivacy }
        composeRule.onNodeWithText("Continue").performClick()
        composeRule.runOnIdle { assertEquals(1, continueCount) }
    }

    @Test
    fun quotePlatformDialogPaletteFollowsSelectedReaderTheme() {
        val themes = listOf(EpubReaderTheme.Light, EpubReaderTheme.Dark, EpubReaderTheme.OledBlack)
        val palettes = themes.map(::epubQuotePlatformDialogPalette)

        themes.zip(palettes).forEach { (theme, palette) ->
            val scheme = theme.readerDialogColorScheme()
            assertEquals(scheme.surface.toArgb(), palette.surface)
            assertEquals(scheme.onSurface.toArgb(), palette.onSurface)
            assertEquals(scheme.primary.toArgb(), palette.primary)
            assertNotEquals("dialog text must remain visible", palette.surface, palette.onSurface)
        }
        assertNotEquals("light and dark surfaces must differ", palettes[0].surface, palettes[1].surface)
        assertNotEquals("dark and OLED surfaces must differ", palettes[1].surface, palettes[2].surface)
    }

    @Test
    fun bookmarkDeleteRequiresConfirmation() {
        val dialog = mutableStateOf<EpubReaderDialogContent?>(
            EpubReaderDialogContent.BookmarkDelete(bookmark)
        )
        var deletedId: String? = null
        var dismissed = false

        composeRule.setContent {
            EpubReaderDialogHost(
                theme = EpubReaderTheme.OledBlack,
                dialog = dialog.value,
                onDismiss = { dismissed = true },
                onConfirmDeleteBookmark = {
                    deletedId = it.id
                    dialog.value = null
                }
            )
        }

        composeRule.onNodeWithText("Delete this bookmark?").assertIsDisplayed()
        composeRule.onNodeWithTag("epub-reader-dialog-confirm").performClick()
        composeRule.runOnIdle {
            assertEquals("bookmark-1", deletedId)
            assertFalse(dismissed)
        }
        assertTrue(composeRule.onAllNodesWithText("Delete this bookmark?").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun listenChoiceDialogFollowsSelectedReaderPaletteAndDispatchesChoices() {
        val theme = mutableStateOf(EpubReaderTheme.Light)
        val dialog = mutableStateOf<EpubReaderDialogContent?>(
            EpubReaderDialogContent.ListenChoices(
                listOf(EpubListenChoice.TTS_FROM_HERE, EpubListenChoice.TTS_KEEP_LISTENING)
            )
        )
        var selectedChoice: EpubListenChoice? = null
        var dismissCount = 0

        composeRule.setContent {
            EpubReaderDialogHost(
                theme = theme.value,
                dialog = dialog.value,
                onDismiss = {
                    dismissCount++
                    dialog.value = null
                },
                onSelectListenChoice = { choice ->
                    selectedChoice = choice
                    dialog.value = null
                }
            )
        }

        composeRule.onNodeWithText("Listen").assertIsDisplayed()
        composeRule.onNodeWithText("Listen from here").assertIsDisplayed()
        composeRule.onNodeWithText("Keep listening").assertIsDisplayed()

        fun assertSurfaceMatchesReaderTheme(readerTheme: EpubReaderTheme) {
            val pixels = composeRule.onNodeWithTag("epub-reader-dialog-surface")
                .captureToImage()
                .toPixelMap()
            val actual = pixels[pixels.width - 12, pixels.height / 2].toArgb()
            val expected = readerTheme.readerDialogColorScheme().surface.toArgb()
            assertEquals(expected, actual)
        }

        assertSurfaceMatchesReaderTheme(EpubReaderTheme.Light)
        theme.value = EpubReaderTheme.Dark
        composeRule.waitForIdle()
        assertSurfaceMatchesReaderTheme(EpubReaderTheme.Dark)
        theme.value = EpubReaderTheme.OledBlack
        composeRule.waitForIdle()
        assertSurfaceMatchesReaderTheme(EpubReaderTheme.OledBlack)

        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.runOnIdle {
            assertEquals(1, dismissCount)
            dialog.value = EpubReaderDialogContent.ListenChoices(
                listOf(EpubListenChoice.TTS_FROM_HERE, EpubListenChoice.TTS_KEEP_LISTENING)
            )
        }
        composeRule.onNodeWithText("Keep listening").performClick()
        composeRule.runOnIdle { assertEquals(EpubListenChoice.TTS_KEEP_LISTENING, selectedChoice) }
    }
}
