package com.vangeaux.lagrange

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
    val rows = mutableListOf(
        CatalogDirectoryRow(
            id = "root-${root.targetId}",
            title = root.title,
            depth = 0,
            path = emptyList(),
            isCurrent = activePath.isEmpty(),
            isRoot = true,
            key = "root:${root.targetId}"
        )
    )

    fun appendChildren(
        parentTargetId: String,
        parentPath: List<CatalogNavigationTarget>,
        parentKey: String,
        depth: Int,
        ancestors: Set<String>
    ) {
        val activeChild = activePath.getOrNull(parentPath.size)
        val children = if (parentPath.isEmpty()) rootEntries else entriesByTargetId[parentTargetId].orEmpty()
        children.forEach { entry ->
            val target = CatalogNavigationTarget(entry.targetId, entry.title)
            val path = parentPath + target
            val selected = activeChild?.targetId == entry.targetId
            val key = "$parentKey:${entry.id}"
            rows += CatalogDirectoryRow(
                id = entry.id,
                title = entry.title,
                depth = depth,
                path = path,
                isCurrent = selected && path.size == activePath.size,
                isRoot = false,
                key = key
            )
            if (selected && entry.targetId !in ancestors) {
                appendChildren(
                    parentTargetId = entry.targetId,
                    parentPath = path,
                    parentKey = key,
                    depth = depth + 1,
                    ancestors = ancestors + entry.targetId
                )
            }
        }
    }

    appendChildren(
        parentTargetId = root.targetId,
        parentPath = emptyList(),
        parentKey = "root:${root.targetId}",
        depth = 1,
        ancestors = setOf(root.targetId)
    )
    return rows
}

@Composable
internal fun CatalogDirectoryTree(
    root: CatalogNavigationTarget,
    rootEntries: List<CatalogNavigationEntry>,
    entriesByTargetId: Map<String, List<CatalogNavigationEntry>>,
    activePath: List<CatalogNavigationTarget>,
    onNavigate: (List<CatalogNavigationTarget>) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable(root.targetId) { mutableStateOf(true) }
    val rows = remember(root, rootEntries, entriesByTargetId, activePath) {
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
                    Text(
                        text = stringResource(R.string.browse_catalog_directories),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("opds-catalog-directory-title")
                    )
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
                        items(items = rows, key = CatalogDirectoryRow::key) { row ->
                            TextButton(
                                onClick = { onNavigate(row.path) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = (row.depth * 16).dp)
                                    .semantics { selected = row.isCurrent }
                                    .testTag(if (row.isRoot) "opds-catalog-node-root" else "opds-catalog-node-${row.id}")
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
