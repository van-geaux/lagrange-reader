package com.vangeaux.lagrange

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * Settings section with independent large-rounded rows, matching the app's card surface style.
 */
@Composable
internal fun SettingsGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsSectionTitle(title)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content
        )
    }
}

@Composable
private fun SettingsSectionTitle(title: String?) {
    if (!title.isNullOrBlank()) {
        Text(
            text = title,
            modifier = Modifier
                .padding(bottom = 8.dp)
                .semantics { heading() },
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall
        )
    }
}

/**
 * One independent Material 3 list row inside a [SettingsGroup].
 */
@Composable
internal fun SettingsNavigationRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    descriptionIsError: Boolean = false
) {
    val supportingContent: (@Composable () -> Unit)? =
        description?.takeIf(String::isNotBlank)?.let { text ->
            {
                Text(
                    text = text,
                    color = if (descriptionIsError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        Color.Unspecified
                    }
                )
            }
        }
    val leadingContent: (@Composable () -> Unit)? = icon?.let { imageVector ->
        {
            Icon(
                imageVector = imageVector,
                contentDescription = null
            )
        }
    }
    SettingsRowSurface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        ListItem(
            headlineContent = { Text(title) },
            supportingContent = supportingContent,
            leadingContent = leadingContent,
            trailingContent = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
    }
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val supportingContent: (@Composable () -> Unit)? =
        description.takeIf(String::isNotBlank)?.let { text ->
            { Text(text) }
        }
    SettingsRowSurface(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
    ) {
        ListItem(
            headlineContent = { Text(title) },
            supportingContent = supportingContent,
            trailingContent = {
                Switch(
                    checked = checked,
                    enabled = enabled,
                    onCheckedChange = null,
                    modifier = Modifier.clearAndSetSemantics { }
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
    }
}

@Composable
internal fun SettingsSelectionRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true
) {
    val supportingContent: (@Composable () -> Unit) = {
        Column {
            Text(
                text = value,
                color = MaterialTheme.colorScheme.primary
            )
            summary?.takeIf(String::isNotBlank)?.let { text ->
                Text(text)
            }
        }
    }
    SettingsRowSurface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    ) {
        ListItem(
            headlineContent = { Text(title) },
            supportingContent = supportingContent,
            trailingContent = {
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
    }
}

@Composable
internal fun <T> SettingsDropdownRow(
    title: String,
    selectedLabel: String,
    testTag: String,
    options: List<Pair<T, String>>,
    optionTestTag: (T) -> String,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    val largeShape = MaterialTheme.shapes.large
    val smallShape = MaterialTheme.shapes.extraSmall
    Box(modifier = modifier.fillMaxWidth()) {
        SettingsSelectionRow(
            title = title,
            value = selectedLabel,
            onClick = { expanded = true },
            modifier = Modifier.testTag(testTag),
            summary = summary,
            enabled = enabled
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = MaterialTheme.shapes.large,
            containerColor = Color.Transparent,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            options.forEachIndexed { index, (value, label) ->
                if (index > 0) {
                    Spacer(Modifier.height(2.dp))
                }
                val isSelected = label == selectedLabel
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = settingsDropdownItemShape(
                        index = index,
                        count = options.size,
                        large = largeShape,
                        small = smallShape
                    ),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp
                ) {
                    DropdownMenuItem(
                        text = { Text(label) },
                        trailingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            expanded = false
                            onSelected(value)
                        },
                        modifier = Modifier
                            .testTag(optionTestTag(value))
                            .semantics { selected = isSelected }
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsPanel(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    SettingsRowSurface(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() }
                )
            }
            content()
        }
    }
}

@Composable
internal fun SettingsCollapsibleGroup(
    title: String,
    testTag: String,
    initiallyExpanded: Boolean = false,
    visible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!visible) return
    var expanded by remember(initiallyExpanded) { mutableStateOf(initiallyExpanded) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SettingsRowSurface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { expanded = !expanded }
                .testTag(testTag)
        ) {
            ListItem(
                headlineContent = { Text(title) },
                trailingContent = {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = stringResource(
                            if (expanded) R.string.settings_reader_group_collapse
                            else R.string.settings_reader_group_expand,
                            title
                        )
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = content
            )
        }
    }
}

private fun settingsDropdownItemShape(
    index: Int,
    count: Int,
    large: CornerBasedShape,
    small: CornerBasedShape
): Shape {
    if (count <= 1) return large
    val square = CornerSize(0.dp)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = large.topStart,
            topEnd = large.topEnd,
            bottomEnd = square,
            bottomStart = square
        )
        count - 1 -> RoundedCornerShape(
            topStart = square,
            topEnd = square,
            bottomEnd = large.bottomEnd,
            bottomStart = large.bottomStart
        )
        else -> small
    }
}

@Composable
internal fun SettingsRowSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        content = content
    )
}
