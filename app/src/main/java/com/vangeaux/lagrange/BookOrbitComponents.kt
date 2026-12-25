package com.vangeaux.lagrange

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookOrbitTopBar(
    title: String,
    modifier: Modifier = Modifier,
    backAction: (() -> Unit)? = null,
    breadcrumb: String? = null,
    titleContent: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        title = {
            Column(
                modifier = Modifier.height(60.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    when {
                        backAction != null && titleContent != null -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = backAction,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .testTag("book_orbit_top_bar_back")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.browse_back),
                                        modifier = Modifier
                                            .size(34.dp)
                                            .testTag("book_orbit_top_bar_back_icon")
                                    )
                                }
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    titleContent()
                                }
                            }
                        }
                        backAction != null -> {
                            IconButton(
                                onClick = backAction,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("book_orbit_top_bar_back")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.browse_back),
                                    modifier = Modifier
                                        .size(34.dp)
                                        .testTag("book_orbit_top_bar_back_icon")
                                )
                            }
                        }
                        titleContent != null -> titleContent()
                        else -> {
                            Text(
                                text = title,
                                modifier = Modifier.testTag("book_orbit_top_bar_title"),
                                style = bookOrbitPageTitleTextStyle(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    breadcrumb?.takeIf { it.isNotBlank() }?.let { label ->
                        Text(
                            text = label,
                            modifier = Modifier
                                .padding(start = if (backAction != null) 17.dp else 0.dp)
                                .testTag("book_orbit_top_bar_breadcrumb"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                letterSpacing = 0.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        modifier = modifier,
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.primary,
            actionIconContentColor = MaterialTheme.colorScheme.primary
        )
    )
}

@Composable
internal fun bookOrbitPageTitleTextStyle() =
    MaterialTheme.typography.headlineSmall.copy(
        fontSize = 30.sp,
        lineHeight = 36.sp
    )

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
