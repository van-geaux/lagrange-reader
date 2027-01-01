package com.vangeaux.lagrange

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.autofill.AutofillNode
import androidx.compose.ui.autofill.AutofillType
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalAutofill
import androidx.compose.ui.platform.LocalAutofillTree
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.vangeaux.lagrange.provider.librarysource.LibrarySource
import com.vangeaux.lagrange.provider.librarysource.LibrarySourceAddMenu
import com.vangeaux.lagrange.provider.librarysource.LibrarySourceKind
import com.vangeaux.lagrange.provider.librarysource.PROVIDER_LIBRARY_SOURCE
import com.vangeaux.lagrange.provider.librarysource.PROVIDER_WEBDAV

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServerSetupScreen(
    initialServerUrl: String,
    initialServerName: String,
    initialProviderId: String,
    configuredServerProfiles: List<ServerProfile>,
    message: String?,
    onSwitchServer: (String) -> Unit,
    onContinue: (String, String, String, String?) -> Unit,
    onAddLibrarySource: (LibrarySource, String?, String?) -> Unit,
    onCancel: (() -> Unit)? = null,
    onRemoveServer: ((String) -> Unit)? = null,
    returnProfileId: String? = null,
    editingProfileId: String? = null,
    onEditServer: ((String) -> Unit)? = null
) {
    var server by remember(initialServerUrl, editingProfileId) { mutableStateOf(initialServerUrl) }
    var serverName by remember(initialServerUrl, initialServerName, editingProfileId) { mutableStateOf(initialServerName) }
    var providerId by remember(initialServerUrl, initialProviderId, editingProfileId) { mutableStateOf(initialProviderId) }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    var providerMenuExpanded by remember { mutableStateOf(false) }
    var profilePendingRemoval by remember { mutableStateOf<ServerProfile?>(null) }
    var removedProfileIds by remember { mutableStateOf(emptySet<String>()) }
    val activeCancel = onCancel?.takeUnless { returnProfileId in removedProfileIds }
    var sourceEditorKind by rememberSaveable(initialServerUrl, initialProviderId) {
        mutableStateOf<LibrarySourceKind?>(null)
    }
    sourceEditorKind?.let { kind ->
        val editorModifier = if (kind == LibrarySourceKind.WEBDAV) {
            Modifier.fillMaxSize().statusBarsPadding().padding(top = 16.dp)
        } else {
            Modifier.fillMaxSize()
        }
        LibrarySourceAddMenu(
            onSourceAdded = { source, username, password ->
                onAddLibrarySource(source, username, password)
                sourceEditorKind = null
            },
            modifier = editorModifier,
            onDismiss = { sourceEditorKind = null },
            initialKind = kind
        )
        return
    }
    val serverDescription = if (providerId.isNotBlank()) {
        stringResource(R.string.setup_your_provider_server, serverProviderDisplayName(providerId))
    } else {
        stringResource(R.string.setup_your_server)
    }
    val providerButtonLabel = providerId.takeIf { it.isNotBlank() }
        ?.let(::serverProviderDisplayName)
        ?: stringResource(R.string.setup_select_connection_type)
    val serverUrlDescription = stringResource(
        R.string.setup_server_url_description,
        serverProviderDisplayName(providerId)
    )
    val submit = {
        if (providerId.isBlank()) {
            errorRes = R.string.setup_select_connection_type_error
        } else {
            val normalized = if (providerId == PROVIDER_OPDS) {
                normalizeOpdsFeedUrl(server)
            } else {
                normalizeServerUrl(server)
            }
            if (normalized == null) {
                errorRes = R.string.setup_invalid_server_url
            } else {
                onContinue(normalized, serverName.trim(), providerId, editingProfileId)
            }
        }
    }
    BackHandler(enabled = activeCancel != null) { activeCancel?.invoke() }

    Scaffold(
        topBar = {
            BookOrbitTopBar(
                title = stringResource(
                    if (editingProfileId == null) R.string.setup_title_connect else R.string.setup_edit_server_title
                )
            ) {
                activeCancel?.let { cancel ->
                    TextButton(onClick = cancel) {
                        Text(stringResource(R.string.common_cancel))
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 32.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    stringResource(R.string.setup_intro, serverDescription),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge
                )
                if (!message.isNullOrBlank()) {
                    OrbitMessage(message, tone = OrbitMessageTone.ERROR)
                }
                Text(stringResource(R.string.setup_connection_type_title), style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    onClick = { providerMenuExpanded = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                ) {
                    Text(
                        providerButtonLabel,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text("⌄", style = MaterialTheme.typography.titleMedium)
                }
                if (providerMenuExpanded) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ModalBottomSheet(
                        onDismissRequest = { providerMenuExpanded = false },
                        sheetState = sheetState,
                        modifier = Modifier.testTag("connection-type-options-sheet"),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            val optionsMaxHeight = maxHeight * 0.72f
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth(0.84f)
                                    .widthIn(max = 480.dp)
                                    .padding(bottom = 24.dp)
                            ) {
                                Text(
                                    stringResource(R.string.setup_choose_connection_type),
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(bottom = 12.dp)
                                )
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = optionsMaxHeight)
                                        .testTag("connection-type-options-list"),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(
                                        listOf(
                                            PROVIDER_BOOKORBIT, PROVIDER_KOMGA, PROVIDER_KAVITA,
                                            PROVIDER_GRIMMORY, PROVIDER_AUDIOBOOKSHELF, PROVIDER_OPDS,
                                            PROVIDER_LIBRARY_SOURCE, PROVIDER_WEBDAV
                                        ),
                                        key = { it }
                                    ) { option ->
                                        val selected = option == providerId
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("server-setup-provider-option-$option")
                                                .clickable {
                                                    if (option == PROVIDER_LIBRARY_SOURCE || option == PROVIDER_WEBDAV) {
                                                        sourceEditorKind = if (option == PROVIDER_WEBDAV) {
                                                            LibrarySourceKind.WEBDAV
                                                        } else {
                                                            LibrarySourceKind.LOCAL_FOLDER
                                                        }
                                                    } else {
                                                        providerId = option
                                                    }
                                                    providerMenuExpanded = false
                                                    errorRes = null
                                                },
                                            shape = MaterialTheme.shapes.medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                            }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    serverProviderDisplayName(option),
                                                    modifier = Modifier.weight(1f),
                                                    style = MaterialTheme.typography.titleMedium
                                                )
                                                if (option == PROVIDER_OPDS ||
                                                    option == PROVIDER_LIBRARY_SOURCE ||
                                                    option == PROVIDER_WEBDAV
                                                ) {
                                                    Surface(
                                                        shape = MaterialTheme.shapes.small,
                                                        color = MaterialTheme.colorScheme.surface
                                                    ) {
                                                        Text(
                                                            stringResource(R.string.setup_local_only_progress),
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                if (selected) {
                                                    Text(
                                                        "✓",
                                                        color = MaterialTheme.colorScheme.primary,
                                                        style = MaterialTheme.typography.titleMedium
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (providerId.isBlank() && errorRes == R.string.setup_select_connection_type_error) {
                    Text(
                        text = stringResource(R.string.setup_select_connection_type_error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                OutlinedTextField(
                    value = server,
                    onValueChange = {
                        server = it
                        errorRes = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = serverUrlDescription },
                    label = { Text(stringResource(R.string.setup_server_url_label)) },
                    placeholder = { Text(stringResource(R.string.setup_server_url_placeholder)) },
                    supportingText = if (errorRes == R.string.setup_invalid_server_url) {
                        { Text(stringResource(R.string.setup_invalid_server_url)) }
                    } else null,
                    isError = errorRes == R.string.setup_invalid_server_url,
                    singleLine = true
                )
                if (providerId == PROVIDER_OPDS) {
                    Text(
                        stringResource(R.string.setup_opds_feed_url_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                OutlinedTextField(
                    value = serverName,
                    onValueChange = {
                        serverName = it
                        errorRes = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.setup_server_name_label)) },
                    placeholder = { Text(stringResource(R.string.setup_server_name_placeholder)) },
                    singleLine = true
                )
                Button(
                    onClick = submit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    Text(
                        stringResource(
                            if (editingProfileId == null) R.string.common_continue else R.string.setup_save_server_changes
                        )
                    )
                }
                if (server.isNotBlank() && !message.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = submit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                    ) {
                        Text(stringResource(R.string.common_retry))
                    }
                }
                val visibleProfiles = configuredServerProfiles.filterNot { it.id in removedProfileIds }
                if (visibleProfiles.isNotEmpty()) {
                    Text(stringResource(R.string.setup_configured_servers), style = MaterialTheme.typography.titleMedium)
                    visibleProfiles.forEach { profile ->
                        val isCurrent = profile.id == returnProfileId ||
                            serverUrlsMatch(profile.serverUrl, initialServerUrl)
                        ConfiguredServerCard(
                            profile = profile,
                            isCurrent = isCurrent,
                            onClick = { onSwitchServer(profile.id) },
                            onRemove = onRemoveServer?.let { { profilePendingRemoval = profile } },
                            onEdit = onEditServer
                                ?.takeIf {
                                    profile.providerId != PROVIDER_LIBRARY_SOURCE &&
                                        profile.providerId != PROVIDER_WEBDAV
                                }
                                ?.let { edit -> { edit(profile.id) } }
                        )
                    }
                }
            }
        }
    }
    profilePendingRemoval?.let { profile ->
        AlertDialog(
            onDismissRequest = { profilePendingRemoval = null },
            title = { Text(stringResource(R.string.setup_remove_server_title)) },
            text = { Text(stringResource(R.string.setup_remove_server_message, profile.displayName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        profilePendingRemoval = null
                        onRemoveServer?.invoke(profile.id)
                        removedProfileIds = removedProfileIds + profile.id
                    }
                ) {
                    Text(stringResource(R.string.setup_remove))
                }
            },
            dismissButton = {
                TextButton(onClick = { profilePendingRemoval = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ConfiguredServerCard(
    profile: ServerProfile,
    isCurrent: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null
) {
    val removeDescription = stringResource(
        R.string.setup_remove_server_content_description,
        profile.displayName
    )
    val editDescription = stringResource(
        R.string.setup_edit_server_content_description,
        profile.displayName
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .clickable(enabled = enabled, onClick = onClick),
            shape = MaterialTheme.shapes.medium,
            color = if (isCurrent) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            tonalElevation = 1.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        profile.displayName,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                    ) {
                        Text(
                            serverProviderBadgeLabel(profile.providerId),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                Text(
                    profile.serverUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee(iterations = Int.MAX_VALUE),
                    maxLines = 1,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!isCurrent) {
            onEdit?.let { edit ->
                IconButton(
                    onClick = edit,
                    modifier = Modifier.semantics { contentDescription = editDescription }
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                }
            }
            onRemove?.let { remove ->
                IconButton(
                    onClick = remove,
                    enabled = enabled && canRemoveConfiguredServerProfile(isCurrent),
                    modifier = Modifier.semantics {
                        contentDescription = removeDescription
                    }
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
internal fun LoginScreen(
    serverUrl: String,
    providerId: String,
    serverHostedSignInAvailable: Boolean,
    oidcSignInAvailable: Boolean = false,
    configuredServerProfiles: List<ServerProfile>,
    message: String?,
    isSubmitting: Boolean,
    savedUsername: String? = null,
    savedPassword: String? = null,
    rememberCredentials: Boolean = false,
    onRememberCredentialsChange: (Boolean) -> Unit = {},
    onSwitchServer: (String) -> Unit,
    onNewServer: () -> Unit,
    onSubmit: (String, String, Boolean) -> Unit,
    onOpenOidcSignIn: () -> Unit,
    onOpenServerSignIn: () -> Unit,
    offlineLibraryAvailable: Boolean = false,
    serverLossFriendlyMode: Boolean = false,
    onServerLossFriendlyModeChange: (Boolean) -> Unit = {},
    onOpenOfflineLibrary: () -> Unit = {}
) {
    var username by remember(serverUrl, savedUsername) {
        mutableStateOf(savedUsername.orEmpty())
    }
    var password by remember(serverUrl, savedPassword) {
        mutableStateOf(savedPassword.orEmpty())
    }
    var passwordVisible by remember(serverUrl, providerId) { mutableStateOf(false) }
    var rememberPassword by remember(serverUrl, savedUsername, rememberCredentials) {
        mutableStateOf(rememberCredentials)
    }
    var validationMessageRes by remember(serverUrl) { mutableStateOf<Int?>(null) }
    var showServerPicker by rememberSaveable(serverUrl) { mutableStateOf(false) }
    val submit = {
        when {
            username.isBlank() -> validationMessageRes = R.string.login_enter_username
            password.isBlank() -> validationMessageRes = R.string.login_enter_password
            else -> {
                validationMessageRes = null
                onSubmit(username.trim(), password, rememberPassword)
            }
        }
    }
    val usernameDescription = stringResource(
        R.string.login_username_description,
        serverProviderDisplayName(providerId)
    )
    val passwordDescription = stringResource(
        R.string.login_password_description,
        serverProviderDisplayName(providerId)
    )
    val usernameHasError = validationMessageRes == R.string.login_enter_username
    val passwordHasError = validationMessageRes == R.string.login_enter_password
    val autofill = LocalAutofill.current
    val autofillTree = LocalAutofillTree.current
    val usernameAutofillNode = remember {
        AutofillNode(
            autofillTypes = listOf(AutofillType.Username),
            onFill = { username = it }
        )
    }
    val passwordAutofillNode = remember {
        AutofillNode(
            autofillTypes = listOf(AutofillType.Password),
            onFill = { password = it }
        )
    }
    DisposableEffect(autofillTree, usernameAutofillNode, passwordAutofillNode) {
        autofillTree += usernameAutofillNode
        autofillTree += passwordAutofillNode
        onDispose {
            autofillTree.children.remove(usernameAutofillNode.id)
            autofillTree.children.remove(passwordAutofillNode.id)
        }
    }
    Scaffold(
        topBar = {
            BookOrbitTopBar(
                title = stringResource(R.string.login_title),
                actions = {
                    TextButton(onClick = { showServerPicker = true }) {
                        Text(stringResource(R.string.common_change_server))
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            if (!message.isNullOrBlank()) {
                OrbitMessage(
                    text = message,
                    modifier = Modifier.padding(bottom = 12.dp),
                    tone = OrbitMessageTone.ERROR
                )
            }
            if (offlineLibraryAvailable) {
                OfflineLibraryLoginCard(
                    serverLossFriendlyMode = serverLossFriendlyMode,
                    enabled = !isSubmitting,
                    onServerLossFriendlyModeChange = onServerLossFriendlyModeChange,
                    onOpenOfflineLibrary = onOpenOfflineLibrary,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OrbitEyebrow(
                        stringResource(R.string.provider_server_label, serverProviderDisplayName(providerId))
                    )
                    Text(
                        serverUrl,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    if (providerId == PROVIDER_OPDS) {
                        Text(
                            stringResource(R.string.login_opds_account_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = username,
                        onValueChange = {
                            username = it
                            validationMessageRes = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coordinates ->
                                usernameAutofillNode.boundingBox = coordinates.boundsInWindow()
                            }
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused) {
                                    autofill?.requestAutofillForNode(usernameAutofillNode)
                                }
                            }
                            .semantics { contentDescription = usernameDescription },
                        label = { Text(stringResource(R.string.login_username_label)) },
                        supportingText = if (usernameHasError) {
                            { Text(stringResource(R.string.login_enter_username)) }
                        } else null,
                        isError = usernameHasError,
                        singleLine = true,
                        enabled = !isSubmitting,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Next
                        )
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            validationMessageRes = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coordinates ->
                                passwordAutofillNode.boundingBox = coordinates.boundsInWindow()
                            }
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused) {
                                    autofill?.requestAutofillForNode(passwordAutofillNode)
                                }
                            }
                            .semantics { contentDescription = passwordDescription },
                        label = { Text(stringResource(R.string.login_password_label)) },
                        supportingText = if (passwordHasError) {
                            { Text(stringResource(R.string.login_enter_password)) }
                        } else null,
                        isError = passwordHasError,
                        singleLine = true,
                        enabled = !isSubmitting,
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            TextButton(
                                onClick = { passwordVisible = !passwordVisible },
                                enabled = !isSubmitting
                            ) {
                                Text(
                                    stringResource(
                                        if (passwordVisible) R.string.login_hide_password else R.string.login_show_password
                                    )
                                )
                            }
                        },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { submit() })
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = rememberPassword,
                            onCheckedChange = {
                                rememberPassword = it
                                validationMessageRes = null
                                onRememberCredentialsChange(it)
                            },
                            enabled = !isSubmitting,
                            modifier = Modifier.testTag("login-remember-password")
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.login_remember_credentials),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = stringResource(R.string.login_remember_credentials_summary),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = submit,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("login-submit")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(stringResource(R.string.common_sign_in))
                        }
                    }
                    if (serverHostedSignInAvailable) {
                        OutlinedButton(
                            onClick = onOpenServerSignIn,
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                        ) {
                            Text(stringResource(R.string.login_open_server_sign_in))
                        }
                    } else if (shouldShowProviderOidcSignIn(providerId, oidcSignInAvailable)) {
                        OutlinedButton(
                            onClick = onOpenOidcSignIn,
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                        ) {
                            Text(stringResource(R.string.login_sign_in_with_sso))
                        }
                    }
                }
            }
        }
    }
    if (showServerPicker) {
        AlertDialog(
            onDismissRequest = { showServerPicker = false },
            title = { Text(stringResource(R.string.common_change_server)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.login_choose_server))
                    configuredServerProfiles.forEach { profile ->
                        val isCurrent = serverUrlsMatch(profile.serverUrl, serverUrl)
                        ConfiguredServerCard(
                            profile = profile,
                            isCurrent = isCurrent,
                            enabled = !isCurrent,
                            onClick = {
                                showServerPicker = false
                                onSwitchServer(profile.id)
                            }
                        )
                    }
                    Button(
                        onClick = {
                            showServerPicker = false
                            onNewServer()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.login_new_server)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showServerPicker = false }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}
