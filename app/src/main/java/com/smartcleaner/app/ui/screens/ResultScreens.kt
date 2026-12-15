package com.smartcleaner.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartcleaner.app.CleanScope
import com.smartcleaner.app.CleanerViewModel
import com.smartcleaner.app.UiState
import com.smartcleaner.app.data.FileItem
import com.smartcleaner.app.data.FileType
import com.smartcleaner.app.data.JunkCategory
import com.smartcleaner.app.data.displayPath
import com.smartcleaner.app.data.formatCount
import com.smartcleaner.app.data.formatSize
import com.smartcleaner.app.ui.components.CleanBottomBar
import com.smartcleaner.app.ui.components.ConfirmDeleteDialog
import com.smartcleaner.app.ui.components.EmptyState
import com.smartcleaner.app.ui.components.FileRow
import com.smartcleaner.app.ui.components.InfoBanner
import com.smartcleaner.app.ui.components.NeedsScan
import com.smartcleaner.app.ui.components.Pill
import com.smartcleaner.app.ui.components.ScreenScaffold
import java.text.DateFormat
import java.util.Date

/** Shared frame for the three result screens: bottom "Clean" bar + confirm dialog. */
@Composable
private fun CleanFrame(
    title: String,
    state: UiState,
    vm: CleanerViewModel,
    scope: CleanScope,
    onBack: () -> Unit,
    hasItems: Boolean,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    body: @Composable (PaddingValues) -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    val selected = remember(state.result, state.selected) { vm.selectedIn(scope) }
    val bytes = selected.sumOf { it.size }

    ScreenScaffold(
        title = title,
        onBack = onBack,
        actions = actions,
        bottomBar = {
            if (hasItems) CleanBottomBar(selected.size, bytes, state.isDeleting) { confirm = true }
        },
    ) { pad ->
        if (state.result == null) NeedsScan(state, vm::startScan, Modifier.padding(pad)) else body(pad)
    }

    if (confirm) {
        ConfirmDeleteDialog(
            count = selected.size,
            bytes = bytes,
            onConfirm = { confirm = false; vm.clean(scope) },
            onDismiss = { confirm = false },
        )
    }
}

// ------------------------------------------------------------------ Junk

@Composable
fun JunkScreen(state: UiState, vm: CleanerViewModel, onBack: () -> Unit) {
    val result = state.result
    val hasItems = result?.junk?.isNotEmpty() == true
    CleanFrame("Junk cleaner", state, vm, CleanScope.JUNK, onBack, hasItems) { pad ->
        if (!hasItems) {
            EmptyState(Icons.Outlined.CheckCircle, "All clean!", "No junk files found on your phone.", Modifier.padding(pad))
            return@CleanFrame
        }
        val groups = remember(result) {
            result!!.junk.groupBy { it.category!! }.toSortedMap(compareBy { it.ordinal })
        }
        val expanded = remember { mutableStateMapOf<JunkCategory, Boolean>() }

        LazyColumn(contentPadding = pad) {
            item {
                InfoBanner(
                    "Safe items are pre-selected. APKs you still need are left unticked.",
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            groups.forEach { (cat, catItems) ->
                item(key = "header_${cat.name}") {
                    CategoryHeader(
                        category = cat,
                        items = catItems,
                        selected = state.selected,
                        isExpanded = expanded[cat] == true,
                        onExpand = { expanded[cat] = expanded[cat] != true },
                        onSelectAll = { all -> vm.setSelected(catItems.map { it.path }, all) },
                    )
                }
                if (expanded[cat] == true) {
                    items(catItems, key = { it.path }) { item ->
                        FileRow(
                            item = item,
                            checked = item.path in state.selected,
                            onToggle = { vm.toggle(item.path) },
                            subtitle = item.note?.let { "$it • ${item.displayPath()}" },
                        )
                    }
                }
                item(key = "div_${cat.name}") { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            }
        }
    }
}

@Composable
private fun CategoryHeader(
    category: JunkCategory,
    items: List<FileItem>,
    selected: Set<String>,
    isExpanded: Boolean,
    onExpand: () -> Unit,
    onSelectAll: (Boolean) -> Unit,
) {
    val count = items.count { it.path in selected }
    val toggle = when (count) {
        0 -> ToggleableState.Off
        items.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onExpand)
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(category.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (category.autoSafe) {
                    Spacer(Modifier.width(6.dp))
                    Pill("Safe")
                }
            }
            Text(
                "${formatCount(items.size)} items • ${category.description}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Text(formatSize(items.sumOf { it.size }), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        TriStateCheckbox(state = toggle, onClick = { onSelectAll(toggle != ToggleableState.On) })
    }
}

// ------------------------------------------------------------------ Duplicates

@Composable
fun DuplicatesScreen(state: UiState, vm: CleanerViewModel, onBack: () -> Unit) {
    val result = state.result
    val hasItems = result?.duplicates?.isNotEmpty() == true
    CleanFrame(
        "Duplicate files", state, vm, CleanScope.DUPLICATES, onBack, hasItems,
        actions = { if (hasItems) TextButton(onClick = vm::smartSelectDuplicates) { Text("Smart select") } },
    ) { pad ->
        if (!hasItems) {
            EmptyState(Icons.Outlined.CheckCircle, "No duplicates", "Every file on your phone is unique.", Modifier.padding(pad))
            return@CleanFrame
        }
        LazyColumn(contentPadding = pad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                InfoBanner(
                    "The oldest copy is marked Original. At least one copy of every file is always kept.",
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            items(result!!.duplicates, key = { "${it.hash}_${it.fileSize}" }) { group ->
                Card(
                    modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
                        Text("${group.files.size} copies", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(
                            "${formatSize(group.fileSize)} each • ${formatSize(group.wastedBytes)} extra",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    group.files.forEachIndexed { index, item ->
                        FileRow(
                            item = item,
                            checked = item.path in state.selected,
                            onToggle = { vm.toggle(item.path) },
                            badge = if (index == 0) "Original" else null,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

// ------------------------------------------------------------------ Large files

private enum class LargeFilter(val label: String, val types: Set<FileType>?) {
    ALL("All", null),
    VIDEOS("Videos", setOf(FileType.VIDEO)),
    IMAGES("Images", setOf(FileType.IMAGE)),
    AUDIO("Audio", setOf(FileType.AUDIO)),
    DOCS("Documents", setOf(FileType.DOCUMENT)),
    ARCHIVES("Archives", setOf(FileType.ARCHIVE)),
    OTHER("Other", setOf(FileType.OTHER, FileType.APK)),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LargeFilesScreen(state: UiState, vm: CleanerViewModel, onBack: () -> Unit) {
    val result = state.result
    val hasItems = result?.largeFiles?.isNotEmpty() == true
    var filter by remember { mutableStateOf(LargeFilter.ALL) }
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }

    CleanFrame("Large files", state, vm, CleanScope.LARGE, onBack, hasItems) { pad ->
        if (!hasItems) {
            EmptyState(
                Icons.Outlined.CheckCircle, "No large files",
                "Nothing bigger than ${state.settings.largeThresholdMb} MB. You can change this in Settings.",
                Modifier.padding(pad),
            )
            return@CleanFrame
        }
        val shown = remember(result, filter) {
            result!!.largeFiles.filter { filter.types == null || it.type in filter.types!! }
        }
        LazyColumn(contentPadding = pad) {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(LargeFilter.entries) { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                    }
                }
            }
            item {
                InfoBanner(
                    "Nothing is selected here. Tick only the files you are sure you don't need.",
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (shown.isEmpty()) {
                item {
                    Text(
                        "No ${filter.label.lowercase()} above ${state.settings.largeThresholdMb} MB",
                        modifier = Modifier.padding(24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(shown, key = { it.path }) { item ->
                FileRow(
                    item = item,
                    checked = item.path in state.selected,
                    onToggle = { vm.toggle(item.path) },
                    subtitle = "${dateFormat.format(Date(item.lastModified))} • ${item.displayPath()}",
                )
            }
        }
    }
}
