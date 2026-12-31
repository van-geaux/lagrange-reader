package com.vangeaux.lagrange

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso.pressBack
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class BookDetailAvailableFilePickerInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun compactSelectorShowsDetailsAndSelectsFromSheet() {
        val selectedFileId = mutableStateOf<String?>("file-1")
        val options = listOf(
            fileOption(
                fileId = "file-1",
                format = "application/epub+zip",
                filename = "primary-book.epub",
                sizeBytes = 12L * 1024L * 1024L,
                role = "primary",
                localPath = "/local/primary-book.epub"
            ),
            fileOption(
                fileId = "file-2",
                format = "audio/m4b",
                filename = "audiobook.m4b",
                sizeBytes = 684L * 1024L * 1024L,
                role = "alternate"
            ),
            fileOption(
                fileId = "file-3",
                format = "application/vnd.comicbook+zip",
                filename = "illustrated-edition.cbz",
                sizeBytes = 240L * 1024L * 1024L,
                role = "alternate"
            )
        )

        composeRule.setContent {
            var sheetVisible by remember { mutableStateOf(false) }
            BookDetailAvailableFileSummary(
                options = options,
                selectedFileId = selectedFileId.value,
                onOpenSheet = { sheetVisible = true }
            )
            if (sheetVisible) {
                BookDetailAvailableFileSheet(
                    options = options,
                    selectedFileId = selectedFileId.value,
                    onFileSelected = { selectedFileId.value = it },
                    onDismissRequest = { sheetVisible = false }
                )
            }
        }

        composeRule.onNodeWithTag("book-detail-available-file")
            .assertIsDisplayed()
            .assertHasClickAction()
        composeRule.onNodeWithTag("book-detail-available-file-format")
            .assertTextContains("EPUB")
        composeRule.onNodeWithTag("book-detail-available-file-name")
            .assertTextContains("primary-book.epub")
        composeRule.onNodeWithTag("book-detail-available-file-metadata")
            .assertTextContains("Primary")
            .assertTextContains("Available offline")

        composeRule.onNodeWithTag("book-detail-available-file").performClick()
        composeRule.onNodeWithTag("book-detail-available-file-sheet").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Selected").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-available-file-group-file:file-1")
            .assertTextContains("primary-book.epub")
        composeRule.onNodeWithTag("book-detail-available-file-group-file:file-3")
            .assertTextContains("illustrated-edition.cbz")
        composeRule.onNodeWithTag("book-detail-available-file-group-file:file-3")
            .performClick()

        assertEquals("file-3", selectedFileId.value)
        composeRule.onNodeWithTag("book-detail-available-file-sheet").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Selected").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-available-file-group-file:file-3")
            .assertTextContains("illustrated-edition.cbz")
        composeRule.onNodeWithTag("book-detail-available-file-name")
            .assertTextContains("illustrated-edition.cbz")
        pressBack()
        composeRule.onNodeWithTag("book-detail-available-file-sheet").assertDoesNotExist()
    }

    @Test
    fun multipartAudioShowsOneGroupedRowWithoutChapterChildren() {
        val selectedFileId = mutableStateOf<String?>("audio-1")
        val options = (1..4).map { chapter ->
            fileOption(
                fileId = "audio-$chapter",
                format = "audio/mpeg",
                filename = "Chapter 0$chapter.mp3",
                sizeBytes = 10L * chapter,
                role = if (chapter == 1) "primary" else "alternate",
                groupingPath = "/books/test/Gone Girl"
            )
        }

        composeRule.setContent {
            var sheetVisible by remember { mutableStateOf(true) }
            if (sheetVisible) {
                BookDetailAvailableFileSheet(
                    options = options,
                    selectedFileId = selectedFileId.value,
                    onFileSelected = { selectedFileId.value = it },
                    onDismissRequest = { sheetVisible = false }
                )
            }
        }

        composeRule.onNodeWithText("MP3 · 4 files").assertIsDisplayed()
        composeRule.onNodeWithText("/books/test/Gone Girl").assertIsDisplayed()
        composeRule.onNodeWithText("Chapter 02.mp3").assertDoesNotExist()
        composeRule.onNodeWithText("Chapter 03.mp3").assertDoesNotExist()
        composeRule.onNodeWithText("Chapter 04.mp3").assertDoesNotExist()
    }

    @Test
    fun singleFileShowsCompactNonInteractiveSummary() {
        val option = fileOption(
            fileId = "file-1",
            format = "application/epub+zip",
            filename = "only-file.epub",
            sizeBytes = 8L * 1024L * 1024L,
            role = "primary"
        )

        composeRule.setContent {
            BookDetailAvailableFileSummary(
                options = listOf(option),
                selectedFileId = option.fileId,
                onOpenSheet = {}
            )
        }

        composeRule.onNodeWithTag("book-detail-available-file")
            .assertIsDisplayed()
            .assertHasNoClickAction()
        composeRule.onNodeWithText("EPUB").assertIsDisplayed()
        composeRule.onNodeWithText("only-file.epub").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-available-file-metadata")
            .assertTextContains("Primary")
        composeRule.onNodeWithContentDescription("Choose available file").assertDoesNotExist()
    }

    @Test
    fun portableFileIsDescribedAsStoredOnTheSdCardWithoutClaimingAvailability() {
        val option = fileOption(
            fileId = "file-1",
            format = "application/epub+zip",
            filename = "portable-book.epub",
            sizeBytes = 8L * 1024L * 1024L,
            role = "primary",
            localPath = "content://documents/tree/card/document/portable-book.epub"
        )

        composeRule.setContent {
            BookDetailAvailableFileSummary(
                options = listOf(option),
                selectedFileId = option.fileId,
                onOpenSheet = {}
            )
        }

        composeRule.onNodeWithTag("book-detail-available-file-metadata")
            .assertTextEquals("8.0 MB · Primary · Downloaded to SD card")
        composeRule.onNodeWithText("Available offline").assertDoesNotExist()
    }

    @Test
    fun localFileDeletePickerStartsFullySelectedAndConfirmsOnlyRemainingFile() {
        val confirmedBooks = mutableStateOf<List<BookSummary>>(emptyList())
        val options = listOf(
            fileOption(
                fileId = "file-1",
                format = "application/epub+zip",
                filename = "book.epub",
                sizeBytes = 12L * 1024L * 1024L,
                role = "primary",
                localPath = "/local/book.epub"
            ),
            fileOption(
                fileId = "file-2",
                format = "audio/m4b",
                filename = "book.m4b",
                sizeBytes = 684L * 1024L * 1024L,
                role = "alternate",
                localPath = "/local/book.m4b"
            )
        )

        composeRule.setContent {
            var visible by remember { mutableStateOf(true) }
            if (visible) {
                BookDetailLocalFileSelectionDialog(
                    options = options,
                    onDismissRequest = { visible = false },
                    onConfirm = {
                        confirmedBooks.value = it
                        visible = false
                    }
                )
            }
        }

        composeRule.onNodeWithTag("book-detail-delete-file-picker")
            .assertIsDisplayed()
        composeRule.onNodeWithText("2 of 2 files selected").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-delete-file-file-1").performClick()
        composeRule.onNodeWithText("1 of 2 files selected").assertIsDisplayed()
        composeRule.onNodeWithTag("book-detail-delete-file-picker-confirm").performClick()

        assertEquals(listOf("file-2"), confirmedBooks.value.map { it.fileId })
        composeRule.onNodeWithTag("book-detail-delete-file-picker").assertDoesNotExist()
    }

    private fun fileOption(
        fileId: String,
        format: String,
        filename: String,
        sizeBytes: Long,
        role: String,
        localPath: String? = null,
        groupingPath: String? = null
    ): BookFileOption = BookFileOption(
        book = BookSummary(
            libraryId = "library",
            id = "book",
            fileId = fileId,
            title = "Test book",
            format = format,
            localPath = localPath
        ),
        filename = filename,
        sizeBytes = sizeBytes,
        role = role,
        groupingPath = groupingPath
    )
}
