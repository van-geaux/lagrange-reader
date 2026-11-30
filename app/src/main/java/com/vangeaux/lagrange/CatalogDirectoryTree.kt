package com.vangeaux.lagrange

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal data class CatalogDirectoryRow(
    val id: String,
    val title: String,
    val depth: Int,
    val path: List<CatalogNavigationTarget>,
    val isCurrent: Boolean,
    val isRoot: Boolean,
    val key: String
)

internal fun buildCatalogDirectoryRows(
    root: CatalogNavigationTarget,
    rootEntries: List<CatalogNavigationEntry>,
    entriesByTargetId: Map<String, List<CatalogNavigationEntry>>,
    activePath: List<CatalogNavigationTarget>
): List<CatalogDirectoryRow> {
    val currentFeedEntries = if (activePath.isEmpty()) {
        rootEntries
    } else {
        entriesByTargetId[activePath.last().targetId].orEmpty()
    }

    val parentTargetId = activePath.lastOrNull()?.targetId ?: root.targetId
    return currentFeedEntries.map { entry ->
        val target = CatalogNavigationTarget(entry.targetId, entry.title)
        CatalogDirectoryRow(
            id = entry.id,
            title = entry.title,
            depth = 1,
            path = activePath + target,
            isCurrent = activePath.lastOrNull()?.targetId == entry.targetId,
            isRoot = false,
            key = "$parentTargetId:${entry.id}"
        )
    }
}

@Composable
internal fun CatalogDirectoryTree(
    root: CatalogNavigationTarget,
    rootEntries: List<CatalogNavigationEntry>,
    entriesByTargetId: Map<String, List<CatalogNavigationEntry>>,
    activePath: List<CatalogNavigationTarget>,
    onNavigate: (List<CatalogNavigationTarget>) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    catalogNavigationAvailable: Boolean = true
) {
    if (!catalogNavigationAvailable) return

    var expanded by rememberSaveable(root.targetId) { mutableStateOf(true) }
    val currentFeedEntries = if (activePath.isEmpty()) {
        rootEntries
    } else {
        entriesByTargetId[activePath.last().targetId].orEmpty()
    }
    val rows = remember(root.targetId, currentFeedEntries, activePath) {
        buildCatalogDirectoryRows(root, rootEntries, entriesByTargetId, activePath)
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxSectionHeight = maxHeight * 0.5f
        val maxListHeight = (maxSectionHeight - 48.dp).coerceAtLeast(0.dp)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxSectionHeight)
                .testTag("opds-catalog-directory"),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                            .testTag("opds-catalog-breadcrumb"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { onNavigate(emptyList()) },
                            modifier = Modifier.testTag("opds-catalog-breadcrumb-root")
                        ) {
                            Text(text = root.title, maxLines = 1)
                        }
                        Text(text = "/")
                        activePath.forEachIndexed { index, target ->
                            if (index == activePath.lastIndex) {
                                Text(
                                    text = target.title,
                                    maxLines = 1,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.testTag("opds-catalog-breadcrumb-${index + 1}")
                                )
                            } else {
                                TextButton(
                                    onClick = { onNavigate(activePath.take(index + 1)) },
                                    modifier = Modifier.testTag("opds-catalog-breadcrumb-${index + 1}")
                                ) {
                                    Text(text = target.title, maxLines = 1)
                                }
                            }
                            Text(text = "/")
                        }
                    }
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.testTag("opds-catalog-directory-toggle")
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = stringResource(
                                if (expanded) R.string.browse_collapse_catalog_directories
                                else R.string.browse_expand_catalog_directories
                            )
                        )
                    }
                }
                if (expanded) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxListHeight)
                            .testTag("opds-catalog-directory-content")
                    ) {
                        if (activePath.isNotEmpty()) {
                            item(key = "back:${activePath.last().targetId}") {
                                TextButton(
                                    onClick = onNavigateBack,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("catalog-feed-back")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = null
                                    )
                                    Text(text = stringResource(R.string.browse_back))
                                }
                            }
                        }
                        if (rows.isEmpty()) {
                            item(key = "empty:${activePath.lastOrNull()?.targetId ?: root.targetId}") {
                                Text(
                                    text = stringResource(R.string.browse_catalog_no_folders),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                        .testTag("opds-catalog-empty"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        } else {
                            items(items = rows, key = CatalogDirectoryRow::key) { row ->
                                TextButton(
                                    onClick = { onNavigate(row.path) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { selected = row.isCurrent }
                                        .testTag("opds-catalog-node-${row.id}")
                                ) {
                                    Text(
                                        text = row.title,
                                        maxLines = 1,
                                        fontWeight = if (row.isCurrent) FontWeight.SemiBold else FontWeight.Normal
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
