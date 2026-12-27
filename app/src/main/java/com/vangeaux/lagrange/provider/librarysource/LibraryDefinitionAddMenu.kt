package com.vangeaux.lagrange.provider.librarysource

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vangeaux.lagrange.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun LibraryDefinitionAddMenu(
    roots: List<LibrarySource>,
    onCreated: (LibraryDefinition) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val credentials = remember(context) { LibrarySourceCredentialsStore(context) }
    val firstRoot = roots.firstOrNull()
    var selectedRootId by rememberSaveable(roots) { mutableStateOf(firstRoot?.id.orEmpty()) }
    val selectedRoot = roots.firstOrNull { it.id == selectedRootId } ?: firstRoot
    var path by rememberSaveable(selectedRootId) { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var organization by rememberSaveable { mutableStateOf(LibraryOrganization.FILE_AS_BOOK) }
    var useEntireRoot by rememberSaveable(selectedRootId) { mutableStateOf(false) }
    var entries by remember(selectedRootId, path) { mutableStateOf<List<LibraryStorageEntry>?>(null) }
    var error by remember(selectedRootId, path) { mutableStateOf<String?>(null) }
    val storage = remember(context, selectedRootId) {
        LibrarySourceStorageAccess(context, credentials::authorization)
    }

    val pathUnavailableMessage = stringResource(R.string.library_source_error_path_unavailable)
    LaunchedEffect(selectedRoot?.id, path) {
        val source = selectedRoot ?: return@LaunchedEffect
        entries = null
        error = null
        runCatching { withContext(Dispatchers.IO) { storage.list(source, path) } }
            .onSuccess { entries = it }
            .onFailure { error = it.message ?: pathUnavailableMessage }
    }

    Surface(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (roots.isEmpty()) {
                Text(stringResource(R.string.library_source_no_roots))
            } else {
                androidx.compose.material3.OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.library_source_library_name)) },
                    singleLine = true
                )
                OrganizationChoice(
                    selected = useEntireRoot,
                    title = stringResource(R.string.library_source_use_entire_root),
                    detail = stringResource(R.string.library_source_use_entire_root_detail),
                    onClick = {
                        useEntireRoot = true
                        path = ""
                    }
                )
                OrganizationChoice(
                    selected = !useEntireRoot,
                    title = stringResource(R.string.library_source_choose_subfolder),
                    detail = stringResource(R.string.library_source_choose_subfolder_detail),
                    onClick = { useEntireRoot = false }
                )
                Text(stringResource(R.string.library_source_library_path, if (useEntireRoot) "/" else path.ifBlank { "/" }))
                if (!useEntireRoot) {
                    Text(stringResource(R.string.library_source_path_hint))
                    if (path.isNotBlank()) {
                        TextButton(onClick = { path = path.substringBeforeLast('/', "") }) {
                            Text(stringResource(R.string.library_source_path_up))
                        }
                    }
                    if (entries == null && error == null) {
                        CircularProgressIndicator()
                    } else if (error != null) {
                        Text(error!!)
                    } else {
                        Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                            entries.orEmpty().filter(LibraryStorageEntry::isDirectory).forEach { folder ->
                                Text(
                                    text = stringResource(R.string.library_source_folder_entry, folder.name),
                                    modifier = Modifier.fillMaxWidth().clickable { path = folder.relativePath }.padding(10.dp)
                                )
                            }
                        }
                    }
                }
                HorizontalDivider()
                Text(stringResource(R.string.library_source_library_organization))
                OrganizationChoice(
                    selected = organization == LibraryOrganization.FILE_AS_BOOK,
                    title = stringResource(R.string.library_source_file_as_book),
                    detail = stringResource(R.string.library_source_file_as_book_detail),
                    onClick = { organization = LibraryOrganization.FILE_AS_BOOK }
                )
                OrganizationChoice(
                    selected = organization == LibraryOrganization.FOLDER_AS_BOOK,
                    title = stringResource(R.string.library_source_folder_as_book),
                    detail = stringResource(R.string.library_source_folder_as_book_detail),
                    onClick = { organization = LibraryOrganization.FOLDER_AS_BOOK }
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_source_cancel)) }
                Button(
                    enabled = selectedRoot != null && name.isNotBlank() && (useEntireRoot || path.isNotBlank()) && entries != null && error == null,
                    onClick = {
                        val source = selectedRoot ?: return@Button
                        val cleanName = name.trim()
                        if (cleanName.isEmpty()) return@Button
                        onCreated(
                            LibraryDefinition(
                                id = newLibraryDefinitionId(),
                                rootId = source.id,
                                name = cleanName,
                                relativePath = libraryDefinitionPath(useEntireRoot, path),
                                organization = organization
                            )
                        )
                    }
                ) { Text(stringResource(R.string.library_source_create_library)) }
            }
        }
    }
}

@Composable
private fun OrganizationChoice(selected: Boolean, title: String, detail: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column {
            Text(title)
            Text(detail, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        }
    }
}
