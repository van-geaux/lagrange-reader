package com.vangeaux.lagrange.provider.librarysource

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.vangeaux.lagrange.R
import com.vangeaux.lagrange.provider.webdav.WebDavClient
import com.vangeaux.lagrange.provider.webdav.WebDavConnectionFailure
import com.vangeaux.lagrange.provider.webdav.classifyWebDavConnectionFailure
import kotlinx.coroutines.launch
import java.net.URI

/**
 * Standalone editor for adding a local-folder or WebDAV library source.
 *
 * A successful WebDAV probe, or a selected local tree with a completed form, invokes
 * [onSourceAdded]. The caller owns source and credential persistence.
 */
@Composable
internal fun LibrarySourceAddMenu(
    onSourceAdded: (source: LibrarySource, username: String?, password: String?) -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    webDavClient: WebDavClient? = null,
    initialKind: LibrarySourceKind = LibrarySourceKind.LOCAL_FOLDER
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accessError = stringResource(R.string.library_source_error_access)
    val nameError = stringResource(R.string.library_source_error_name)
    val organizationError = stringResource(R.string.library_source_error_organization)
    val chooseFolderError = stringResource(R.string.library_source_error_choose_folder)
    val webDavUrlError = stringResource(R.string.library_source_error_webdav_url)
    val credentialsError = stringResource(R.string.library_source_error_credentials)
    val httpsCredentialsError = stringResource(R.string.library_source_error_https_credentials)
    val client = webDavClient ?: remember { WebDavClient() }

    var kind by rememberSaveable(initialKind) { mutableStateOf(initialKind) }
    var name by rememberSaveable { mutableStateOf("") }
    var root by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var organization by rememberSaveable { mutableStateOf<FolderOrganization?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val persisted = runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        if (persisted.isFailure) {
            error = accessError
        } else {
            root = uri.toString()
            error = null
        }
    }

    fun validateForm(): String? {
        if (name.isBlank()) return nameError
        if (organization == null) return organizationError
        if (kind == LibrarySourceKind.LOCAL_FOLDER) {
            if (!root.startsWith("content://")) return chooseFolderError
        } else {
            if (!isValidWebDavRoot(root)) return webDavUrlError
            if (username.isNotBlank() != password.isNotBlank()) {
                return credentialsError
            }
            if (requiresHttpsForWebDavCredentials(root.trim(), username, password)) {
                return httpsCredentialsError
            }
        }
        return null
    }

    fun localSource(): LibrarySource = LibrarySource(
        id = newLibrarySourceId(),
        name = name.trim(),
        kind = LibrarySourceKind.LOCAL_FOLDER,
        root = root,
        organization = organization!!
    )

    Surface(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = kind == LibrarySourceKind.LOCAL_FOLDER,
                    onClick = {
                        kind = LibrarySourceKind.LOCAL_FOLDER
                        error = null
                    },
                    label = { Text(stringResource(R.string.library_source_local_folder)) }
                )
                FilterChip(
                    selected = kind == LibrarySourceKind.WEBDAV,
                    onClick = {
                        kind = LibrarySourceKind.WEBDAV
                        error = null
                    },
                    label = { Text(stringResource(R.string.library_source_webdav)) }
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.library_source_name)) },
                singleLine = true,
                enabled = !isTesting
            )

            if (kind == LibrarySourceKind.LOCAL_FOLDER) {
                OutlinedButton(
                    onClick = {
                        error = null
                        folderPicker.launch(null)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isTesting
                ) {
                    Text(
                        stringResource(
                            if (root.isBlank()) R.string.library_source_choose_local_folder
                            else R.string.library_source_change_local_folder
                        )
                    )
                }
                if (root.isNotBlank()) {
                    Text(stringResource(R.string.library_source_folder_selected), style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
            } else {
                OutlinedTextField(
                    value = root,
                    onValueChange = { root = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.library_source_webdav_root)) },
                    placeholder = { Text(stringResource(R.string.library_source_webdav_root_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    enabled = !isTesting
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.library_source_username_optional)) },
                    singleLine = true,
                    enabled = !isTesting
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.library_source_password_optional)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    enabled = !isTesting
                )
            }

            Text(stringResource(R.string.library_source_folder_organization))
            OrganizationOption(
                organization = FolderOrganization.SERIES_AS_FOLDERS,
                selected = organization == FolderOrganization.SERIES_AS_FOLDERS,
                enabled = !isTesting,
                onSelected = { organization = it; error = null }
            )
            OrganizationOption(
                organization = FolderOrganization.BOOK_AS_FOLDER,
                selected = organization == FolderOrganization.BOOK_AS_FOLDER,
                enabled = !isTesting,
                onSelected = { organization = it; error = null }
            )

            error?.let { message ->
                Text(message, color = androidx.compose.material3.MaterialTheme.colorScheme.error)
            }

            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                onDismiss?.let { dismiss ->
                    TextButton(onClick = dismiss, enabled = !isTesting) {
                        Text(stringResource(R.string.library_source_cancel))
                    }
                }
                Button(
                    onClick = {
                        val validationError = validateForm()
                        if (validationError != null) {
                            error = validationError
                            return@Button
                        }
                        if (kind == LibrarySourceKind.LOCAL_FOLDER) {
                            onSourceAdded(localSource(), null, null)
                            return@Button
                        }

                        val source = LibrarySource(
                            id = newLibrarySourceId(),
                            name = name.trim(),
                            kind = LibrarySourceKind.WEBDAV,
                            root = root.trim(),
                            organization = organization!!
                        )
                        val authorization = librarySourceBasicAuthorization(username, password)
                            ?.takeIf { isSecureWebDavRoot(source.root) }
                        isTesting = true
                        error = null
                        scope.launch {
                            val result = runCatching { client.list(source.root, authorization, source.root) }
                            isTesting = false
                            result.exceptionOrNull()?.let {
                                error = webDavConnectionFailureMessage(context, it)
                            } ?: onSourceAdded(
                                source,
                                username.trim().takeIf(String::isNotEmpty),
                                password.takeIf(String::isNotEmpty)
                            )
                        }
                    },
                    enabled = !isTesting
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(strokeWidth = 2.dp)
                    } else {
                        Text(
                            stringResource(
                                if (kind == LibrarySourceKind.WEBDAV) R.string.library_source_test_and_add
                                else R.string.library_source_add
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrganizationOption(
    organization: FolderOrganization,
    selected: Boolean,
    enabled: Boolean,
    onSelected: (FolderOrganization) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = { onSelected(organization) },
            enabled = enabled
        )
        Text(
            text = when (organization) {
                FolderOrganization.SERIES_AS_FOLDERS -> stringResource(R.string.library_source_series_folders)
                FolderOrganization.BOOK_AS_FOLDER -> stringResource(R.string.library_source_book_folder)
            }
        )
    }
}

internal fun webDavConnectionFailureMessage(context: Context, error: Throwable): String =
    when (val failure = classifyWebDavConnectionFailure(error)) {
        is WebDavConnectionFailure.AccessDenied -> context.getString(
            R.string.library_source_error_webdav_access_denied,
            failure.statusCode
        )
        is WebDavConnectionFailure.Redirect -> context.getString(
            R.string.library_source_error_webdav_redirect,
            failure.statusCode
        )
        WebDavConnectionFailure.NotWebDav -> context.getString(R.string.library_source_error_not_webdav)
        is WebDavConnectionFailure.HttpStatus -> context.getString(
            R.string.library_source_error_webdav_http_status,
            failure.statusCode
        )
        WebDavConnectionFailure.InvalidResponse -> context.getString(R.string.library_source_error_webdav_invalid_response)
        WebDavConnectionFailure.UnsafeParser -> context.getString(R.string.library_source_error_webdav_parser)
        WebDavConnectionFailure.Unreachable -> context.getString(R.string.library_source_error_connection)
    }

internal fun isValidWebDavRoot(value: String): Boolean = runCatching {
    val uri = URI(value.trim())
    val pathSegments = uri.path.orEmpty().split('/')
    (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
        !uri.host.isNullOrBlank() &&
        uri.userInfo == null &&
        uri.query == null &&
        uri.fragment == null &&
        pathSegments.none { it == "." || it == ".." }
}.getOrDefault(false)
