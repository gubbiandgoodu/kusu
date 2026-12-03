package com.example.ui.track

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.CustomTrackerEntity
import com.example.data.db.TrackerLogEntity
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.Formatters
import com.example.viewmodel.BalyaViewModel
import java.util.Calendar

val TRACKER_ICON_OPTIONS: List<Pair<String, ImageVector>> = listOf(
    "STAR" to Icons.Rounded.Star,
    "TIMER" to Icons.Rounded.Timer,
    "BATH" to Icons.Rounded.Bathtub,
    "SUN" to Icons.Rounded.WbSunny,
    "PLAY" to Icons.Rounded.Toys,
    "HEART" to Icons.Rounded.Favorite,
    "DROP" to Icons.Rounded.Opacity,
    "CHECK" to Icons.Rounded.CheckCircle,
    "BOOK" to Icons.Rounded.AutoStories,
    "SPA" to Icons.Rounded.Spa
)

val TRACKER_ACCENT_OPTIONS: List<Pair<String, Color>> = listOf(
    "SAGE" to AccentSage,
    "TERRACOTTA" to AccentTerracotta,
    "SLATE" to AccentSlateBlue,
    "AMBER" to AccentAmberOchre,
    "PLUM" to AccentPlumDust,
    "OLIVE" to AccentOliveSoft
)

fun trackerIconForKey(key: String): ImageVector =
    TRACKER_ICON_OPTIONS.find { it.first == key }?.second ?: Icons.Rounded.Star

fun trackerAccentForKey(key: String): Color =
    TRACKER_ACCENT_OPTIONS.find { it.first == key }?.second ?: AccentSage

// ------------------------- CUSTOM TRACKER MODULE -------------------------

@Composable
fun CustomTrackerModule(
    tracker: CustomTrackerEntity,
    viewModel: BalyaViewModel,
    onEditTracker: () -> Unit,
    onRemoveTracker: () -> Unit
) {
    val parentKey = "CUSTOM_${tracker.id}"
    val allLogs by viewModel.trackerLogs.collectAsStateWithLifecycle()

    val logs = remember(allLogs, parentKey) { allLogs.filter { it.parentKey == parentKey } }
    val accent = remember(tracker.accentKey) { trackerAccentForKey(tracker.accentKey) }
    val icon = remember(tracker.iconKey) { trackerIconForKey(tracker.iconKey) }

    var editingLog by remember { mutableStateOf<TrackerLogEntity?>(null) }
    var showLogSheet by remember { mutableStateOf(false) }
    var deletingLog by remember { mutableStateOf<TrackerLogEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Tracker Header Card with Edit, Remove & Quick Log
            item {
                BalyaCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tracker.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = tracker.description.ifBlank {
                                        "${logs.size} ${if (logs.size == 1) "entry" else "entries"} logged"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onEditTracker,
                                modifier = Modifier.testTag("edit_custom_tracker_button")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit tracker", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = onRemoveTracker,
                                modifier = Modifier.testTag("remove_custom_tracker_button")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove tracker", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    viewModel.saveTrackerLog(
                                        TrackerLogEntity(
                                            parentKey = parentKey,
                                            timestamp = System.currentTimeMillis()
                                        )
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("quick_log_custom_tracker_button")
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Quick Log")
                            }
                            OutlinedButton(
                                onClick = {
                                    editingLog = null
                                    showLogSheet = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("With Details")
                            }
                        }
                    }
                }
            }

            // History Section
            item {
                BalyaSectionHeader(
                    title = "Tracked History",
                    actionLabel = "+ Log",
                    onActionClick = {
                        editingLog = null
                        showLogSheet = true
                    }
                )
            }

            if (logs.isEmpty()) {
                item {
                    BalyaEmptyState(
                        title = "No ${tracker.name} logs yet",
                        description = "Tap Quick Log above or + below to record a timestamped entry with optional value and notes.",
                        icon = icon,
                        actionLabel = "Log ${tracker.name}",
                        onAction = {
                            editingLog = null
                            showLogSheet = true
                        }
                    )
                }
            } else {
                items(logs, key = { "tl_${it.id}" }) { entry ->
                    TrackerLogCard(
                        entry = entry,
                        trackerName = tracker.name,
                        accent = accent,
                        icon = icon,
                        onEdit = {
                            editingLog = entry
                            showLogSheet = true
                        },
                        onDelete = { deletingLog = entry }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingLog = null
                showLogSheet = true
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 100.dp)
                .testTag("add_custom_tracker_log_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Log ${tracker.name}")
        }
    }

    if (showLogSheet) {
        TrackerLogEditorSheet(
            parentKey = parentKey,
            parentTitle = tracker.name,
            initial = editingLog,
            onDismiss = { showLogSheet = false },
            onSave = {
                viewModel.saveTrackerLog(it)
                showLogSheet = false
            }
        )
    }

    deletingLog?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete entry?",
            message = "Remove this tracked entry from ${Formatters.formatDateTime(target.timestamp)}?",
            onConfirm = {
                viewModel.deleteTrackerLog(target)
                deletingLog = null
            },
            onDismiss = { deletingLog = null }
        )
    }
}

@Composable
private fun TrackerLogCard(
    entry: TrackerLogEntity,
    trackerName: String,
    accent: Color,
    icon: ImageVector,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    BalyaCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = entry.valueText.ifBlank { trackerName },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = Formatters.formatDateTime(entry.timestamp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (entry.notes.isNotBlank()) {
                    Text(
                        text = entry.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit log", modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete log", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            }
        }
    }
}

// ------------------------- MANAGE TRACKERS & EDITORS -------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageTrackersSheet(
    builtInTabs: List<TrackTab>,
    hiddenBuiltIn: Set<String>,
    renamedBuiltIn: Map<String, String>,
    customTrackers: List<CustomTrackerEntity>,
    onAddCustom: () -> Unit,
    onEditCustom: (CustomTrackerEntity) -> Unit,
    onDeleteCustom: (CustomTrackerEntity) -> Unit,
    onRenameBuiltIn: (TrackTab) -> Unit,
    onHideBuiltIn: (TrackTab, String) -> Unit,
    onRestoreBuiltIn: (TrackTab, String) -> Unit,
    onDismiss: () -> Unit
) {
    val visibleBuiltIn = builtInTabs.filterNot { it.name in hiddenBuiltIn }
    val removedBuiltIn = builtInTabs.filter { it.name in hiddenBuiltIn }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Manage Tracking Items", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Add, edit, or remove tracking categories",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onAddCustom,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("manage_add_tracker_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }

            if (customTrackers.isNotEmpty()) {
                Text("Custom Tracking Items", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                BalyaCard {
                    customTrackers.forEachIndexed { idx, tracker ->
                        val accent = trackerAccentForKey(tracker.accentKey)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(trackerIconForKey(tracker.iconKey), contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tracker.name, style = MaterialTheme.typography.titleSmall)
                                if (tracker.description.isNotBlank()) {
                                    Text(tracker.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            IconButton(onClick = { onEditCustom(tracker) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit ${tracker.name}", modifier = Modifier.size(19.dp))
                            }
                            IconButton(onClick = { onDeleteCustom(tracker) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove ${tracker.name}", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
                            }
                        }
                        if (idx < customTrackers.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }
            }

            if (visibleBuiltIn.isNotEmpty()) {
                Text("Built-in Tracking Items", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BalyaCard {
                    visibleBuiltIn.forEachIndexed { idx, tab ->
                        val label = renamedBuiltIn[tab.name] ?: tab.label
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(tab.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.titleSmall)
                                if (label != tab.label) {
                                    Text("Default: ${tab.label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { onRenameBuiltIn(tab) }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Rename $label", modifier = Modifier.size(19.dp))
                            }
                            IconButton(onClick = { onHideBuiltIn(tab, label) }) {
                                Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Remove $label", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
                            }
                        }
                        if (idx < visibleBuiltIn.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }
            }

            if (removedBuiltIn.isNotEmpty()) {
                Text("Removed Items (Tap to Restore)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BalyaCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    removedBuiltIn.forEachIndexed { idx, tab ->
                        val label = renamedBuiltIn[tab.name] ?: tab.label
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(tab.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            TextButton(onClick = { onRestoreBuiltIn(tab, label) }) {
                                Text("Restore")
                            }
                        }
                        if (idx < removedBuiltIn.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomTrackerEditorSheet(
    initial: CustomTrackerEntity?,
    onDismiss: () -> Unit,
    onSave: (CustomTrackerEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var iconKey by remember { mutableStateOf(initial?.iconKey ?: "STAR") }
    var accentKey by remember { mutableStateOf(initial?.accentKey ?: "SAGE") }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initial == null) "New Tracking Item" else "Edit Tracking Item",
                style = MaterialTheme.typography.headlineMedium
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = { Text("Tracking Item Name *") },
                placeholder = { Text("e.g. Tummy Time, Bath & Skincare, Teething") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("custom_tracker_name_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                placeholder = { Text("Short note about what you're tracking") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Icon", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TRACKER_ICON_OPTIONS.forEach { (key, vector) ->
                        val selected = iconKey == key
                        Surface(
                            onClick = { iconKey = key },
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = vector,
                                    contentDescription = key,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Accent Colour", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TRACKER_ACCENT_OPTIONS.forEach { (key, color) ->
                        val selected = accentKey == key
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(color)
                                .then(
                                    if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { accentKey = key },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(
                onClick = {
                    if (name.isBlank()) {
                        error = "Please enter a name for this tracking item."
                        return@Button
                    }
                    onSave(
                        CustomTrackerEntity(
                            id = initial?.id ?: 0L,
                            name = name.trim(),
                            iconKey = iconKey,
                            accentKey = accentKey,
                            description = description.trim(),
                            createdAt = initial?.createdAt ?: System.currentTimeMillis()
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_custom_tracker_button")
            ) {
                Text(if (initial == null) "Create Tracking Item" else "Save Changes")
            }
        }
    }
}

@Composable
fun RenameBuiltInTrackerDialog(
    tab: TrackTab,
    currentLabel: String,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit
) {
    var label by remember(tab, currentLabel) { mutableStateOf(currentLabel) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Tracking Item", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (currentLabel != tab.label) {
                    TextButton(
                        onClick = { onSave(null) },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("Reset to default (${tab.label})")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = label.trim()
                    onSave(if (trimmed.isBlank() || trimmed == tab.label) null else trimmed)
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackerLogEditorSheet(
    parentKey: String,
    parentTitle: String,
    initial: TrackerLogEntity?,
    onDismiss: () -> Unit,
    onSave: (TrackerLogEntity) -> Unit
) {
    var valueText by remember { mutableStateOf(initial?.valueText.orEmpty()) }
    var timestamp by remember { mutableLongStateOf(initial?.timestamp ?: System.currentTimeMillis()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initial == null) "Log $parentTitle" else "Edit Entry",
                style = MaterialTheme.typography.headlineSmall
            )

            OutlinedTextField(
                value = valueText,
                onValueChange = { valueText = it },
                label = { Text("Detail / Value (optional)") },
                placeholder = { Text("e.g. 15 min, Warm bath, Happy") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BalyaDateField("Date", timestamp, { timestamp = it }, modifier = Modifier.weight(1f))
                BalyaTimeField(
                    label = "Time",
                    timeMillis = timestamp,
                    onTimeSelected = { h, m ->
                        val cal = Calendar.getInstance().apply {
                            timeInMillis = timestamp
                            set(Calendar.HOUR_OF_DAY, h)
                            set(Calendar.MINUTE, m)
                        }
                        timestamp = cal.timeInMillis
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    onSave(
                        TrackerLogEntity(
                            id = initial?.id ?: 0L,
                            parentKey = parentKey,
                            valueText = valueText.trim(),
                            timestamp = timestamp,
                            notes = notes.trim()
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_tracker_log_button")
            ) {
                Text("Save Entry")
            }
        }
    }
}
