package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookOrbitTopBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    showBrand: Boolean = true,
    onTitleClick: (() -> Unit)? = null,
    titleContent: (@Composable () -> Unit)? = null
) {
    TopAppBar(
        title = {
            if (showBrand) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(
                            if (LocalColorEinkTheme.current) {
                                R.drawable.ic_lagrange_color_eink
                            } else {
                                R.drawable.ic_launcher_foreground
                            }
                        ),
                        contentDescription = stringResource(R.string.cd_lagrange_logo),
                        modifier = Modifier.size(28.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "LAGRANGE",
                            color = MaterialTheme.colorScheme.secondary,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(text = title, style = MaterialTheme.typography.titleLarge)
                    }
                }
            } else if (titleContent != null) {
                titleContent()
            } else {
                if (onTitleClick != null) {
                    Row(
                        modifier = Modifier.clickable(onClick = onTitleClick),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(text = title, style = MaterialTheme.typography.titleLarge)
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = stringResource(R.string.cd_open_library_selector)
                        )
                    }
                } else {
                    Text(text = title, style = MaterialTheme.typography.titleLarge)
                }
            }
        },
        modifier = modifier,
        navigationIcon = navigationIcon,
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    )
}

internal enum class OrbitMessageTone {
    INFO,
    ERROR,
    OFFLINE
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun OrbitMessage(
    text: String,
    modifier: Modifier = Modifier,
    tone: OrbitMessageTone = OrbitMessageTone.INFO,
    onDismiss: (() -> Unit)? = null
) {
    val containerColor = when (tone) {
        OrbitMessageTone.INFO -> MaterialTheme.colorScheme.primaryContainer
        OrbitMessageTone.ERROR -> MaterialTheme.colorScheme.errorContainer
        OrbitMessageTone.OFFLINE -> MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = when (tone) {
        OrbitMessageTone.INFO -> MaterialTheme.colorScheme.onPrimaryContainer
        OrbitMessageTone.ERROR -> MaterialTheme.colorScheme.onErrorContainer
        OrbitMessageTone.OFFLINE -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    val markerColor = when (tone) {
        OrbitMessageTone.INFO -> MaterialTheme.colorScheme.primary
        OrbitMessageTone.ERROR -> MaterialTheme.colorScheme.error
        OrbitMessageTone.OFFLINE -> MaterialTheme.colorScheme.secondary
    }

    val content: @Composable () -> Unit = {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = containerColor,
            contentColor = contentColor,
            shape = MaterialTheme.shapes.medium
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(markerColor, CircleShape)
                )
                Text(
                    text = text,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (onDismiss != null) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.common_dismiss_message))
                    }
                }
            }
        }
    }

    if (onDismiss == null) {
        Box(modifier = modifier.fillMaxWidth()) { content() }
    } else {
        val dismissState = rememberSwipeToDismissBoxState(
            confirmValueChange = { value ->
                if (value != SwipeToDismissBoxValue.Settled) onDismiss()
                true
            }
        )
        SwipeToDismissBox(
            state = dismissState,
            modifier = modifier.fillMaxWidth(),
            backgroundContent = {}
        ) {
            content()
        }
    }
}

@Composable
internal fun OrbitEyebrow(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        color = MaterialTheme.colorScheme.secondary,
        style = MaterialTheme.typography.labelSmall
    )
}
