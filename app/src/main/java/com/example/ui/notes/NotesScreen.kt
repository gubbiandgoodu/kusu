package com.example.ui.notes

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.NoteEntity
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.BalyaViewModel
import kotlin.math.abs

private const val FILTER_ALL = "__ALL__"

@Composable
fun NotesScreen(
    viewModel: BalyaViewModel,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val profile by viewModel.babyProfile.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val groups = settings.noteGroups

    var searchQuery by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf(FILTER_ALL) }
    var editingNote by remember { mutableStateOf<NoteEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deletingNote by remember { mutableStateOf<NoteEntity?>(null) }

    var showManageGroupsSheet by remember { mutableStateOf(false) }
    var showAddGroupDialog by remember { mutableStateOf(false) }
    var renamingGroup by remember { mutableStateOf<String?>(null) }
    var deletingGroup by remember { mutableStateOf<String?>(null) }
    var lastAddedGroup by remember { mutableStateOf<String?>(null) }

    // Keep selectedGroup valid if a group is removed
    LaunchedEffect(groups, selectedGroup) {
        if (selectedGroup != FILTER_ALL && groups.none { it.equals(selectedGroup, ignoreCase = true) }) {
            selectedGroup = FILTER_ALL
        }
    }

    val filteredNotes = remember(notes, searchQuery, selectedGroup) {
        notes.filter { note ->
            val matchesGroup = selectedGroup == FILTER_ALL ||
                note.category.equals(selectedGroup, ignoreCase = true)
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                note.title.contains(q, ignoreCase = true) ||
                note.content.contains(q, ignoreCase = true) ||
                note.category.contains(q, ignoreCase = true)
            matchesGroup && matchesQuery
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            BalyaTopBar(
                profilePhotoPath = profile.profilePhotoPath,
                profileName = profile.name,
                onOpenProfile = onOpenProfile,
                onOpenSettings = onOpenSettings,
                extraActions = {
                    TopBarActionButton(
                        icon = Icons.Rounded.Tune,
                        contentDescription = "Manage note groups",
                        onClick = { showManageGroupsSheet = true },
                        modifier = Modifier.testTag("manage_note_groups_button")
                    )
                }
            )

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search notes...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .testTag("notes_search_input")
            )

            Spacer(Modifier.height(10.dp))

            // Dynamic Group Filter Chips + Quick Add Group
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectedGroup == FILTER_ALL,
                    onClick = { selectedGroup = FILTER_ALL },
                    label = { Text("All", style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("note_group_chip_all")
                )

                groups.forEach { group ->
                    FilterChip(
                        selected = selectedGroup.equals(group, ignoreCase = true),
                        onClick = { selectedGroup = group },
                        label = { Text(group, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("note_group_chip_${group.lowercase()}")
                    )
                }

                AssistChip(
                    onClick = { showAddGroupDialog = true },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Add", style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("add_note_group_chip")
                )
            }

            Spacer(Modifier.height(8.dp))

            if (filteredNotes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    BalyaEmptyState(
                        title = if (notes.isEmpty()) "No notes yet" else "No matching notes",
                        description = if (notes.isEmpty()) {
                            "Capture first smiles, pediatrician tips, favorite lullabies, or everyday observations."
                        } else {
                            "Try a different search or group filter."
                        },
                        icon = Icons.Rounded.MenuBook,
                        actionLabel = if (notes.isEmpty()) "Write First Note" else null,
                        onAction = if (notes.isEmpty()) {
                            { editingNote = null; showEditor = true }
                        } else null
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredNotes, key = { it.id }) { note ->
                        val resolvedGroupLabel = remember(note.category, groups) {
                            resolveGroupDisplayName(note.category, groups)
                        }
                        val groupTint = remember(resolvedGroupLabel) {
                            noteGroupAccentColor(resolvedGroupLabel)
                        }
                        BalyaCard(
                            onClick = { editingNote = note; showEditor = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                if (resolvedGroupLabel.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = groupTint.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = resolvedGroupLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = groupTint,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { deletingNote = note },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete note",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = note.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = note.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { deletingNote = note },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete note",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                if (note.content.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = note.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { editingNote = null; showEditor = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 100.dp)
                .testTag("add_note_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Write note")
        }
    }

    if (showEditor) {
        val defaultGroup = remember(selectedGroup, groups) {
            if (selectedGroup != FILTER_ALL) selectedGroup else groups.firstOrNull().orEmpty()
        }
        NoteEditorSheet(
            initial = editingNote,
            groups = groups,
            defaultGroup = defaultGroup,
            newlyAddedGroup = lastAddedGroup,
            onConsumeNewlyAddedGroup = { lastAddedGroup = null },
            onRequestAddGroup = { showAddGroupDialog = true },
            onDismiss = { showEditor = false; lastAddedGroup = null },
            onSave = { viewModel.saveNote(it); showEditor = false; lastAddedGroup = null }
        )
    }

    if (showManageGroupsSheet) {
        ManageNoteGroupsSheet(
            groups = groups,
            notes = notes,
            onAddGroup = { showAddGroupDialog = true },
            onRenameGroup = { group -> renamingGroup = group },
            onDeleteGroup = { group -> deletingGroup = group },
            onDismiss = { showManageGroupsSheet = false }
        )
    }

    if (showAddGroupDialog) {
        NoteGroupNameDialog(
            title = "Add Group",
            confirmLabel = "Add",
            initialName = "",
            existingGroups = groups,
            excludeCurrent = null,
            onDismiss = { showAddGroupDialog = false },
            onConfirm = { newName ->
                viewModel.addNoteGroup(newName) { added ->
                    if (showEditor) {
                        lastAddedGroup = added
                    } else {
                        selectedGroup = added
                    }
                }
                showAddGroupDialog = false
            }
        )
    }

    renamingGroup?.let { oldGroup ->
        NoteGroupNameDialog(
            title = "Edit Group",
            confirmLabel = "Save",
            initialName = oldGroup,
            existingGroups = groups,
            excludeCurrent = oldGroup,
            onDismiss = { renamingGroup = null },
            onConfirm = { newName ->
                val wasSelected = selectedGroup.equals(oldGroup, ignoreCase = true)
                viewModel.renameNoteGroup(oldGroup, newName) { renamed ->
                    if (wasSelected) selectedGroup = renamed
                }
                renamingGroup = null
            }
        )
    }

    deletingGroup?.let { targetGroup ->
        val count = notes.count { it.category.equals(targetGroup, ignoreCase = true) }
        ConfirmDeleteDialog(
            title = "Remove \"$targetGroup\"?",
            message = if (count > 0) {
                "This removes the group. Your $count ${if (count == 1) "note" else "notes"} will remain safely visible under All."
            } else {
                "Remove the \"$targetGroup\" group from Notes?"
            },
            onConfirm = {
                if (selectedGroup.equals(targetGroup, ignoreCase = true)) {
                    selectedGroup = FILTER_ALL
                }
                viewModel.removeNoteGroup(targetGroup)
                deletingGroup = null
            },
            onDismiss = { deletingGroup = null }
        )
    }

    deletingNote?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete note?",
            message = "Delete \"${target.title}\" permanently?",
            onConfirm = { viewModel.deleteNote(target); deletingNote = null },
            onDismiss = { deletingNote = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditorSheet(
    initial: NoteEntity?,
    groups: List<String>,
    defaultGroup: String,
    newlyAddedGroup: String?,
    onConsumeNewlyAddedGroup: () -> Unit,
    onRequestAddGroup: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (NoteEntity) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var content by remember { mutableStateOf(initial?.content.orEmpty()) }
    var selectedGroup by remember {
        mutableStateOf(
            if (initial != null) resolveGroupDisplayName(initial.category, groups)
            else defaultGroup
        )
    }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(newlyAddedGroup) {
        if (!newlyAddedGroup.isNullOrBlank()) {
            selectedGroup = newlyAddedGroup
            onConsumeNewlyAddedGroup()
        }
    }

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
                text = if (initial == null) "New Note" else "Edit Note",
                style = MaterialTheme.typography.headlineMedium
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it; error = null },
                label = { Text("Title *") },
                placeholder = { Text("e.g. First social smile!") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("note_title_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Group",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    groups.forEach { group ->
                        val isSelected = selectedGroup.equals(group, ignoreCase = true)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedGroup = if (isSelected) "" else group
                            },
                            label = { Text(group, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                    AssistChip(
                        onClick = onRequestAddGroup,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("New Group", style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("Description") },
                placeholder = { Text("Write your note or memory...") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("note_content_input")
            )

            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    if (title.isBlank()) {
                        error = "Please enter a note title."
                        return@Button
                    }
                    val now = System.currentTimeMillis()
                    onSave(
                        NoteEntity(
                            id = initial?.id ?: 0L,
                            title = title.trim(),
                            content = content.trim(),
                            category = selectedGroup.trim(),
                            associatedDateMillis = null,
                            createdAtMillis = initial?.createdAtMillis ?: now,
                            updatedAtMillis = now
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_note_button")
            ) {
                Text("Save Note")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageNoteGroupsSheet(
    groups: List<String>,
    notes: List<NoteEntity>,
    onAddGroup: () -> Unit,
    onRenameGroup: (String) -> Unit,
    onDeleteGroup: (String) -> Unit,
    onDismiss: () -> Unit
) {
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
                Text("Manage Groups", style = MaterialTheme.typography.headlineMedium)
                FilledTonalButton(
                    onClick = onAddGroup,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("manage_add_group_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Group")
                }
            }

            if (groups.isEmpty()) {
                BalyaCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Text(
                        text = "No groups yet. Tap \"Add Group\" to organize your notes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                groups.forEach { group ->
                    val count = notes.count { it.category.equals(group, ignoreCase = true) }
                    val tint = noteGroupAccentColor(group)
                    BalyaCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(tint)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$count ${if (count == 1) "note" else "notes"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onRenameGroup(group) },
                                modifier = Modifier.testTag("edit_note_group_${group.lowercase()}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit $group",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteGroup(group) },
                                modifier = Modifier.testTag("delete_note_group_${group.lowercase()}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove $group",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteGroupNameDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    existingGroups: List<String>,
    excludeCurrent: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Group Name") },
                    placeholder = { Text("e.g. Recipes, Funny Quotes, Visits") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("note_group_name_input")
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    when {
                        trimmed.isBlank() -> error = "Please enter a group name."
                        trimmed.equals("All", ignoreCase = true) -> error = "\"All\" is reserved."
                        existingGroups.any {
                            it.equals(trimmed, ignoreCase = true) &&
                                (excludeCurrent == null || !it.equals(excludeCurrent, ignoreCase = true))
                        } -> error = "A group with this name already exists."
                        else -> onConfirm(trimmed)
                    }
                },
                modifier = Modifier.testTag("confirm_note_group_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun resolveGroupDisplayName(rawCategory: String, groups: List<String>): String {
    val trimmed = rawCategory.trim()
    if (trimmed.isBlank()) return ""
    val match = groups.firstOrNull { it.equals(trimmed, ignoreCase = true) }
    return match ?: trimmed.lowercase().replaceFirstChar { it.uppercase() }
}

private fun noteGroupAccentColor(groupName: String): Color {
    return when (groupName.trim().uppercase()) {
        "GENERAL" -> AccentSage
        "HEALTH" -> AccentSlateBlue
        "MILESTONES" -> AccentTerracotta
        "OTHER" -> AccentAmberOchre
        else -> {
            val palette = listOf(
                AccentSage,
                AccentSlateBlue,
                AccentTerracotta,
                AccentAmberOchre,
                AccentPlumDust,
                AccentOliveSoft
            )
            palette[abs(groupName.lowercase().hashCode()) % palette.size]
        }
    }
}
