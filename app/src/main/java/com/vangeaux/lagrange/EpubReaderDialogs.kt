package com.vangeaux.lagrange

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal sealed interface EpubReaderDialogContent {
    data class BookmarkList(
        val bookmarks: List<EpubBookmark>,
        val supportsEditing: Boolean
    ) : EpubReaderDialogContent

    data class BookmarkActions(
        val bookmark: EpubBookmark,
        val supportsEditing: Boolean
    ) : EpubReaderDialogContent

    data class BookmarkCreate(val initialTitle: String) : EpubReaderDialogContent

    data class BookmarkEdit(val bookmark: EpubBookmark) : EpubReaderDialogContent

    data class BookmarkDelete(val bookmark: EpubBookmark) : EpubReaderDialogContent

    data class ListenChoices(val choices: List<EpubListenChoice>) : EpubReaderDialogContent

    data object TtsPrivacy : EpubReaderDialogContent
}

internal data class EpubQuotePlatformDialogPalette(
    val surface: Int,
    val onSurface: Int,
    val primary: Int
)

internal fun epubQuotePlatformDialogPalette(theme: EpubReaderTheme): EpubQuotePlatformDialogPalette =
    theme.readerDialogColorScheme().let { scheme ->
        EpubQuotePlatformDialogPalette(
            surface = scheme.surface.toArgb(),
            onSurface = scheme.onSurface.toArgb(),
            primary = scheme.primary.toArgb()
        )
    }

@Composable
internal fun EpubReaderDialogHost(
    theme: EpubReaderTheme,
    dialog: EpubReaderDialogContent?,
    onDismiss: () -> Unit,
    onAddBookmark: () -> Unit = {},
    onSelectBookmark: (EpubBookmark) -> Unit = {},
    onOpenBookmark: (EpubBookmark) -> Unit = {},
    onEditBookmark: (EpubBookmark) -> Unit = {},
    onDeleteBookmark: (EpubBookmark) -> Unit = {},
    onCreateBookmark: (String) -> Unit = {},
    onUpdateBookmark: (EpubBookmark, String, String?) -> Unit = { _, _, _ -> },
    onConfirmDeleteBookmark: (EpubBookmark) -> Unit = {},
    onTtsContinue: () -> Unit = {},
    onSelectListenChoice: (EpubListenChoice) -> Unit = {}
) {
    EpubReaderMaterialTheme(theme) {
        val typography = MaterialTheme.typography
        val shapes = MaterialTheme.shapes
        val colorScheme = remember(theme) { theme.readerDialogColorScheme() }
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = shapes
        ) {
            if (dialog != null) {
                Dialog(
                    onDismissRequest = onDismiss,
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    when (dialog) {
                        is EpubReaderDialogContent.BookmarkList -> BookmarkListDialog(
                            content = dialog,
                            onDismiss = onDismiss,
                            onAddBookmark = onAddBookmark,
                            onSelectBookmark = onSelectBookmark
                        )

                        is EpubReaderDialogContent.BookmarkActions -> BookmarkActionsDialog(
                            content = dialog,
                            onDismiss = onDismiss,
                            onOpenBookmark = onOpenBookmark,
                            onEditBookmark = onEditBookmark,
                            onDeleteBookmark = onDeleteBookmark
                        )

                        is EpubReaderDialogContent.BookmarkCreate -> BookmarkCreateDialog(
                            content = dialog,
                            onDismiss = onDismiss,
                            onCreateBookmark = onCreateBookmark
                        )

                        is EpubReaderDialogContent.BookmarkEdit -> BookmarkEditDialog(
                            content = dialog,
                            onDismiss = onDismiss,
                            onUpdateBookmark = onUpdateBookmark
                        )

                        is EpubReaderDialogContent.BookmarkDelete -> BookmarkDeleteDialog(
                            content = dialog,
                            onDismiss = onDismiss,
                            onConfirmDelete = onConfirmDeleteBookmark
                        )

                        is EpubReaderDialogContent.ListenChoices -> ListenChoicesDialog(
                            content = dialog,
                            onDismiss = onDismiss,
                            onSelectListenChoice = onSelectListenChoice
                        )

                        EpubReaderDialogContent.TtsPrivacy -> TtsPrivacyDialog(
                            onDismiss = onDismiss,
                            onContinue = onTtsContinue
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ListenChoicesDialog(
    content: EpubReaderDialogContent.ListenChoices,
    onDismiss: () -> Unit,
    onSelectListenChoice: (EpubListenChoice) -> Unit
) {
    ReaderDialogFrame(title = stringResource(R.string.epub_listen_title)) {
        content.choices.forEachIndexed { index, choice ->
            ReaderActionButton(
                modifier = Modifier.testTag("epub-reader-listen-choice-$index"),
                label = stringResource(epubListenChoiceLabelResource(choice)),
                onClick = { onSelectListenChoice(choice) }
            )
        }
        TextButton(
            modifier = Modifier
                .align(Alignment.End)
                .testTag("epub-reader-dialog-cancel"),
            onClick = onDismiss
        ) {
            Text(stringResource(R.string.common_cancel))
        }
    }
}

private fun epubListenChoiceLabelResource(choice: EpubListenChoice): Int = when (choice) {
    EpubListenChoice.PUBLISHER_NARRATION -> R.string.epub_listen_publisher_narration
    EpubListenChoice.TTS_FROM_HERE -> R.string.epub_listen_from_here
    EpubListenChoice.TTS_KEEP_LISTENING -> R.string.epub_listen_keep_listening
}

@Composable
private fun BookmarkListDialog(
    content: EpubReaderDialogContent.BookmarkList,
    onDismiss: () -> Unit,
    onAddBookmark: () -> Unit,
    onSelectBookmark: (EpubBookmark) -> Unit
) {
    ReaderDialogFrame(title = stringResource(R.string.epub_bookmarks_title)) {
        if (content.bookmarks.isEmpty()) {
            Text(
                text = stringResource(R.string.epub_bookmarks_empty),
                style = MaterialTheme.typography.bodyLarge
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(content.bookmarks, key = { _, bookmark -> bookmark.id }) { index, bookmark ->
                    TextButton(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("epub-reader-bookmark-row-$index"),
                        onClick = { onSelectBookmark(bookmark) }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = bookmark.title,
                                modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            bookmark.note?.takeIf(String::isNotBlank)?.let { note ->
                                Text(
                                    text = note,
                                    modifier = Modifier.fillMaxWidth(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (index < content.bookmarks.lastIndex) HorizontalDivider()
                }
            }
        }
        Button(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("epub-reader-dialog-confirm"),
            onClick = onAddBookmark
        ) {
            Text(stringResource(R.string.epub_bookmarks_add_current))
        }
        TextButton(
            modifier = Modifier.align(Alignment.End),
            onClick = onDismiss
        ) {
            Text(stringResource(R.string.common_cancel))
        }
    }
}

@Composable
private fun BookmarkActionsDialog(
    content: EpubReaderDialogContent.BookmarkActions,
    onDismiss: () -> Unit,
    onOpenBookmark: (EpubBookmark) -> Unit,
    onEditBookmark: (EpubBookmark) -> Unit,
    onDeleteBookmark: (EpubBookmark) -> Unit
) {
    ReaderDialogFrame(title = content.bookmark.title) {
        ReaderActionButton(
            label = stringResource(R.string.epub_bookmarks_open),
            onClick = { onOpenBookmark(content.bookmark) }
        )
        if (content.supportsEditing) {
            ReaderActionButton(
                label = stringResource(R.string.epub_bookmarks_edit),
                onClick = { onEditBookmark(content.bookmark) }
            )
        }
        ReaderActionButton(
            label = stringResource(R.string.epub_bookmarks_delete),
            onClick = { onDeleteBookmark(content.bookmark) }
        )
        TextButton(
            modifier = Modifier.align(Alignment.End),
            onClick = onDismiss
        ) {
            Text(stringResource(R.string.common_cancel))
        }
    }
}

@Composable
private fun BookmarkCreateDialog(
    content: EpubReaderDialogContent.BookmarkCreate,
    onDismiss: () -> Unit,
    onCreateBookmark: (String) -> Unit
) {
    var title by remember(content) { mutableStateOf(content.initialTitle) }
    var titleError by remember(content) { mutableStateOf(false) }
    ReaderDialogFrame(
        title = stringResource(R.string.epub_bookmarks_add_current),
        scrollContent = true
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { value ->
                if (value.length <= 500) title = value
                titleError = false
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("epub-reader-bookmark-title-input"),
            label = { Text(stringResource(R.string.epub_bookmarks_title_hint)) },
            singleLine = true,
            isError = titleError,
            supportingText = if (titleError) {
                { Text(stringResource(R.string.epub_bookmarks_title_hint)) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
            Button(
                modifier = Modifier.testTag("epub-reader-dialog-confirm"),
                onClick = {
                    val normalizedTitle = title.trim()
                    if (normalizedTitle.isBlank()) {
                        titleError = true
                    } else {
                        onCreateBookmark(normalizedTitle)
                    }
                }
            ) {
                Text(stringResource(R.string.epub_note_save))
            }
        }
    }
}

@Composable
private fun BookmarkEditDialog(
    content: EpubReaderDialogContent.BookmarkEdit,
    onDismiss: () -> Unit,
    onUpdateBookmark: (EpubBookmark, String, String?) -> Unit
) {
    var title by remember(content) { mutableStateOf(content.bookmark.title) }
    var note by remember(content) { mutableStateOf(content.bookmark.note.orEmpty()) }
    var titleError by remember(content) { mutableStateOf(false) }
    ReaderDialogFrame(
        title = stringResource(R.string.epub_bookmarks_edit),
        scrollContent = true
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { value ->
                if (value.length <= 500) title = value
                titleError = false
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("epub-reader-bookmark-title-input"),
            label = { Text(stringResource(R.string.epub_bookmarks_title_hint)) },
            singleLine = true,
            isError = titleError,
            supportingText = if (titleError) {
                { Text(stringResource(R.string.epub_bookmarks_title_hint)) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next
            )
        )
        OutlinedTextField(
            value = note,
            onValueChange = { value -> if (value.length <= 4000) note = value },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("epub-reader-bookmark-note-input"),
            label = { Text(stringResource(R.string.epub_bookmarks_note_hint)) },
            minLines = 2,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
            Button(
                modifier = Modifier.testTag("epub-reader-dialog-confirm"),
                onClick = {
                    val normalizedTitle = title.trim()
                    if (normalizedTitle.isBlank()) {
                        titleError = true
                    } else {
                        onUpdateBookmark(
                            content.bookmark,
                            normalizedTitle,
                            note.trim().takeIf(String::isNotEmpty)
                        )
                    }
                }
            ) {
                Text(stringResource(R.string.epub_note_save))
            }
        }
    }
}

@Composable
private fun BookmarkDeleteDialog(
    content: EpubReaderDialogContent.BookmarkDelete,
    onDismiss: () -> Unit,
    onConfirmDelete: (EpubBookmark) -> Unit
) {
    ReaderDialogFrame(title = stringResource(R.string.epub_bookmarks_delete)) {
        Text(
            text = stringResource(R.string.epub_bookmarks_delete_confirm),
            style = MaterialTheme.typography.bodyLarge
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
            Button(
                modifier = Modifier.testTag("epub-reader-dialog-confirm"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                onClick = { onConfirmDelete(content.bookmark) }
            ) {
                Text(stringResource(R.string.epub_bookmarks_delete))
            }
        }
    }
}

@Composable
private fun TtsPrivacyDialog(
    onDismiss: () -> Unit,
    onContinue: () -> Unit
) {
    ReaderDialogFrame(title = stringResource(R.string.tts_privacy_title)) {
        Text(
            text = stringResource(R.string.tts_privacy_message),
            style = MaterialTheme.typography.bodyLarge
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
            Button(
                modifier = Modifier.testTag("epub-reader-dialog-confirm"),
                onClick = onContinue
            ) {
                Text(stringResource(R.string.common_continue))
            }
        }
    }
}

@Composable
private fun ReaderActionButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    TextButton(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Text(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

@Composable
private fun ReaderDialogFrame(
    title: String,
    scrollContent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .widthIn(max = 480.dp)
            .heightIn(max = 560.dp)
            .testTag("epub-reader-dialog-surface"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
        border = if (LocalEpubReaderOledOutlines.current) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        } else {
            null
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (scrollContent) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            }
        }
    }
}
