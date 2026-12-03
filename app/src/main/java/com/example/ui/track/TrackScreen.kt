package com.example.ui.track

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.*
import com.example.ui.components.*
import com.example.ui.measure.MeasureModule
import com.example.ui.theme.*
import com.example.util.Formatters
import com.example.viewmodel.BalyaViewModel
import java.util.Calendar

enum class TrackTab(val label: String, val icon: ImageVector) {
    MEASURE("Measure", Icons.Rounded.Straighten),
    VACCINES("Vaccines", Icons.Rounded.Vaccines),
    MEDICINES("Medicines", Icons.Rounded.Medication),
    DIAPERS("Diapers", Icons.Rounded.WaterDrop),
    FEEDING("Feeding", Icons.Rounded.Restaurant),
    SLEEP("Sleep", Icons.Rounded.Bedtime),
    SYMPTOMS("Symptoms", Icons.Rounded.Thermostat),
    DOCTOR("Doctor", Icons.Rounded.LocalHospital)
}

@Composable
fun TrackScreen(
    viewModel: BalyaViewModel,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val profile by viewModel.babyProfile.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val customTrackers by viewModel.customTrackers.collectAsStateWithLifecycle()
    val selectedTabKey by viewModel.selectedTrackTab.collectAsStateWithLifecycle()

    val visibleBuiltInTabs = remember(settings.hiddenBuiltInTrackers) {
        TrackTab.entries.filterNot { it.name in settings.hiddenBuiltInTrackers }
    }

    var showManageSheet by remember { mutableStateOf(false) }
    var editingCustomTracker by remember { mutableStateOf<CustomTrackerEntity?>(null) }
    var showCustomTrackerEditor by remember { mutableStateOf(false) }
    var deletingCustomTracker by remember { mutableStateOf<CustomTrackerEntity?>(null) }
    var renamingBuiltInTab by remember { mutableStateOf<TrackTab?>(null) }

    // Resolve active tab (built-in or custom)
    val activeBuiltIn = remember(selectedTabKey, visibleBuiltInTabs) {
        visibleBuiltInTabs.find { it.name == selectedTabKey }
    }
    val activeCustom = remember(selectedTabKey, customTrackers) {
        if (selectedTabKey.startsWith("CUSTOM_")) {
            val id = selectedTabKey.removePrefix("CUSTOM_").toLongOrNull()
            customTrackers.find { it.id == id }
        } else null
    }

    // Fall back to first visible tracker if active tracker was removed/hidden
    LaunchedEffect(activeBuiltIn, activeCustom, visibleBuiltInTabs, customTrackers) {
        if (activeBuiltIn == null && activeCustom == null) {
            val fallback = visibleBuiltInTabs.firstOrNull()?.name
                ?: customTrackers.firstOrNull()?.let { "CUSTOM_${it.id}" }
            if (fallback != null && fallback != selectedTabKey) {
                viewModel.selectTrackTab(fallback)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        BalyaTopBar(
            profilePhotoPath = profile.profilePhotoPath,
            profileName = profile.name,
            onOpenProfile = onOpenProfile,
            onOpenSettings = onOpenSettings,
            extraActions = {
                TopBarActionButton(
                    icon = Icons.Rounded.Tune,
                    contentDescription = "Manage tracking items",
                    onClick = { showManageSheet = true },
                    modifier = Modifier.testTag("manage_trackers_button")
                )
            }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleBuiltInTabs.forEach { tab ->
                val label = settings.renamedBuiltInTrackers[tab.name] ?: tab.label
                FilterChip(
                    selected = activeBuiltIn == tab,
                    onClick = { viewModel.selectTrackTab(tab.name) },
                    leadingIcon = {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("track_tab_${tab.name.lowercase()}")
                )
            }

            customTrackers.forEach { tracker ->
                val key = "CUSTOM_${tracker.id}"
                FilterChip(
                    selected = activeCustom?.id == tracker.id,
                    onClick = { viewModel.selectTrackTab(key) },
                    leadingIcon = {
                        Icon(
                            imageVector = trackerIconForKey(tracker.iconKey),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(tracker.name, style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.testTag("track_tab_custom_${tracker.id}")
                )
            }

            AssistChip(
                onClick = { editingCustomTracker = null; showCustomTrackerEditor = true },
                leadingIcon = {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = { Text("Add", style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("add_tracking_item_chip")
            )
        }

        Spacer(Modifier.height(6.dp))

        Box(modifier = Modifier.weight(1f)) {
            when {
                activeCustom != null -> {
                    CustomTrackerModule(
                        tracker = activeCustom,
                        viewModel = viewModel,
                        onEditTracker = {
                            editingCustomTracker = activeCustom
                            showCustomTrackerEditor = true
                        },
                        onRemoveTracker = { deletingCustomTracker = activeCustom }
                    )
                }
                activeBuiltIn != null -> {
                    when (activeBuiltIn) {
                        TrackTab.MEASURE -> MeasureModule(viewModel)
                        TrackTab.VACCINES -> VaccinationModule(viewModel)
                        TrackTab.MEDICINES -> MedicineModule(viewModel)
                        TrackTab.DIAPERS -> DiaperModule(viewModel)
                        TrackTab.FEEDING -> FeedingModule(viewModel)
                        TrackTab.SLEEP -> SleepModule(viewModel)
                        TrackTab.SYMPTOMS -> SymptomModule(viewModel)
                        TrackTab.DOCTOR -> DoctorVisitModule(viewModel)
                    }
                }
                else -> {
                    Box(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                        BalyaEmptyState(
                            title = "No tracking items active",
                            description = "Add a custom tracking item or restore any built-in trackers from Manage Trackers.",
                            icon = Icons.Rounded.Tune,
                            actionLabel = "Manage Tracking Items",
                            onAction = { showManageSheet = true }
                        )
                    }
                }
            }
        }
    }

    if (showManageSheet) {
        ManageTrackersSheet(
            builtInTabs = TrackTab.entries,
            hiddenBuiltIn = settings.hiddenBuiltInTrackers,
            renamedBuiltIn = settings.renamedBuiltInTrackers,
            customTrackers = customTrackers,
            onAddCustom = {
                showManageSheet = false
                editingCustomTracker = null
                showCustomTrackerEditor = true
            },
            onEditCustom = { tracker ->
                showManageSheet = false
                editingCustomTracker = tracker
                showCustomTrackerEditor = true
            },
            onDeleteCustom = { tracker ->
                deletingCustomTracker = tracker
            },
            onRenameBuiltIn = { tab ->
                renamingBuiltInTab = tab
            },
            onHideBuiltIn = { tab, label ->
                viewModel.hideBuiltInTracker(tab.name, label)
            },
            onRestoreBuiltIn = { tab, label ->
                viewModel.restoreBuiltInTracker(tab.name, label)
            },
            onDismiss = { showManageSheet = false }
        )
    }

    if (showCustomTrackerEditor) {
        CustomTrackerEditorSheet(
            initial = editingCustomTracker,
            onDismiss = { showCustomTrackerEditor = false },
            onSave = { tracker ->
                viewModel.saveCustomTracker(tracker) { newId ->
                    viewModel.selectTrackTab("CUSTOM_$newId")
                }
                showCustomTrackerEditor = false
            }
        )
    }

    renamingBuiltInTab?.let { tab ->
        val currentLabel = settings.renamedBuiltInTrackers[tab.name] ?: tab.label
        RenameBuiltInTrackerDialog(
            tab = tab,
            currentLabel = currentLabel,
            onDismiss = { renamingBuiltInTab = null },
            onSave = { newLabel ->
                viewModel.renameBuiltInTracker(tab.name, newLabel)
                renamingBuiltInTab = null
            }
        )
    }

    deletingCustomTracker?.let { target ->
        ConfirmDeleteDialog(
            title = "Remove \"${target.name}\"?",
            message = "This permanently removes this tracking item and all of its logged entries.",
            onConfirm = {
                viewModel.deleteCustomTracker(target)
                deletingCustomTracker = null
            },
            onDismiss = { deletingCustomTracker = null }
        )
    }
}

// ------------------------- VACCINATION TRACKER -------------------------

@Composable
private fun VaccinationModule(viewModel: BalyaViewModel) {
    val vaccinations by viewModel.vaccinations.collectAsStateWithLifecycle()
    val profile by viewModel.babyProfile.collectAsStateWithLifecycle()
    var filterMode by remember { mutableIntStateOf(0) } // 0=All, 1=Pending, 2=Completed
    var editing by remember { mutableStateOf<VaccinationEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<VaccinationEntity?>(null) }

    val filtered = remember(vaccinations, filterMode) {
        when (filterMode) {
            1 -> vaccinations.filter { !it.isCompleted }
            2 -> vaccinations.filter { it.isCompleted }
            else -> vaccinations
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("All (${vaccinations.size})", "Pending", "Done").forEachIndexed { idx, lbl ->
                            AssistChip(
                                onClick = { filterMode = idx },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (filterMode == idx) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerLow
                                )
                            )
                        }
                    }
                    if (vaccinations.isEmpty()) {
                        TextButton(onClick = { viewModel.generateIapSchedule() }) {
                            Text("Load IAP India")
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    BalyaEmptyState(
                        title = "No vaccinations here",
                        description = if (profile.dateOfBirthMillis != null) {
                            "Add a vaccination manually or load the Indian Academy of Pediatrics (IAP) schedule calculated from your baby's birth date."
                        } else {
                            "Add a vaccination record, or set your baby's Date of Birth in Settings to auto-load the IAP India schedule."
                        },
                        icon = Icons.Rounded.Vaccines,
                        actionLabel = if (vaccinations.isEmpty() && profile.dateOfBirthMillis != null) "Load IAP Schedule" else "Add Vaccination",
                        onAction = {
                            if (vaccinations.isEmpty() && profile.dateOfBirthMillis != null) {
                                viewModel.generateIapSchedule()
                            } else {
                                editing = null
                                showEditor = true
                            }
                        }
                    )
                }
            } else {
                items(filtered, key = { it.id }) { vac ->
                    BalyaCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Checkbox(
                                checked = vac.isCompleted,
                                onCheckedChange = { viewModel.toggleVaccinationCompleted(vac) }
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = vac.vaccineName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        color = if (vac.isCompleted) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = if (vac.isCompleted) "Completed" else "Pending",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (vac.isCompleted) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = vac.doseNumber,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                vac.nextDueDateMillis?.let { due ->
                                    Text(
                                        text = "Due: ${Formatters.formatDate(due)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                vac.administeredDateMillis?.let { given ->
                                    Text(
                                        text = "Given: ${Formatters.formatDate(given)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (vac.centreOrDoctor.isNotBlank()) {
                                    Text(
                                        text = "Centre/Doctor: ${vac.centreOrDoctor}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (vac.notes.isNotBlank()) {
                                    Text(
                                        text = vac.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    IconButton(onClick = { editing = vac; showEditor = true }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit vaccination", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { deleting = vac }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete vaccination", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { editing = null; showEditor = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 100.dp)
                .testTag("add_vaccine_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add vaccination")
        }
    }

    if (showEditor) {
        VaccinationEditorSheet(
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = {
                viewModel.saveVaccination(it)
                showEditor = false
            }
        )
    }

    deleting?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete vaccination?",
            message = "Remove ${target.vaccineName} (${target.doseNumber}) from your records?",
            onConfirm = { viewModel.deleteVaccination(target); deleting = null },
            onDismiss = { deleting = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaccinationEditorSheet(
    initial: VaccinationEntity?,
    onDismiss: () -> Unit,
    onSave: (VaccinationEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial?.vaccineName.orEmpty()) }
    var dose by remember { mutableStateOf(initial?.doseNumber ?: "Dose 1") }
    var administeredDate by remember { mutableStateOf<Long?>(initial?.administeredDateMillis) }
    var nextDueDate by remember { mutableStateOf<Long?>(initial?.nextDueDateMillis ?: System.currentTimeMillis()) }
    var centre by remember { mutableStateOf(initial?.centreOrDoctor.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var isCompleted by remember { mutableStateOf(initial?.isCompleted ?: false) }
    var reminderEnabled by remember { mutableStateOf(initial?.reminderEnabled ?: true) }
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
            Text(if (initial == null) "Add Vaccination" else "Edit Vaccination", style = MaterialTheme.typography.headlineMedium)

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = { Text("Vaccine Name *") },
                placeholder = { Text("e.g. Pentavalent, BCG, MMR") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = dose,
                onValueChange = { dose = it },
                label = { Text("Dose Number") },
                placeholder = { Text("e.g. Birth Dose, Dose 1, Booster") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Completed", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = isCompleted,
                    onCheckedChange = {
                        isCompleted = it
                        if (it && administeredDate == null) administeredDate = System.currentTimeMillis()
                    }
                )
            }

            BalyaDateField(
                label = "Date Administered",
                selectedMillis = administeredDate,
                onDateSelected = { administeredDate = it },
                onClear = { administeredDate = null }
            )

            BalyaDateField(
                label = "Next Due Date",
                selectedMillis = nextDueDate,
                onDateSelected = { nextDueDate = it },
                onClear = { nextDueDate = null }
            )

            OutlinedTextField(
                value = centre,
                onValueChange = { centre = it },
                label = { Text("Vaccination Centre / Doctor") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (batch no., reactions...)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Reminder Notification", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(
                onClick = {
                    if (name.isBlank()) {
                        error = "Please enter the vaccine name."
                        return@Button
                    }
                    onSave(
                        VaccinationEntity(
                            id = initial?.id ?: 0L,
                            vaccineName = name.trim(),
                            doseNumber = dose.trim().ifBlank { "Dose 1" },
                            administeredDateMillis = administeredDate,
                            nextDueDateMillis = nextDueDate,
                            centreOrDoctor = centre.trim(),
                            notes = notes.trim(),
                            isCompleted = isCompleted,
                            reminderEnabled = reminderEnabled,
                            createdAt = initial?.createdAt ?: System.currentTimeMillis()
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Save Vaccination")
            }
        }
    }
}

// ------------------------- MEDICINE TRACKER -------------------------

@Composable
private fun MedicineModule(viewModel: BalyaViewModel) {
    val medicines by viewModel.medicines.collectAsStateWithLifecycle()
    val logs by viewModel.medicineLogs.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<MedicineEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deletingMed by remember { mutableStateOf<MedicineEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (medicines.isEmpty()) {
                item {
                    BalyaEmptyState(
                        title = "No medicines tracked",
                        description = "Add vitamin drops, prescribed syrups, or supplements with dosage, schedule, reminders, and administration history.",
                        icon = Icons.Rounded.Medication,
                        actionLabel = "Add Medicine",
                        onAction = { editing = null; showEditor = true }
                    )
                }
            } else {
                items(medicines, key = { it.id }) { med ->
                    val medLogs = remember(logs, med.id) { logs.filter { it.medicineId == med.id }.take(4) }
                    BalyaCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(med.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${med.dosage} · ${med.frequency}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { viewModel.logMedicineDose(med) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Log Dose")
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            val dateSpan = buildString {
                                append("From ${Formatters.formatDate(med.startDateMillis)}")
                                med.endDateMillis?.let { append(" to ${Formatters.formatDate(it)}") }
                                med.reminderTimeMinutes?.takeIf { med.reminderEnabled }?.let {
                                    append(" · Reminder ${Formatters.formatReminderTime(it)}")
                                }
                            }
                            Text(dateSpan, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (med.notes.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(med.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }

                            if (medLogs.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Spacer(Modifier.height(8.dp))
                                Text("Recent Administration History", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                medLogs.forEach { log ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${Formatters.formatDateTime(log.timestamp)} · ${log.dosageGiven}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        IconButton(
                                            onClick = { viewModel.deleteMedicineLog(log) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Delete dose log", modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(onClick = { editing = med; showEditor = true }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit medicine", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { deletingMed = med }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete medicine", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { editing = null; showEditor = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 100.dp)
                .testTag("add_medicine_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add medicine")
        }
    }

    if (showEditor) {
        MedicineEditorSheet(
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = { viewModel.saveMedicine(it); showEditor = false }
        )
    }

    deletingMed?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete medicine?",
            message = "Remove ${target.name} from your medication tracker?",
            onConfirm = { viewModel.deleteMedicine(target); deletingMed = null },
            onDismiss = { deletingMed = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MedicineEditorSheet(
    initial: MedicineEntity?,
    onDismiss: () -> Unit,
    onSave: (MedicineEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var dosage by remember { mutableStateOf(initial?.dosage.orEmpty()) }
    var frequency by remember { mutableStateOf(initial?.frequency ?: "Once daily") }
    var startDate by remember { mutableLongStateOf(initial?.startDateMillis ?: System.currentTimeMillis()) }
    var endDate by remember { mutableStateOf(initial?.endDateMillis) }
    var reminderMinutes by remember { mutableIntStateOf(initial?.reminderTimeMinutes ?: 540) }
    var reminderEnabled by remember { mutableStateOf(initial?.reminderEnabled ?: true) }
    var isActive by remember { mutableStateOf(initial?.isActive ?: true) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    val reminderTimeMillis = remember(reminderMinutes) {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, reminderMinutes / 60)
            set(Calendar.MINUTE, reminderMinutes % 60)
        }.timeInMillis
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
            Text(if (initial == null) "Add Medicine" else "Edit Medicine", style = MaterialTheme.typography.headlineMedium)

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = { Text("Medicine Name *") },
                placeholder = { Text("e.g. Vitamin D3 Drops") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = dosage,
                    onValueChange = { dosage = it },
                    label = { Text("Dosage") },
                    placeholder = { Text("e.g. 0.5 ml") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = frequency,
                    onValueChange = { frequency = it },
                    label = { Text("Frequency") },
                    placeholder = { Text("e.g. Twice daily") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BalyaDateField(
                    label = "Start Date",
                    selectedMillis = startDate,
                    onDateSelected = { startDate = it },
                    modifier = Modifier.weight(1f)
                )
                BalyaDateField(
                    label = "End Date",
                    selectedMillis = endDate,
                    onDateSelected = { endDate = it },
                    onClear = { endDate = null },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Daily Reminder", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
            }
            if (reminderEnabled) {
                BalyaTimeField(
                    label = "Reminder Time",
                    timeMillis = reminderTimeMillis,
                    onTimeSelected = { h, m -> reminderMinutes = h * 60 + m }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Currently Active", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = isActive, onCheckedChange = { isActive = it })
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (after food, doctor instructions...)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(
                onClick = {
                    if (name.isBlank()) {
                        error = "Please enter the medicine name."
                        return@Button
                    }
                    onSave(
                        MedicineEntity(
                            id = initial?.id ?: 0L,
                            name = name.trim(),
                            dosage = dosage.trim().ifBlank { "1 dose" },
                            frequency = frequency.trim().ifBlank { "Once daily" },
                            startDateMillis = startDate,
                            endDateMillis = endDate,
                            reminderTimeMinutes = reminderMinutes,
                            reminderEnabled = reminderEnabled,
                            notes = notes.trim(),
                            isActive = isActive,
                            createdAt = initial?.createdAt ?: System.currentTimeMillis()
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Save Medicine")
            }
        }
    }
}

// ------------------------- DIAPER TRACKER -------------------------

@Composable
private fun DiaperModule(viewModel: BalyaViewModel) {
    val diapers by viewModel.diapers.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<DiaperEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<DiaperEntity?>(null) }

    val todayStart = remember { Formatters.startOfDay(System.currentTimeMillis()) }
    val todayDiapers = remember(diapers) { diapers.filter { it.timestamp >= todayStart } }
    val wetToday = todayDiapers.count { it.type == "WET" }
    val dirtyToday = todayDiapers.count { it.type == "DIRTY" }
    val mixedToday = todayDiapers.count { it.type == "MIXED" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1-Tap Quick Diaper Logger
        item {
            BalyaCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Quick Log Diaper", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Today: $wetToday wet · $dirtyToday dirty · $mixedToday mixed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickDiaperButton(
                            label = "Wet",
                            color = AccentSlateBlue,
                            onClick = { viewModel.saveDiaper(DiaperEntity(type = "WET")) },
                            modifier = Modifier.weight(1f).testTag("quick_diaper_wet")
                        )
                        QuickDiaperButton(
                            label = "Dirty",
                            color = AccentAmberOchre,
                            onClick = { viewModel.saveDiaper(DiaperEntity(type = "DIRTY")) },
                            modifier = Modifier.weight(1f).testTag("quick_diaper_dirty")
                        )
                        QuickDiaperButton(
                            label = "Mixed",
                            color = AccentTerracotta,
                            onClick = { viewModel.saveDiaper(DiaperEntity(type = "MIXED")) },
                            modifier = Modifier.weight(1f).testTag("quick_diaper_mixed")
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = { editing = null; showEditor = true },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Log with custom time or note")
                    }
                }
            }
        }

        if (diapers.isEmpty()) {
            item {
                BalyaEmptyState(
                    title = "No diaper changes logged",
                    description = "Tap Wet, Dirty, or Mixed above to log a diaper change in one click.",
                    icon = Icons.Rounded.WaterDrop
                )
            }
        } else {
            items(diapers, key = { it.id }) { item ->
                val (label, accent) = when (item.type) {
                    "WET" -> "Wet Diaper" to AccentSlateBlue
                    "DIRTY" -> "Dirty Diaper" to AccentAmberOchre
                    else -> "Mixed Diaper" to AccentTerracotta
                }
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
                            Icon(Icons.Rounded.WaterDrop, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.titleSmall)
                            Text(Formatters.formatDateTime(item.timestamp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (item.notes.isNotBlank()) {
                                Text(item.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { editing = item; showEditor = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit diaper", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { deleting = item }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete diaper", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        DiaperEditorSheet(
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = { viewModel.saveDiaper(it); showEditor = false }
        )
    }

    deleting?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete diaper entry?",
            message = "Remove this diaper log from ${Formatters.formatDateTime(target.timestamp)}?",
            onConfirm = { viewModel.deleteDiaper(target); deleting = null },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
private fun QuickDiaperButton(
    label: String,
    color: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.14f),
        modifier = modifier.height(52.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = color
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiaperEditorSheet(
    initial: DiaperEntity?,
    onDismiss: () -> Unit,
    onSave: (DiaperEntity) -> Unit
) {
    var type by remember { mutableStateOf(initial?.type ?: "WET") }
    var timestamp by remember { mutableLongStateOf(initial?.timestamp ?: System.currentTimeMillis()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(if (initial == null) "Log Diaper" else "Edit Diaper", style = MaterialTheme.typography.headlineMedium)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("WET" to "Wet", "DIRTY" to "Dirty", "MIXED" to "Mixed").forEach { (key, lbl) ->
                    FilterChip(
                        selected = type == key,
                        onClick = { type = key },
                        label = { Text(lbl) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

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
                placeholder = { Text("Rash cream applied, consistency...") },
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    onSave(DiaperEntity(id = initial?.id ?: 0L, type = type, timestamp = timestamp, notes = notes.trim()))
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Save Diaper")
            }
        }
    }
}
