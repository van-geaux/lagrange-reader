package com.vangeaux.lagrange

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal data class CatalogBreadcrumbSegment(
    val title: String,
    val path: List<CatalogNavigationTarget>,
    val isCurrent: Boolean
)

internal fun buildCatalogBreadcrumbSegments(
    rootLabel: String,
    activePath: List<CatalogNavigationTarget>
): List<CatalogBreadcrumbSegment> = buildList {
    add(CatalogBreadcrumbSegment(rootLabel, emptyList(), isCurrent = activePath.isEmpty()))
    activePath.forEachIndexed { index, target ->
        add(
            CatalogBreadcrumbSegment(
                title = target.title,
                path = activePath.take(index + 1),
                isCurrent = index == activePath.lastIndex
            )
        )
    }
}

@Composable
internal fun CatalogPathBreadcrumb(
    activePath: List<CatalogNavigationTarget>,
    onNavigate: (List<CatalogNavigationTarget>) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val segments = buildCatalogBreadcrumbSegments(
        rootLabel = stringResource(R.string.browse_catalog_root),
        activePath = activePath
    )
    val breadcrumbScrollState = rememberScrollState()
    LaunchedEffect(activePath, breadcrumbScrollState.maxValue) {
        breadcrumbScrollState.animateScrollTo(breadcrumbScrollState.maxValue)
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (activePath.isNotEmpty()) {
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier.testTag("catalog-feed-back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.browse_back)
                )
            }
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(breadcrumbScrollState),
            verticalAlignment = Alignment.CenterVertically
        ) {
            segments.forEachIndexed { index, segment ->
                if (index > 0) {
                    Text(
                        text = "/",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (segment.isCurrent) {
                    Text(
                        text = segment.title,
                        modifier = Modifier.testTag("catalog-breadcrumb-${if (index == 0) "root" else index}"),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    TextButton(
                        onClick = { onNavigate(segment.path) },
                        modifier = Modifier.testTag("catalog-breadcrumb-${if (index == 0) "root" else index}")
                    ) {
                        Text(
                            text = segment.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CatalogNavigationLinks(
    entries: List<CatalogNavigationEntry>,
    activePath: List<CatalogNavigationTarget>,
    onNavigate: (List<CatalogNavigationTarget>) -> Unit,
    modifier: Modifier = Modifier
) {
    if (entries.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("catalog-navigation-links"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        entries.forEach { entry ->
            TextButton(
                onClick = {
                    onNavigate(activePath + CatalogNavigationTarget(entry.targetId, entry.title))
                },
                modifier = Modifier.testTag("catalog-navigation-link-${entry.id}")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = entry.title,
                        modifier = Modifier.widthIn(max = 240.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
