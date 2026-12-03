package com.example.ui.track

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.DoctorVisitEntity
import com.example.data.db.FeedingEntity
import com.example.data.db.SleepEntity
import com.example.data.db.SymptomEntity
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.Formatters
import com.example.viewmodel.BalyaViewModel
import java.util.Calendar

// ------------------------- FEEDING TRACKER -------------------------

@Composable
fun FeedingModule(viewModel: BalyaViewModel) {
    val feedings by viewModel.feedings.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<FeedingEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<FeedingEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (feedings.isEmpty()) {
                item {
                    BalyaEmptyState(
                        title = "No feedings logged yet",
                        description = "Record breastfeeding sessions, bottle feeds (ml), or solid meals with timestamps.",
                        icon = Icons.Rounded.Restaurant,
                        actionLabel = "Log Feeding",
                        onAction = { editing = null; showEditor = true }
                    )
                }
            } else {
                items(feedings, key = { it.id }) { feed ->
                    val label = when (feed.type) {
                        "BREAST_LEFT" -> "Nursing · Left"
                        "BREAST_RIGHT" -> "Nursing · Right"
                        "BOTTLE" -> "Bottle Feed"
                        else -> "Solid Meal"
                    }
                    val detail = buildList {
                        feed.amountMl?.let { add("${it.toInt()} ml") }
                        feed.durationMinutes?.let { add("${it} min") }
                        if (feed.foodDescription.isNotBlank()) add(feed.foodDescription)
                    }.joinToString(" · ")

                    BalyaCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(AccentAmberOchre.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Restaurant, contentDescription = null, tint = AccentAmberOchre, modifier = Modifier.size(19.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.titleSmall)
                                if (detail.isNotBlank()) {
                                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Text(Formatters.formatDateTime(feed.timestamp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (feed.notes.isNotBlank()) {
                                    Text(feed.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { editing = feed; showEditor = true }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit feeding", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { deleting = feed }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete feeding", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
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
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 100.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add feeding")
        }
    }

    if (showEditor) {
        FeedingEditorSheet(
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = { viewModel.saveFeeding(it); showEditor = false }
        )
    }

    deleting?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete feeding entry?",
            message = "Remove this feeding log?",
            onConfirm = { viewModel.deleteFeeding(target); deleting = null },
            onDismiss = { deleting = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedingEditorSheet(
    initial: FeedingEntity?,
    onDismiss: () -> Unit,
    onSave: (FeedingEntity) -> Unit
) {
    var type by remember { mutableStateOf(initial?.type ?: "BOTTLE") }
    var amountText by remember { mutableStateOf(initial?.amountMl?.toInt()?.toString().orEmpty()) }
    var durationText by remember { mutableStateOf(initial?.durationMinutes?.toString().orEmpty()) }
    var foodDesc by remember { mutableStateOf(initial?.foodDescription.orEmpty()) }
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
            Text(if (initial == null) "Log Feeding" else "Edit Feeding", style = MaterialTheme.typography.headlineMedium)

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("BREAST_LEFT" to "Left", "BREAST_RIGHT" to "Right", "BOTTLE" to "Bottle", "SOLIDS" to "Solids").forEach { (k, l) ->
                    FilterChip(selected = type == k, onClick = { type = k }, label = { Text(l, style = MaterialTheme.typography.labelSmall) }, modifier = Modifier.weight(1f))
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

            if (type == "BOTTLE") {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (ml)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (type == "BREAST_LEFT" || type == "BREAST_RIGHT") {
                OutlinedTextField(
                    value = durationText,
                    onValueChange = { durationText = it },
                    label = { Text("Duration (minutes)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (type == "SOLIDS") {
                OutlinedTextField(
                    value = foodDesc,
                    onValueChange = { foodDesc = it },
                    label = { Text("Food Description") },
                    placeholder = { Text("e.g. Ragi porridge, mashed banana, khichdi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes") },
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    onSave(
                        FeedingEntity(
                            id = initial?.id ?: 0L,
                            type = type,
                            amountMl = amountText.toDoubleOrNull(),
                            durationMinutes = durationText.toIntOrNull(),
                            foodDescription = foodDesc.trim(),
                            timestamp = timestamp,
                            notes = notes.trim()
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Save Feeding")
            }
        }
    }
}

// ------------------------- SLEEP TRACKER -------------------------

@Composable
fun SleepModule(viewModel: BalyaViewModel) {
    val sleeps by viewModel.sleeps.collectAsStateWithLifecycle()
    val activeSleep = remember(sleeps) { sleeps.firstOrNull { it.endTimeMillis == null } }
    var editing by remember { mutableStateOf<SleepEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<SleepEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                BalyaCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = if (activeSleep != null) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.surfaceContainerLowest
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeSleep != null) "Baby is sleeping" else "Sleep Timer",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (activeSleep != null) "Started at ${Formatters.formatTime(activeSleep.startTimeMillis)}"
                                else "Start live timer or add a manual sleep log",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (activeSleep != null) {
                            Button(
                                onClick = { viewModel.stopActiveSleep(activeSleep) },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Wake Up")
                            }
                        } else {
                            FilledTonalButton(
                                onClick = { viewModel.startSleepNow() },
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Start Sleep")
                            }
                        }
                    }
                }
            }

            if (sleeps.isEmpty()) {
                item {
                    BalyaEmptyState(
                        title = "No sleep sessions logged",
                        description = "Track naps and night-time sleep durations to observe healthy sleep rhythms.",
                        icon = Icons.Rounded.Bedtime
                    )
                }
            } else {
                items(sleeps, key = { it.id }) { s ->
                    val durationStr = if (s.endTimeMillis != null) {
                        val mins = ((s.endTimeMillis - s.startTimeMillis) / 60_000L).toInt().coerceAtLeast(1)
                        Formatters.formatDurationMinutes(mins)
                    } else "In progress"
                    BalyaCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(AccentPlumDust.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = AccentPlumDust, modifier = Modifier.size(19.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("$durationStr · ${s.quality.lowercase().replaceFirstChar { it.uppercase() }}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${Formatters.formatDateTime(s.startTimeMillis)}" +
                                        (s.endTimeMillis?.let { " – ${Formatters.formatTime(it)}" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (s.notes.isNotBlank()) {
                                    Text(s.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { editing = s; showEditor = true }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit sleep", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { deleting = s }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete sleep", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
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
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 100.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add manual sleep log")
        }
    }

    if (showEditor) {
        SleepEditorSheet(
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = { viewModel.saveSleep(it); showEditor = false }
        )
    }

    deleting?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete sleep log?",
            message = "Remove this sleep session?",
            onConfirm = { viewModel.deleteSleep(target); deleting = null },
            onDismiss = { deleting = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepEditorSheet(
    initial: SleepEntity?,
    onDismiss: () -> Unit,
    onSave: (SleepEntity) -> Unit
) {
    var startMillis by remember { mutableLongStateOf(initial?.startTimeMillis ?: (System.currentTimeMillis() - 3_600_000L)) }
    var endMillis by remember { mutableLongStateOf(initial?.endTimeMillis ?: System.currentTimeMillis()) }
    var quality by remember { mutableStateOf(initial?.quality ?: "PEACEFUL") }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(if (initial == null) "Log Sleep" else "Edit Sleep", style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("PEACEFUL" to "Peaceful", "NAP" to "Nap", "RESTLESS" to "Restless").forEach { (k, l) ->
                    FilterChip(selected = quality == k, onClick = { quality = k }, label = { Text(l) }, modifier = Modifier.weight(1f))
                }
            }
            BalyaDateField("Date", startMillis, { newDate ->
                val diff = endMillis - startMillis
                startMillis = newDate
                endMillis = newDate + diff.coerceAtLeast(600_000L)
            })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BalyaTimeField("Start Time", startMillis, { h, m ->
                    val cal = Calendar.getInstance().apply { timeInMillis = startMillis; set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m) }
                    startMillis = cal.timeInMillis
                }, modifier = Modifier.weight(1f))
                BalyaTimeField("End Time", endMillis, { h, m ->
                    val cal = Calendar.getInstance().apply { timeInMillis = endMillis; set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m) }
                    endMillis = cal.timeInMillis
                }, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    val safeEnd = if (endMillis < startMillis) startMillis + 1_800_000L else endMillis
                    onSave(SleepEntity(id = initial?.id ?: 0L, startTimeMillis = startMillis, endTimeMillis = safeEnd, quality = quality, notes = notes.trim()))
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Save Sleep") }
        }
    }
}

// ------------------------- SYMPTOMS & ILLNESS TRACKER -------------------------

@Composable
fun SymptomModule(viewModel: BalyaViewModel) {
    val symptoms by viewModel.symptoms.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<SymptomEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<SymptomEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (symptoms.isEmpty()) {
                item {
                    BalyaEmptyState(
                        title = "No symptoms logged",
                        description = "Record fever readings (°C), cough, cold, rash, or teething symptoms with timestamps for your pediatrician.",
                        icon = Icons.Rounded.Thermostat,
                        actionLabel = "Log Symptom",
                        onAction = { editing = null; showEditor = true }
                    )
                }
            } else {
                items(symptoms, key = { it.id }) { item ->
                    BalyaCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.errorContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Thermostat, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.symptomName, style = MaterialTheme.typography.titleSmall)
                                val temp = item.temperatureC?.let { " · %.1f°C".format(it) }.orEmpty()
                                Text("${item.severity.lowercase().replaceFirstChar { it.uppercase() }}$temp", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                Text(Formatters.formatDateTime(item.timestamp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (item.notes.isNotBlank()) {
                                    Text(item.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { editing = item; showEditor = true }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit symptom", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { deleting = item }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete symptom", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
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
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 100.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add symptom")
        }
    }

    if (showEditor) {
        SymptomEditorSheet(
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = { viewModel.saveSymptom(it); showEditor = false }
        )
    }

    deleting?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete symptom?",
            message = "Remove ${target.symptomName} from logs?",
            onConfirm = { viewModel.deleteSymptom(target); deleting = null },
            onDismiss = { deleting = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SymptomEditorSheet(
    initial: SymptomEntity?,
    onDismiss: () -> Unit,
    onSave: (SymptomEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial?.symptomName.orEmpty()) }
    var severity by remember { mutableStateOf(initial?.severity ?: "MILD") }
    var tempText by remember { mutableStateOf(initial?.temperatureC?.toString().orEmpty()) }
    var timestamp by remember { mutableLongStateOf(initial?.timestamp ?: System.currentTimeMillis()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(if (initial == null) "Log Symptom" else "Edit Symptom", style = MaterialTheme.typography.headlineMedium)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = { Text("Symptom / Illness *") },
                placeholder = { Text("e.g. Mild fever, Cold, Teething, Rash") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("MILD" to "Mild", "MODERATE" to "Moderate", "SEVERE" to "Severe").forEach { (k, l) ->
                    FilterChip(selected = severity == k, onClick = { severity = k }, label = { Text(l) }, modifier = Modifier.weight(1f))
                }
            }
            OutlinedTextField(
                value = tempText,
                onValueChange = { tempText = it },
                label = { Text("Temperature (°C, optional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BalyaDateField("Date", timestamp, { timestamp = it }, modifier = Modifier.weight(1f))
                BalyaTimeField("Time", timestamp, { h, m ->
                    val cal = Calendar.getInstance().apply { timeInMillis = timestamp; set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m) }
                    timestamp = cal.timeInMillis
                }, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                onClick = {
                    if (name.isBlank()) { error = "Please enter the symptom."; return@Button }
                    onSave(
                        SymptomEntity(
                            id = initial?.id ?: 0L,
                            symptomName = name.trim(),
                            severity = severity,
                            temperatureC = tempText.toDoubleOrNull(),
                            timestamp = timestamp,
                            notes = notes.trim()
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Save Symptom") }
        }
    }
}

// ------------------------- DOCTOR VISITS -------------------------

@Composable
fun DoctorVisitModule(viewModel: BalyaViewModel) {
    val visits by viewModel.doctorVisits.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<DoctorVisitEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<DoctorVisitEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (visits.isEmpty()) {
                item {
                    BalyaEmptyState(
                        title = "No doctor visits recorded",
                        description = "Keep pediatrician consultations, diagnoses, prescriptions, and follow-up dates organized offline.",
                        icon = Icons.Rounded.LocalHospital,
                        actionLabel = "Add Doctor Visit",
                        onAction = { editing = null; showEditor = true }
                    )
                }
            } else {
                items(visits, key = { it.id }) { visit ->
                    BalyaCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(visit.doctorName, style = MaterialTheme.typography.titleMedium)
                                    if (visit.clinicName.isNotBlank()) {
                                        Text(visit.clinicName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Text(Formatters.formatDate(visit.visitDateMillis), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("Reason: ${visit.reason}", style = MaterialTheme.typography.bodyMedium)
                            if (visit.diagnosis.isNotBlank()) {
                                Text("Diagnosis: ${visit.diagnosis}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (visit.prescription.isNotBlank()) {
                                Text("Prescription: ${visit.prescription}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            visit.followUpDateMillis?.let { fu ->
                                Spacer(Modifier.height(4.dp))
                                Text("Follow-up: ${Formatters.formatDate(fu)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                IconButton(onClick = { editing = visit; showEditor = true }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit visit", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { deleting = visit }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete visit", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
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
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 100.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add doctor visit")
        }
    }

    if (showEditor) {
        DoctorVisitEditorSheet(
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = { viewModel.saveDoctorVisit(it); showEditor = false }
        )
    }

    deleting?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete doctor visit?",
            message = "Remove consultation with ${target.doctorName}?",
            onConfirm = { viewModel.deleteDoctorVisit(target); deleting = null },
            onDismiss = { deleting = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DoctorVisitEditorSheet(
    initial: DoctorVisitEntity?,
    onDismiss: () -> Unit,
    onSave: (DoctorVisitEntity) -> Unit
) {
    var doctor by remember { mutableStateOf(initial?.doctorName.orEmpty()) }
    var clinic by remember { mutableStateOf(initial?.clinicName.orEmpty()) }
    var reason by remember { mutableStateOf(initial?.reason.orEmpty()) }
    var diagnosis by remember { mutableStateOf(initial?.diagnosis.orEmpty()) }
    var prescription by remember { mutableStateOf(initial?.prescription.orEmpty()) }
    var visitDate by remember { mutableLongStateOf(initial?.visitDateMillis ?: System.currentTimeMillis()) }
    var followUpDate by remember { mutableStateOf(initial?.followUpDateMillis) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(if (initial == null) "Add Doctor Visit" else "Edit Doctor Visit", style = MaterialTheme.typography.headlineMedium)
            OutlinedTextField(value = doctor, onValueChange = { doctor = it; error = null }, label = { Text("Doctor Name *") }, placeholder = { Text("e.g. Dr. Ananya Deshmukh") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = clinic, onValueChange = { clinic = it }, label = { Text("Hospital / Clinic") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = reason, onValueChange = { reason = it; error = null }, label = { Text("Reason for Visit *") }, placeholder = { Text("Monthly wellness check, vaccination...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BalyaDateField("Visit Date", visitDate, { visitDate = it }, modifier = Modifier.weight(1f))
                BalyaDateField("Follow-up Date", followUpDate, { followUpDate = it }, onClear = { followUpDate = null }, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = diagnosis, onValueChange = { diagnosis = it }, label = { Text("Diagnosis / Observations") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = prescription, onValueChange = { prescription = it }, label = { Text("Prescription / Advice") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Additional Notes") }, modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                onClick = {
                    if (doctor.isBlank() || reason.isBlank()) {
                        error = "Please enter doctor name and reason for visit."
                        return@Button
                    }
                    onSave(
                        DoctorVisitEntity(
                            id = initial?.id ?: 0L,
                            doctorName = doctor.trim(),
                            clinicName = clinic.trim(),
                            reason = reason.trim(),
                            diagnosis = diagnosis.trim(),
                            prescription = prescription.trim(),
                            visitDateMillis = visitDate,
                            followUpDateMillis = followUpDate,
                            notes = notes.trim()
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text("Save Doctor Visit") }
        }
    }
}
