package com.example.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.example.data.db.*
import com.example.data.preferences.AppSettings
import com.example.data.preferences.DEFAULT_NOTE_GROUPS
import com.example.data.preferences.SettingsDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SafBackupState(
    val folderUri: String? = null,
    val folderName: String? = null,
    val lastBackupTimestamp: Long = 0L,
    val lastBackupDate: String? = null,
    val promptBackupOnOpen: Boolean = true
) {
    val hasFolder: Boolean get() = !folderUri.isNullOrBlank()
}

data class SafBackupResult(
    val fileName: String,
    val itemCount: Int,
    val bytesWritten: Long
)

data class SafRestoreResult(
    val restoredItemCount: Int,
    val summaryDetail: String
)

/**
 * Zero-permission, offline-first local Backup & Restore engine using Android's
 * Storage Access Framework (SAF) and DocumentFile.
 *
 * - Persists folder URI, human-readable folder name, last backup timestamp/date,
 *   and promptBackupOnOpen preference in SharedPreferences.
 * - Writes non-overwriting, date-tagged UTF-8 JSON files: balya_backup_YYYYMMDD.json
 *   (appending _1, _2, ... when a file already exists).
 * - Restores safely with fresh auto-generated IDs to prevent collisions.
 */
class SafBackupManager(
    private val context: Context,
    private val dao: BalyaDao,
    private val settingsStore: SettingsDataStore
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<SafBackupState> = _state.asStateFlow()

    private fun readState(): SafBackupState = SafBackupState(
        folderUri = prefs.getString(KEY_FOLDER_URI, null),
        folderName = prefs.getString(KEY_FOLDER_NAME, null),
        lastBackupTimestamp = prefs.getLong(KEY_LAST_BACKUP_TIMESTAMP, 0L),
        lastBackupDate = prefs.getString(KEY_LAST_BACKUP_DATE, null),
        promptBackupOnOpen = prefs.getBoolean(KEY_PROMPT_ON_OPEN, true)
    )

    private fun refreshState() {
        _state.value = readState()
    }

    fun setPromptBackupOnOpen(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PROMPT_ON_OPEN, enabled).apply()
        refreshState()
    }

    fun defaultExportFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val tag = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMillis))
        return "${FILE_PREFIX}_backup_$tag.json"
    }

    fun todayDateKey(nowMillis: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))

    suspend fun saveBackupFolder(treeUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            }

            val dir = DocumentFile.fromTreeUri(context, treeUri)
                ?: throw IllegalStateException("Unable to access the selected folder.")
            if (!dir.canWrite()) {
                throw IllegalStateException("Selected folder is not writable. Please pick another folder.")
            }

            val displayName = resolveFolderDisplayName(treeUri, dir)
            prefs.edit()
                .putString(KEY_FOLDER_URI, treeUri.toString())
                .putString(KEY_FOLDER_NAME, displayName)
                .apply()
            refreshState()
            displayName
        }
    }

    suspend fun runDailyAutoBackupIfNeeded(): Result<SafBackupResult>? = withContext(Dispatchers.IO) {
        val current = readState()
        val uriStr = current.folderUri ?: return@withContext null
        val today = todayDateKey()
        if (current.lastBackupDate == today) return@withContext null
        backupToSavedFolderInternal(Uri.parse(uriStr))
    }

    suspend fun backupToSavedFolder(): Result<SafBackupResult> = withContext(Dispatchers.IO) {
        val uriStr = readState().folderUri
            ?: return@withContext Result.failure(IllegalStateException("No backup folder selected."))
        backupToSavedFolderInternal(Uri.parse(uriStr))
    }

    private suspend fun backupToSavedFolderInternal(treeUri: Uri): Result<SafBackupResult> =
        runCatching {
            val dir = DocumentFile.fromTreeUri(context, treeUri)
                ?: throw IllegalStateException("Backup folder is no longer accessible. Please select it again.")
            if (!dir.exists() || !dir.canWrite()) {
                throw IllegalStateException("Cannot write to backup folder. Please re-select the folder.")
            }

            val now = System.currentTimeMillis()
            val (json, itemCount) = buildBackupJson(now)
            val bytes = json.toString(2).toByteArray(Charsets.UTF_8)

            val fileName = resolveNonOverwritingFileName(dir, now)
            val targetDoc = dir.createFile("application/json", fileName)
                ?: throw IllegalStateException("Could not create backup file in selected folder.")

            openOutputStreamResilient(targetDoc.uri).use { out ->
                out.write(bytes)
                out.flush()
            }

            val actualName = targetDoc.name ?: fileName
            recordSuccessfulBackup(now)
            SafBackupResult(
                fileName = actualName,
                itemCount = itemCount,
                bytesWritten = bytes.size.toLong()
            )
        }

    suspend fun exportJsonToUri(destinationUri: Uri): Result<SafBackupResult> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val (json, itemCount) = buildBackupJson(now)
            val bytes = json.toString(2).toByteArray(Charsets.UTF_8)

            openOutputStreamResilient(destinationUri).use { out ->
                out.write(bytes)
                out.flush()
            }

            val docName = runCatching {
                DocumentFile.fromSingleUri(context, destinationUri)?.name
            }.getOrNull() ?: defaultExportFileName(now)

            SafBackupResult(
                fileName = docName,
                itemCount = itemCount,
                bytesWritten = bytes.size.toLong()
            )
        }
    }

    suspend fun restoreFromJsonUri(sourceUri: Uri): Result<SafRestoreResult> = withContext(Dispatchers.IO) {
        runCatching {
            val rawText = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: throw IllegalStateException("Could not open the selected backup file.")

            if (rawText.isBlank()) {
                throw IllegalArgumentException("The selected backup file is empty.")
            }

            val root = try {
                JSONObject(rawText)
            } catch (e: Exception) {
                throw IllegalArgumentException("Invalid JSON backup file. Please choose a valid Kusu .json backup.")
            }

            var restoredCount = 0
            val restoredCountsByKind = linkedMapOf<String, Int>()
            fun bump(label: String) {
                restoredCount += 1
                restoredCountsByKind[label] = (restoredCountsByKind[label] ?: 0) + 1
            }

            // Optional profile restore (merge if profile object present)
            root.optJSONObject("profile")?.let { p ->
                val incomingName = p.optString("name", "").trim()
                val existing = dao.getBabyProfileOnce()
                if (incomingName.isNotBlank() || p.optNullableLong("dateOfBirthMillis") != null) {
                    dao.upsertBabyProfile(
                        BabyProfileEntity(
                            id = 1,
                            name = incomingName.ifBlank { existing?.name.orEmpty() },
                            dateOfBirthMillis = p.optNullableLong("dateOfBirthMillis") ?: existing?.dateOfBirthMillis,
                            gender = p.optString("gender", existing?.gender ?: "Girl"),
                            birthWeightKg = p.optNullableDouble("birthWeightKg") ?: existing?.birthWeightKg,
                            birthHeightCm = p.optNullableDouble("birthHeightCm") ?: existing?.birthHeightCm,
                            birthHeadCircumferenceCm = p.optNullableDouble("birthHeadCircumferenceCm") ?: existing?.birthHeadCircumferenceCm,
                            bloodGroup = p.optString("bloodGroup", existing?.bloodGroup.orEmpty()),
                            pediatricianName = p.optString("pediatricianName", existing?.pediatricianName.orEmpty()),
                            profilePhotoPath = existing?.profilePhotoPath
                        )
                    )
                }
            }

            // Optional settings restore
            root.optJSONObject("settings")?.let { s ->
                restoreSettingsFromJson(s)
            }

            // Track old-to-new ID remappings for related tables
            val medicineIdMap = mutableMapOf<Long, Long>()
            val metricTypeIdMap = mutableMapOf<Long, Long>()
            val customTrackerKeyMap = mutableMapOf<String, String>()

            val dataArray = root.optJSONArray("data")
            if (dataArray != null) {
                // Two-pass import so parent entities (medicines, customMetricTypes, customTrackers)
                // receive their fresh auto-generated IDs before child entries reference them.
                val deferredChildren = mutableListOf<JSONObject>()

                for (i in 0 until dataArray.length()) {
                    val obj = dataArray.optJSONObject(i) ?: continue
                    val type = obj.optString("type", "")
                    when (type) {
                        "medicine" -> {
                            val oldId = obj.optLong("sourceId", obj.optLong("id", 0L))
                            val newId = dao.upsertMedicine(
                                MedicineEntity(
                                    id = 0L,
                                    name = obj.optString("name", "Medicine"),
                                    dosage = obj.optString("dosage", "1 dose"),
                                    frequency = obj.optString("frequency", "Once daily"),
                                    startDateMillis = obj.optLong("startDateMillis", System.currentTimeMillis()),
                                    endDateMillis = obj.optNullableLong("endDateMillis"),
                                    reminderTimeMinutes = obj.optNullableInt("reminderTimeMinutes"),
                                    reminderEnabled = obj.optBoolean("reminderEnabled", false),
                                    notes = obj.optString("notes", ""),
                                    isActive = obj.optBoolean("isActive", true),
                                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                                )
                            )
                            if (oldId != 0L) medicineIdMap[oldId] = newId
                            bump("Medicines")
                        }
                        "custom_metric_type" -> {
                            val oldId = obj.optLong("sourceId", obj.optLong("id", 0L))
                            val newId = dao.upsertCustomMetricType(
                                CustomMetricTypeEntity(
                                    id = 0L,
                                    name = obj.optString("name", "Custom"),
                                    unit = obj.optString("unit", ""),
                                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                                )
                            )
                            if (oldId != 0L) metricTypeIdMap[oldId] = newId
                            bump("Custom Metrics")
                        }
                        "custom_tracker" -> {
                            val oldId = obj.optLong("sourceId", obj.optLong("id", 0L))
                            val newId = dao.upsertCustomTracker(
                                CustomTrackerEntity(
                                    id = 0L,
                                    name = obj.optString("name", "Tracker"),
                                    iconKey = obj.optString("iconKey", "STAR"),
                                    accentKey = obj.optString("accentKey", "SAGE"),
                                    description = obj.optString("description", ""),
                                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                                )
                            )
                            if (oldId != 0L) customTrackerKeyMap["CUSTOM_$oldId"] = "CUSTOM_$newId"
                            bump("Custom Trackers")
                        }
                        "medicine_log", "custom_metric_entry", "tracker_log" -> {
                            deferredChildren.add(obj)
                        }
                        "measurement" -> {
                            dao.upsertMeasurement(
                                MeasurementEntity(
                                    id = 0L,
                                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                                    weightKg = obj.optNullableDouble("weightKg"),
                                    heightCm = obj.optNullableDouble("heightCm"),
                                    headCircumferenceCm = obj.optNullableDouble("headCircumferenceCm"),
                                    muacCm = obj.optNullableDouble("muacCm"),
                                    temperatureC = obj.optNullableDouble("temperatureC"),
                                    notes = obj.optString("notes", "")
                                )
                            )
                            bump("Measurements")
                        }
                        "vaccination" -> {
                            dao.upsertVaccination(
                                VaccinationEntity(
                                    id = 0L,
                                    vaccineName = obj.optString("vaccineName", "Vaccine"),
                                    doseNumber = obj.optString("doseNumber", "Dose 1"),
                                    administeredDateMillis = obj.optNullableLong("administeredDateMillis"),
                                    nextDueDateMillis = obj.optNullableLong("nextDueDateMillis"),
                                    centreOrDoctor = obj.optString("centreOrDoctor", ""),
                                    notes = obj.optString("notes", ""),
                                    isCompleted = obj.optBoolean("isCompleted", false),
                                    reminderEnabled = obj.optBoolean("reminderEnabled", true),
                                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                                )
                            )
                            bump("Vaccinations")
                        }
                        "diaper" -> {
                            dao.upsertDiaper(
                                DiaperEntity(
                                    id = 0L,
                                    type = obj.optString("typeValue", obj.optString("diaperType", "WET")),
                                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                                    notes = obj.optString("notes", "")
                                )
                            )
                            bump("Diapers")
                        }
                        "feeding" -> {
                            dao.upsertFeeding(
                                FeedingEntity(
                                    id = 0L,
                                    type = obj.optString("feedingType", obj.optString("feedType", "BOTTLE")),
                                    amountMl = obj.optNullableDouble("amountMl"),
                                    durationMinutes = obj.optNullableInt("durationMinutes"),
                                    foodDescription = obj.optString("foodDescription", ""),
                                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                                    notes = obj.optString("notes", "")
                                )
                            )
                            bump("Feedings")
                        }
                        "sleep" -> {
                            dao.upsertSleep(
                                SleepEntity(
                                    id = 0L,
                                    startTimeMillis = obj.optLong("startTimeMillis", System.currentTimeMillis()),
                                    endTimeMillis = obj.optNullableLong("endTimeMillis"),
                                    quality = obj.optString("quality", "PEACEFUL"),
                                    notes = obj.optString("notes", "")
                                )
                            )
                            bump("Sleep")
                        }
                        "symptom" -> {
                            dao.upsertSymptom(
                                SymptomEntity(
                                    id = 0L,
                                    symptomName = obj.optString("symptomName", "Symptom"),
                                    severity = obj.optString("severity", "MILD"),
                                    temperatureC = obj.optNullableDouble("temperatureC"),
                                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                                    notes = obj.optString("notes", "")
                                )
                            )
                            bump("Symptoms")
                        }
                        "doctor_visit" -> {
                            dao.upsertDoctorVisit(
                                DoctorVisitEntity(
                                    id = 0L,
                                    doctorName = obj.optString("doctorName", "Doctor"),
                                    clinicName = obj.optString("clinicName", ""),
                                    reason = obj.optString("reason", ""),
                                    diagnosis = obj.optString("diagnosis", ""),
                                    prescription = obj.optString("prescription", ""),
                                    visitDateMillis = obj.optLong("visitDateMillis", System.currentTimeMillis()),
                                    followUpDateMillis = obj.optNullableLong("followUpDateMillis"),
                                    notes = obj.optString("notes", "")
                                )
                            )
                            bump("Doctor Visits")
                        }
                        "note" -> {
                            dao.upsertNote(
                                NoteEntity(
                                    id = 0L,
                                    title = obj.optString("title", "Note"),
                                    content = obj.optString("content", ""),
                                    category = obj.optString("category", ""),
                                    associatedDateMillis = null,
                                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                                    updatedAtMillis = obj.optLong("updatedAtMillis", System.currentTimeMillis())
                                )
                            )
                            bump("Notes")
                        }
                        "calendar_event" -> {
                            dao.upsertCalendarEvent(
                                CalendarEventEntity(
                                    id = 0L,
                                    title = obj.optString("title", "Event"),
                                    description = obj.optString("description", ""),
                                    eventDateMillis = obj.optLong("eventDateMillis", System.currentTimeMillis()),
                                    category = obj.optString("category", "CUSTOM"),
                                    reminderEnabled = obj.optBoolean("reminderEnabled", true),
                                    createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                                )
                            )
                            bump("Events")
                        }
                    }
                }

                // Second pass: insert child rows with remapped parent IDs
                deferredChildren.forEach { obj ->
                    when (obj.optString("type", "")) {
                        "medicine_log" -> {
                            val oldMedId = obj.optLong("medicineId", 0L)
                            val mappedMedId = medicineIdMap[oldMedId] ?: oldMedId
                            dao.insertMedicineLog(
                                MedicineLogEntity(
                                    id = 0L,
                                    medicineId = mappedMedId,
                                    medicineName = obj.optString("medicineName", ""),
                                    dosageGiven = obj.optString("dosageGiven", ""),
                                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                                    notes = obj.optString("notes", "")
                                )
                            )
                            bump("Dose Logs")
                        }
                        "custom_metric_entry" -> {
                            val oldTypeId = obj.optLong("metricTypeId", 0L)
                            val mappedTypeId = metricTypeIdMap[oldTypeId] ?: return@forEach
                            dao.upsertCustomMetricEntry(
                                CustomMetricEntryEntity(
                                    id = 0L,
                                    metricTypeId = mappedTypeId,
                                    value = obj.optDouble("value", 0.0),
                                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                                    notes = obj.optString("notes", "")
                                )
                            )
                            bump("Metric Entries")
                        }
                        "tracker_log" -> {
                            val rawParentKey = obj.optString("parentKey", "")
                            val mappedParentKey = customTrackerKeyMap[rawParentKey] ?: rawParentKey
                            if (mappedParentKey.isNotBlank()) {
                                dao.upsertTrackerLog(
                                    TrackerLogEntity(
                                        id = 0L,
                                        parentKey = mappedParentKey,
                                        valueText = obj.optString("valueText", ""),
                                        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                                        notes = obj.optString("notes", "")
                                    )
                                )
                                bump("Tracker Entries")
                            }
                        }
                    }
                }
            } else {
                // Backward-compatible restore for legacy table-keyed JSON exports
                restoreLegacyTableArrays(root, medicineIdMap, metricTypeIdMap, customTrackerKeyMap, ::bump)
            }

            val detail = if (restoredCountsByKind.isEmpty()) {
                "Settings & profile synchronized."
            } else {
                restoredCountsByKind.entries.joinToString(" · ") { "${it.value} ${it.key}" }
            }
            SafRestoreResult(
                restoredItemCount = restoredCount,
                summaryDetail = detail
            )
        }
    }

    private suspend fun restoreLegacyTableArrays(
        root: JSONObject,
        medicineIdMap: MutableMap<Long, Long>,
        metricTypeIdMap: MutableMap<Long, Long>,
        customTrackerKeyMap: MutableMap<String, String>,
        bump: (String) -> Unit
    ) {
        root.optJSONArray("measurements")?.forEachObject { o ->
            dao.upsertMeasurement(
                MeasurementEntity(
                    id = 0L,
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    weightKg = o.optNullableDouble("weightKg"),
                    heightCm = o.optNullableDouble("heightCm"),
                    headCircumferenceCm = o.optNullableDouble("headCircumferenceCm"),
                    muacCm = o.optNullableDouble("muacCm"),
                    temperatureC = o.optNullableDouble("temperatureC"),
                    notes = o.optString("notes", "")
                )
            )
            bump("Measurements")
        }
        root.optJSONArray("vaccinations")?.forEachObject { o ->
            dao.upsertVaccination(
                VaccinationEntity(
                    id = 0L,
                    vaccineName = o.optString("vaccineName", "Vaccine"),
                    doseNumber = o.optString("doseNumber", "Dose 1"),
                    administeredDateMillis = o.optNullableLong("administeredDateMillis"),
                    nextDueDateMillis = o.optNullableLong("nextDueDateMillis"),
                    centreOrDoctor = o.optString("centreOrDoctor", ""),
                    notes = o.optString("notes", ""),
                    isCompleted = o.optBoolean("isCompleted", false),
                    reminderEnabled = o.optBoolean("reminderEnabled", true),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
            bump("Vaccinations")
        }
        root.optJSONArray("medicines")?.forEachObject { o ->
            val oldId = o.optLong("id", 0L)
            val newId = dao.upsertMedicine(
                MedicineEntity(
                    id = 0L,
                    name = o.optString("name", "Medicine"),
                    dosage = o.optString("dosage", "1 dose"),
                    frequency = o.optString("frequency", "Once daily"),
                    startDateMillis = o.optLong("startDateMillis", System.currentTimeMillis()),
                    endDateMillis = o.optNullableLong("endDateMillis"),
                    reminderTimeMinutes = o.optNullableInt("reminderTimeMinutes"),
                    reminderEnabled = o.optBoolean("reminderEnabled", false),
                    notes = o.optString("notes", ""),
                    isActive = o.optBoolean("isActive", true),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
            if (oldId != 0L) medicineIdMap[oldId] = newId
            bump("Medicines")
        }
        root.optJSONArray("medicineLogs")?.forEachObject { o ->
            val oldMedId = o.optLong("medicineId", 0L)
            dao.insertMedicineLog(
                MedicineLogEntity(
                    id = 0L,
                    medicineId = medicineIdMap[oldMedId] ?: oldMedId,
                    medicineName = o.optString("medicineName", ""),
                    dosageGiven = o.optString("dosageGiven", ""),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    notes = o.optString("notes", "")
                )
            )
            bump("Dose Logs")
        }
        root.optJSONArray("diapers")?.forEachObject { o ->
            dao.upsertDiaper(
                DiaperEntity(
                    id = 0L,
                    type = o.optString("type", "WET"),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    notes = o.optString("notes", "")
                )
            )
            bump("Diapers")
        }
        root.optJSONArray("feedings")?.forEachObject { o ->
            dao.upsertFeeding(
                FeedingEntity(
                    id = 0L,
                    type = o.optString("type", o.optString("feedType", "BOTTLE")),
                    amountMl = o.optNullableDouble("amountMl"),
                    durationMinutes = o.optNullableInt("durationMinutes"),
                    foodDescription = o.optString("foodDescription", ""),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    notes = o.optString("notes", "")
                )
            )
            bump("Feedings")
        }
        root.optJSONArray("sleeps")?.forEachObject { o ->
            dao.upsertSleep(
                SleepEntity(
                    id = 0L,
                    startTimeMillis = o.optLong("startTimeMillis", System.currentTimeMillis()),
                    endTimeMillis = o.optNullableLong("endTimeMillis"),
                    quality = o.optString("quality", "PEACEFUL"),
                    notes = o.optString("notes", "")
                )
            )
            bump("Sleep")
        }
        root.optJSONArray("symptoms")?.forEachObject { o ->
            dao.upsertSymptom(
                SymptomEntity(
                    id = 0L,
                    symptomName = o.optString("symptomName", "Symptom"),
                    severity = o.optString("severity", "MILD"),
                    temperatureC = o.optNullableDouble("temperatureC"),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    notes = o.optString("notes", "")
                )
            )
            bump("Symptoms")
        }
        root.optJSONArray("doctorVisits")?.forEachObject { o ->
            dao.upsertDoctorVisit(
                DoctorVisitEntity(
                    id = 0L,
                    doctorName = o.optString("doctorName", "Doctor"),
                    clinicName = o.optString("clinicName", ""),
                    reason = o.optString("reason", ""),
                    diagnosis = o.optString("diagnosis", ""),
                    prescription = o.optString("prescription", ""),
                    visitDateMillis = o.optLong("visitDateMillis", System.currentTimeMillis()),
                    followUpDateMillis = o.optNullableLong("followUpDateMillis"),
                    notes = o.optString("notes", "")
                )
            )
            bump("Doctor Visits")
        }
        root.optJSONArray("notes")?.forEachObject { o ->
            dao.upsertNote(
                NoteEntity(
                    id = 0L,
                    title = o.optString("title", "Note"),
                    content = o.optString("content", ""),
                    category = o.optString("category", ""),
                    associatedDateMillis = null,
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
                )
            )
            bump("Notes")
        }
        root.optJSONArray("calendarEvents")?.forEachObject { o ->
            dao.upsertCalendarEvent(
                CalendarEventEntity(
                    id = 0L,
                    title = o.optString("title", "Event"),
                    description = o.optString("description", ""),
                    eventDateMillis = o.optLong("eventDateMillis", System.currentTimeMillis()),
                    category = o.optString("category", "CUSTOM"),
                    reminderEnabled = o.optBoolean("reminderEnabled", true),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
                )
            )
            bump("Events")
        }
        root.optJSONArray("customMetricTypes")?.forEachObject { o ->
            val oldId = o.optLong("id", 0L)
            val newId = dao.upsertCustomMetricType(
                CustomMetricTypeEntity(
                    id = 0L,
                    name = o.optString("name", "Custom"),
                    unit = o.optString("unit", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
            if (oldId != 0L) metricTypeIdMap[oldId] = newId
            bump("Custom Metrics")
        }
        root.optJSONArray("customMetricEntries")?.forEachObject { o ->
            val mappedId = metricTypeIdMap[o.optLong("metricTypeId", 0L)] ?: return@forEachObject
            dao.upsertCustomMetricEntry(
                CustomMetricEntryEntity(
                    id = 0L,
                    metricTypeId = mappedId,
                    value = o.optDouble("value", 0.0),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                    notes = o.optString("notes", "")
                )
            )
            bump("Metric Entries")
        }
        root.optJSONArray("customTrackers")?.forEachObject { o ->
            val oldId = o.optLong("id", 0L)
            val newId = dao.upsertCustomTracker(
                CustomTrackerEntity(
                    id = 0L,
                    name = o.optString("name", "Tracker"),
                    iconKey = o.optString("iconKey", "STAR"),
                    accentKey = o.optString("accentKey", "SAGE"),
                    description = o.optString("description", ""),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            )
            if (oldId != 0L) customTrackerKeyMap["CUSTOM_$oldId"] = "CUSTOM_$newId"
            bump("Custom Trackers")
        }
        root.optJSONArray("trackerLogs")?.forEachObject { o ->
            val rawKey = o.optString("parentKey", "")
            val mappedKey = customTrackerKeyMap[rawKey] ?: rawKey
            if (mappedKey.isNotBlank()) {
                dao.upsertTrackerLog(
                    TrackerLogEntity(
                        id = 0L,
                        parentKey = mappedKey,
                        valueText = o.optString("valueText", ""),
                        timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                        notes = o.optString("notes", "")
                    )
                )
                bump("Tracker Entries")
            }
        }
    }

    private suspend fun buildBackupJson(nowMillis: Long): Pair<JSONObject, Int> {
        val profile = dao.getBabyProfileOnce()
        val measurements = dao.getAllMeasurementsOnce()
        val vaccinations = dao.getAllVaccinationsOnce()
        val medicines = dao.getAllMedicinesOnce()
        val medicineLogs = dao.getAllMedicineLogsOnce()
        val diapers = dao.getAllDiapersOnce()
        val feedings = dao.getAllFeedingsOnce()
        val sleeps = dao.getAllSleepsOnce()
        val symptoms = dao.getAllSymptomsOnce()
        val doctorVisits = dao.getAllDoctorVisitsOnce()
        val notes = dao.getAllNotesOnce()
        val calendarEvents = dao.getAllCalendarEventsOnce()
        val customMetricTypes = dao.getAllCustomMetricTypesOnce()
        val customMetricEntries = dao.getAllCustomMetricEntriesOnce()
        val customTrackers = dao.getAllCustomTrackersOnce()
        val trackerLogs = dao.getAllTrackerLogsOnce()
        val settings = settingsStore.getSettingsOnce()

        val dataArray = JSONArray()

        measurements.forEach { m ->
            dataArray.put(JSONObject().apply {
                put("type", "measurement")
                put("sourceId", m.id)
                put("timestamp", m.timestamp)
                put("weightKg", m.weightKg)
                put("heightCm", m.heightCm)
                put("headCircumferenceCm", m.headCircumferenceCm)
                put("muacCm", m.muacCm)
                put("temperatureC", m.temperatureC)
                put("notes", m.notes)
            })
        }
        vaccinations.forEach { v ->
            dataArray.put(JSONObject().apply {
                put("type", "vaccination")
                put("sourceId", v.id)
                put("vaccineName", v.vaccineName)
                put("doseNumber", v.doseNumber)
                put("administeredDateMillis", v.administeredDateMillis)
                put("nextDueDateMillis", v.nextDueDateMillis)
                put("centreOrDoctor", v.centreOrDoctor)
                put("notes", v.notes)
                put("isCompleted", v.isCompleted)
                put("reminderEnabled", v.reminderEnabled)
                put("createdAt", v.createdAt)
            })
        }
        medicines.forEach { m ->
            dataArray.put(JSONObject().apply {
                put("type", "medicine")
                put("sourceId", m.id)
                put("name", m.name)
                put("dosage", m.dosage)
                put("frequency", m.frequency)
                put("startDateMillis", m.startDateMillis)
                put("endDateMillis", m.endDateMillis)
                put("reminderTimeMinutes", m.reminderTimeMinutes)
                put("reminderEnabled", m.reminderEnabled)
                put("notes", m.notes)
                put("isActive", m.isActive)
                put("createdAt", m.createdAt)
            })
        }
        medicineLogs.forEach { l ->
            dataArray.put(JSONObject().apply {
                put("type", "medicine_log")
                put("sourceId", l.id)
                put("medicineId", l.medicineId)
                put("medicineName", l.medicineName)
                put("dosageGiven", l.dosageGiven)
                put("timestamp", l.timestamp)
                put("notes", l.notes)
            })
        }
        diapers.forEach { d ->
            dataArray.put(JSONObject().apply {
                put("type", "diaper")
                put("sourceId", d.id)
                put("typeValue", d.type)
                put("timestamp", d.timestamp)
                put("notes", d.notes)
            })
        }
        feedings.forEach { f ->
            dataArray.put(JSONObject().apply {
                put("type", "feeding")
                put("sourceId", f.id)
                put("feedingType", f.type)
                put("amountMl", f.amountMl)
                put("durationMinutes", f.durationMinutes)
                put("foodDescription", f.foodDescription)
                put("timestamp", f.timestamp)
                put("notes", f.notes)
            })
        }
        sleeps.forEach { s ->
            dataArray.put(JSONObject().apply {
                put("type", "sleep")
                put("sourceId", s.id)
                put("startTimeMillis", s.startTimeMillis)
                put("endTimeMillis", s.endTimeMillis)
                put("quality", s.quality)
                put("notes", s.notes)
            })
        }
        symptoms.forEach { s ->
            dataArray.put(JSONObject().apply {
                put("type", "symptom")
                put("sourceId", s.id)
                put("symptomName", s.symptomName)
                put("severity", s.severity)
                put("temperatureC", s.temperatureC)
                put("timestamp", s.timestamp)
                put("notes", s.notes)
            })
        }
        doctorVisits.forEach { d ->
            dataArray.put(JSONObject().apply {
                put("type", "doctor_visit")
                put("sourceId", d.id)
                put("doctorName", d.doctorName)
                put("clinicName", d.clinicName)
                put("reason", d.reason)
                put("diagnosis", d.diagnosis)
                put("prescription", d.prescription)
                put("visitDateMillis", d.visitDateMillis)
                put("followUpDateMillis", d.followUpDateMillis)
                put("notes", d.notes)
            })
        }
        notes.forEach { n ->
            dataArray.put(JSONObject().apply {
                put("type", "note")
                put("sourceId", n.id)
                put("title", n.title)
                put("content", n.content)
                put("category", n.category)
                put("createdAtMillis", n.createdAtMillis)
                put("updatedAtMillis", n.updatedAtMillis)
            })
        }
        calendarEvents.forEach { e ->
            dataArray.put(JSONObject().apply {
                put("type", "calendar_event")
                put("sourceId", e.id)
                put("title", e.title)
                put("description", e.description)
                put("eventDateMillis", e.eventDateMillis)
                put("category", e.category)
                put("reminderEnabled", e.reminderEnabled)
                put("createdAtMillis", e.createdAtMillis)
            })
        }
        customMetricTypes.forEach { t ->
            dataArray.put(JSONObject().apply {
                put("type", "custom_metric_type")
                put("sourceId", t.id)
                put("name", t.name)
                put("unit", t.unit)
                put("createdAt", t.createdAt)
            })
        }
        customMetricEntries.forEach { ce ->
            dataArray.put(JSONObject().apply {
                put("type", "custom_metric_entry")
                put("sourceId", ce.id)
                put("metricTypeId", ce.metricTypeId)
                put("value", ce.value)
                put("timestamp", ce.timestamp)
                put("notes", ce.notes)
            })
        }
        customTrackers.forEach { ct ->
            dataArray.put(JSONObject().apply {
                put("type", "custom_tracker")
                put("sourceId", ct.id)
                put("name", ct.name)
                put("iconKey", ct.iconKey)
                put("accentKey", ct.accentKey)
                put("description", ct.description)
                put("createdAt", ct.createdAt)
            })
        }
        trackerLogs.forEach { tl ->
            dataArray.put(JSONObject().apply {
                put("type", "tracker_log")
                put("sourceId", tl.id)
                put("parentKey", tl.parentKey)
                put("valueText", tl.valueText)
                put("timestamp", tl.timestamp)
                put("notes", tl.notes)
            })
        }

        val itemCount = dataArray.length()

        val summaryObj = JSONObject().apply {
            put("measurements", measurements.size)
            put("vaccinations", vaccinations.size)
            put("medicines", medicines.size)
            put("medicineLogs", medicineLogs.size)
            put("diapers", diapers.size)
            put("feedings", feedings.size)
            put("sleeps", sleeps.size)
            put("symptoms", symptoms.size)
            put("doctorVisits", doctorVisits.size)
            put("notes", notes.size)
            put("calendarEvents", calendarEvents.size)
            put("customMetricTypes", customMetricTypes.size)
            put("customMetricEntries", customMetricEntries.size)
            put("customTrackers", customTrackers.size)
            put("trackerLogs", trackerLogs.size)
        }

        val root = JSONObject().apply {
            put("appName", APP_NAME)
            put("version", BACKUP_SCHEMA_VERSION)
            put("backupDate", todayDateKey(nowMillis))
            put("timestamp", nowMillis)
            put("itemCount", itemCount)
            put("summary", summaryObj)

            profile?.let { p ->
                put("profile", JSONObject().apply {
                    put("name", p.name)
                    put("dateOfBirthMillis", p.dateOfBirthMillis)
                    put("gender", p.gender)
                    put("birthWeightKg", p.birthWeightKg)
                    put("birthHeightCm", p.birthHeightCm)
                    put("birthHeadCircumferenceCm", p.birthHeadCircumferenceCm)
                    put("bloodGroup", p.bloodGroup)
                    put("pediatricianName", p.pediatricianName)
                })
            }

            put("settings", JSONObject().apply {
                put("themeMode", settings.themeMode.name)
                put("themeAccentArgb", settings.themeAccentArgb)
                put("locationTaggingEnabled", settings.locationTaggingEnabled)
                put("notificationsEnabled", settings.notificationsEnabled)
                put("vaccineRemindersEnabled", settings.vaccineRemindersEnabled)
                put("medicineRemindersEnabled", settings.medicineRemindersEnabled)
                put("autoLockSeconds", settings.autoLockSeconds)
                put("hiddenBuiltInTrackers", JSONArray().apply {
                    settings.hiddenBuiltInTrackers.forEach { put(it) }
                })
                put("renamedBuiltInTrackers", JSONObject().apply {
                    settings.renamedBuiltInTrackers.forEach { (k, v) -> put(k, v) }
                })
                put("noteGroups", JSONArray().apply {
                    settings.noteGroups.forEach { put(it) }
                })
            })

            put("data", dataArray)
        }

        return root to itemCount
    }

    private suspend fun restoreSettingsFromJson(s: JSONObject) {
        val current = settingsStore.getSettingsOnce()
        val hiddenTrackers = buildSet {
            val arr = s.optJSONArray("hiddenBuiltInTrackers")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }
        val renamedTrackers = buildMap {
            val obj = s.optJSONObject("renamedBuiltInTrackers")
            if (obj != null) {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k)
                    if (v.isNotBlank()) put(k, v)
                }
            }
        }
        val noteGroups = if (s.has("noteGroups")) {
            buildList {
                val arr = s.optJSONArray("noteGroups")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val v = arr.optString(i).trim()
                        if (v.isNotBlank()) add(v)
                    }
                }
            }
        } else current.noteGroups.ifEmpty { DEFAULT_NOTE_GROUPS }

        settingsStore.restoreSettings(
            AppSettings(
                themeMode = runCatching {
                    ThemeMode.valueOf(s.optString("themeMode", current.themeMode.name))
                }.getOrDefault(current.themeMode),
                themeAccentArgb = if (s.has("themeAccentArgb")) s.optNullableLong("themeAccentArgb") else current.themeAccentArgb,
                locationTaggingEnabled = s.optBoolean("locationTaggingEnabled", current.locationTaggingEnabled),
                notificationsEnabled = s.optBoolean("notificationsEnabled", current.notificationsEnabled),
                vaccineRemindersEnabled = s.optBoolean("vaccineRemindersEnabled", current.vaccineRemindersEnabled),
                medicineRemindersEnabled = s.optBoolean("medicineRemindersEnabled", current.medicineRemindersEnabled),
                autoLockSeconds = s.optInt("autoLockSeconds", current.autoLockSeconds),
                autoBackupSchedule = current.autoBackupSchedule,
                hiddenBuiltInTrackers = hiddenTrackers,
                renamedBuiltInTrackers = renamedTrackers,
                noteGroups = noteGroups
            )
        )
    }

    private fun resolveNonOverwritingFileName(dir: DocumentFile, nowMillis: Long): String {
        val dateTag = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMillis))
        val base = "${FILE_PREFIX}_backup_$dateTag"
        val existingLower = dir.listFiles()
            .mapNotNull { it.name?.lowercase(Locale.US) }
            .toSet()

        var candidateBase = base
        var suffix = 1
        while (
            "$candidateBase.json".lowercase(Locale.US) in existingLower ||
            candidateBase.lowercase(Locale.US) in existingLower
        ) {
            candidateBase = "${base}_$suffix"
            suffix++
        }
        return "$candidateBase.json"
    }

    private fun openOutputStreamResilient(uri: Uri): OutputStream {
        val resolver = context.contentResolver
        val modes = listOf("wt", "w", null)
        var lastError: Exception? = null
        for (mode in modes) {
            try {
                val stream = if (mode != null) resolver.openOutputStream(uri, mode)
                else resolver.openOutputStream(uri)
                if (stream != null) return stream
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Could not open output stream for selected destination.")
    }

    private fun resolveFolderDisplayName(treeUri: Uri, dir: DocumentFile): String {
        val docName = dir.name?.trim()
        val decodedPath = Uri.decode(treeUri.lastPathSegment ?: "").trim()
        val cleanPath = decodedPath.substringAfter(':', decodedPath).trim('/')
        return when {
            cleanPath.isNotBlank() -> cleanPath
            !docName.isNullOrBlank() -> docName
            else -> "Selected Backup Folder"
        }
    }

    private fun recordSuccessfulBackup(timestampMillis: Long) {
        prefs.edit()
            .putLong(KEY_LAST_BACKUP_TIMESTAMP, timestampMillis)
            .putString(KEY_LAST_BACKUP_DATE, todayDateKey(timestampMillis))
            .apply()
        refreshState()
    }

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (has(key) && !isNull(key)) optLong(key) else null

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (has(key) && !isNull(key)) optInt(key) else null

    private fun JSONObject.optNullableDouble(key: String): Double? =
        if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null

    private fun JSONObject.optNullableString(key: String): String? =
        if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null

    private inline fun JSONArray.forEachObject(action: (JSONObject) -> Unit) {
        for (i in 0 until length()) {
            val obj = optJSONObject(i) ?: continue
            action(obj)
        }
    }

    companion object {
        private const val APP_NAME = "Kusu"
        private const val FILE_PREFIX = "kusu"
        private const val BACKUP_SCHEMA_VERSION = 1

        private const val PREFS_NAME = "balya_saf_backup_prefs"
        private const val KEY_FOLDER_URI = "folder_uri"
        private const val KEY_FOLDER_NAME = "folder_name"
        private const val KEY_LAST_BACKUP_TIMESTAMP = "last_backup_timestamp"
        private const val KEY_LAST_BACKUP_DATE = "last_backup_date"
        private const val KEY_PROMPT_ON_OPEN = "prompt_backup_on_open"
    }
}
