package com.example.data.backup

import android.content.Context
import android.net.Uri
import com.example.data.db.*
import com.example.data.preferences.AppSettings
import com.example.data.preferences.DEFAULT_NOTE_GROUPS
import com.example.data.preferences.SettingsDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackupSummary(
    val recordCount: Int,
    val photoCount: Int,
    val bytesWritten: Long
)

data class StorageStats(
    val photoCount: Int,
    val photosSizeBytes: Long,
    val databaseSizeBytes: Long,
    val totalBytes: Long
)

/**
 * Offline encrypted backup & restore engine for Balya.
 * Format: Magic header "BALYA1" (6 bytes) + Salt (16 bytes) + GCM IV (12 bytes) + AES-256-GCM ciphertext
 * Ciphertext payload is a ZIP archive containing:
 *  - data.json (all database tables + settings)
 *  - photos/<fileName> (all private captured photographs)
 *  - profile/<fileName> (optional baby profile photo)
 */
class BackupManager(
    private val context: Context,
    private val dao: BalyaDao,
    private val settingsStore: SettingsDataStore
) {
    private val photosDir: File
        get() = File(context.filesDir, "balya_photos").apply { mkdirs() }

    private val profileDir: File
        get() = File(context.filesDir, "balya_profile").apply { mkdirs() }

    suspend fun calculateStorageStats(): StorageStats = withContext(Dispatchers.IO) {
        val photoFiles = photosDir.listFiles()?.filter { it.isFile } ?: emptyList()
        val profileFiles = profileDir.listFiles()?.filter { it.isFile } ?: emptyList()
        val photosBytes = photoFiles.sumOf { it.length() } + profileFiles.sumOf { it.length() }
        val dbFile = context.getDatabasePath("balya_database")
        val dbBytes = listOf(dbFile, File(dbFile.path + "-wal"), File(dbFile.path + "-shm"))
            .filter { it.exists() }
            .sumOf { it.length() }
        StorageStats(
            photoCount = photoFiles.size,
            photosSizeBytes = photosBytes,
            databaseSizeBytes = dbBytes,
            totalBytes = photosBytes + dbBytes
        )
    }

    suspend fun createEncryptedBackup(destinationUri: Uri, passphrase: String): Result<BackupSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(passphrase.length >= 4) { "Passphrase must be at least 4 characters." }
                val jsonPayload = buildFullJsonPayload()
                val zipBytes = buildZipArchive(jsonPayload.first)
                val encryptedBytes = encryptPayload(zipBytes, passphrase)

                val out = context.contentResolver.openOutputStream(destinationUri)
                    ?: throw IllegalStateException("Could not open selected backup destination.")
                out.use { it.write(encryptedBytes) }

                settingsStore.setLastBackupTimestamp(System.currentTimeMillis())
                BackupSummary(
                    recordCount = jsonPayload.second,
                    photoCount = jsonPayload.third,
                    bytesWritten = encryptedBytes.size.toLong()
                )
            }
        }

    suspend fun exportReadableJson(destinationUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val (json, recordCount, _) = buildFullJsonPayload()
            val out = context.contentResolver.openOutputStream(destinationUri)
                ?: throw IllegalStateException("Could not open selected export destination.")
            out.use { it.write(json.toString(2).toByteArray(Charsets.UTF_8)) }
            recordCount
        }
    }

    suspend fun restoreEncryptedBackup(sourceUri: Uri, passphrase: String): Result<BackupSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawBytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Could not read selected backup file.")

                val zipBytes = decryptPayload(rawBytes, passphrase)
                var dataJsonText: String? = null
                val extractedPhotos = mutableMapOf<String, ByteArray>()
                val extractedProfilePhotos = mutableMapOf<String, ByteArray>()

                ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val bytes = zis.readBytes()
                            when {
                                entry.name == "data.json" -> dataJsonText = String(bytes, Charsets.UTF_8)
                                entry.name.startsWith("photos/") -> {
                                    val cleanName = File(entry.name.removePrefix("photos/")).name
                                    if (cleanName.isNotBlank()) extractedPhotos[cleanName] = bytes
                                }
                                entry.name.startsWith("profile/") -> {
                                    val cleanName = File(entry.name.removePrefix("profile/")).name
                                    if (cleanName.isNotBlank()) extractedProfilePhotos[cleanName] = bytes
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }

                val root = JSONObject(dataJsonText ?: throw IllegalStateException("Backup archive is missing data.json."))

                // Restore private photo files first so paths are valid immediately on DB commit
                photosDir.listFiles()?.forEach { it.delete() }
                extractedPhotos.forEach { (name, bytes) ->
                    File(photosDir, name).writeBytes(bytes)
                }
                profileDir.listFiles()?.forEach { it.delete() }
                var restoredProfilePath: String? = null
                extractedProfilePhotos.forEach { (name, bytes) ->
                    val dest = File(profileDir, name)
                    dest.writeBytes(bytes)
                    restoredProfilePath = dest.absolutePath
                }

                val profileObj = root.optJSONObject("profile")
                val profile = profileObj?.let { p ->
                    val storedFileName = p.optString("profilePhotoFileName", "")
                    val resolvedPath = if (storedFileName.isNotBlank()) {
                        File(profileDir, storedFileName).takeIf { it.exists() }?.absolutePath ?: restoredProfilePath
                    } else null
                    BabyProfileEntity(
                        id = 1,
                        name = p.optString("name", ""),
                        dateOfBirthMillis = p.optNullableLong("dateOfBirthMillis"),
                        gender = p.optString("gender", "Girl"),
                        birthWeightKg = p.optNullableDouble("birthWeightKg"),
                        birthHeightCm = p.optNullableDouble("birthHeightCm"),
                        birthHeadCircumferenceCm = p.optNullableDouble("birthHeadCircumferenceCm"),
                        bloodGroup = p.optString("bloodGroup", ""),
                        pediatricianName = p.optString("pediatricianName", ""),
                        profilePhotoPath = resolvedPath
                    )
                }

                val measurements = root.optJSONArray("measurements").toList { o ->
                    MeasurementEntity(
                        id = o.optLong("id", 0),
                        timestamp = o.optLong("timestamp"),
                        weightKg = o.optNullableDouble("weightKg"),
                        heightCm = o.optNullableDouble("heightCm"),
                        headCircumferenceCm = o.optNullableDouble("headCircumferenceCm"),
                        muacCm = o.optNullableDouble("muacCm"),
                        temperatureC = o.optNullableDouble("temperatureC"),
                        notes = o.optString("notes", "")
                    )
                }

                val vaccinations = root.optJSONArray("vaccinations").toList { o ->
                    VaccinationEntity(
                        id = o.optLong("id", 0),
                        vaccineName = o.optString("vaccineName"),
                        doseNumber = o.optString("doseNumber", "Dose 1"),
                        administeredDateMillis = o.optNullableLong("administeredDateMillis"),
                        nextDueDateMillis = o.optNullableLong("nextDueDateMillis"),
                        centreOrDoctor = o.optString("centreOrDoctor", ""),
                        notes = o.optString("notes", ""),
                        isCompleted = o.optBoolean("isCompleted", false),
                        reminderEnabled = o.optBoolean("reminderEnabled", true),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }

                val medicines = root.optJSONArray("medicines").toList { o ->
                    MedicineEntity(
                        id = o.optLong("id", 0),
                        name = o.optString("name"),
                        dosage = o.optString("dosage", ""),
                        frequency = o.optString("frequency", ""),
                        startDateMillis = o.optLong("startDateMillis", System.currentTimeMillis()),
                        endDateMillis = o.optNullableLong("endDateMillis"),
                        reminderTimeMinutes = o.optNullableInt("reminderTimeMinutes"),
                        reminderEnabled = o.optBoolean("reminderEnabled", true),
                        notes = o.optString("notes", ""),
                        isActive = o.optBoolean("isActive", true),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }

                val medicineLogs = root.optJSONArray("medicineLogs").toList { o ->
                    MedicineLogEntity(
                        id = o.optLong("id", 0),
                        medicineId = o.optLong("medicineId", 0),
                        medicineName = o.optString("medicineName", ""),
                        dosageGiven = o.optString("dosageGiven", ""),
                        timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                        notes = o.optString("notes", "")
                    )
                }

                val diapers = root.optJSONArray("diapers").toList { o ->
                    DiaperEntity(
                        id = o.optLong("id", 0),
                        type = o.optString("type", "WET"),
                        timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                        notes = o.optString("notes", "")
                    )
                }

                val feedings = root.optJSONArray("feedings").toList { o ->
                    FeedingEntity(
                        id = o.optLong("id", 0),
                        type = o.optString("type", "BOTTLE"),
                        amountMl = o.optNullableDouble("amountMl"),
                        durationMinutes = o.optNullableInt("durationMinutes"),
                        foodDescription = o.optString("foodDescription", ""),
                        timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                        notes = o.optString("notes", "")
                    )
                }

                val sleeps = root.optJSONArray("sleeps").toList { o ->
                    SleepEntity(
                        id = o.optLong("id", 0),
                        startTimeMillis = o.optLong("startTimeMillis"),
                        endTimeMillis = o.optNullableLong("endTimeMillis"),
                        quality = o.optString("quality", "PEACEFUL"),
                        notes = o.optString("notes", "")
                    )
                }

                val symptoms = root.optJSONArray("symptoms").toList { o ->
                    SymptomEntity(
                        id = o.optLong("id", 0),
                        symptomName = o.optString("symptomName"),
                        severity = o.optString("severity", "MILD"),
                        temperatureC = o.optNullableDouble("temperatureC"),
                        timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                        notes = o.optString("notes", "")
                    )
                }

                val doctorVisits = root.optJSONArray("doctorVisits").toList { o ->
                    DoctorVisitEntity(
                        id = o.optLong("id", 0),
                        doctorName = o.optString("doctorName"),
                        clinicName = o.optString("clinicName", ""),
                        reason = o.optString("reason", ""),
                        diagnosis = o.optString("diagnosis", ""),
                        prescription = o.optString("prescription", ""),
                        visitDateMillis = o.optLong("visitDateMillis", System.currentTimeMillis()),
                        followUpDateMillis = o.optNullableLong("followUpDateMillis"),
                        notes = o.optString("notes", "")
                    )
                }

                val photos = root.optJSONArray("photos").toList { o ->
                    PhotoEntity(
                        id = o.optLong("id", 0),
                        fileName = o.optString("fileName"),
                        capturedAtMillis = o.optLong("capturedAtMillis", System.currentTimeMillis()),
                        latitude = o.optNullableDouble("latitude"),
                        longitude = o.optNullableDouble("longitude"),
                        locationLabel = o.optNullableString("locationLabel"),
                        caption = o.optString("caption", ""),
                        notes = o.optString("notes", ""),
                        isFrontCamera = o.optBoolean("isFrontCamera", false)
                    )
                }

                val notes = root.optJSONArray("notes").toList { o ->
                    NoteEntity(
                        id = o.optLong("id", 0),
                        title = o.optString("title"),
                        content = o.optString("content", ""),
                        category = o.optString("category", "GENERAL"),
                        associatedDateMillis = o.optNullableLong("associatedDateMillis"),
                        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                        updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
                    )
                }

                val calendarEvents = root.optJSONArray("calendarEvents").toList { o ->
                    CalendarEventEntity(
                        id = o.optLong("id", 0),
                        title = o.optString("title"),
                        description = o.optString("description", ""),
                        eventDateMillis = o.optLong("eventDateMillis", System.currentTimeMillis()),
                        category = o.optString("category", "CUSTOM"),
                        reminderEnabled = o.optBoolean("reminderEnabled", false),
                        createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis())
                    )
                }

                val customMetricTypes = root.optJSONArray("customMetricTypes").toList { o ->
                    CustomMetricTypeEntity(
                        id = o.optLong("id", 0),
                        name = o.optString("name"),
                        unit = o.optString("unit", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }

                val customMetricEntries = root.optJSONArray("customMetricEntries").toList { o ->
                    CustomMetricEntryEntity(
                        id = o.optLong("id", 0),
                        metricTypeId = o.optLong("metricTypeId", 0),
                        value = o.optDouble("value", 0.0),
                        timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                        notes = o.optString("notes", "")
                    )
                }

                val customTrackers = root.optJSONArray("customTrackers").toList { o ->
                    CustomTrackerEntity(
                        id = o.optLong("id", 0),
                        name = o.optString("name"),
                        iconKey = o.optString("iconKey", "STAR"),
                        accentKey = o.optString("accentKey", "SAGE"),
                        description = o.optString("description", ""),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }

                val trackerLogs = root.optJSONArray("trackerLogs").toList { o ->
                    TrackerLogEntity(
                        id = o.optLong("id", 0),
                        parentKey = o.optString("parentKey", ""),
                        valueText = o.optString("valueText", ""),
                        timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                        notes = o.optString("notes", "")
                    )
                }

                dao.restoreSnapshot(
                    profile = profile,
                    measurements = measurements,
                    vaccinations = vaccinations,
                    medicines = medicines,
                    medicineLogs = medicineLogs,
                    diapers = diapers,
                    feedings = feedings,
                    sleeps = sleeps,
                    symptoms = symptoms,
                    doctorVisits = doctorVisits,
                    photos = photos,
                    notes = notes,
                    calendarEvents = calendarEvents,
                    customMetricTypes = customMetricTypes,
                    customMetricEntries = customMetricEntries,
                    customTrackers = customTrackers,
                    trackerLogs = trackerLogs
                )

                root.optJSONObject("settings")?.let { s ->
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
                    } else DEFAULT_NOTE_GROUPS
                    settingsStore.restoreSettings(
                        AppSettings(
                            themeMode = runCatching {
                                ThemeMode.valueOf(s.optString("themeMode", ThemeMode.SYSTEM.name))
                            }.getOrDefault(ThemeMode.SYSTEM),
                            themeAccentArgb = s.optNullableLong("themeAccentArgb"),
                            locationTaggingEnabled = s.optBoolean("locationTaggingEnabled", true),
                            notificationsEnabled = s.optBoolean("notificationsEnabled", true),
                            vaccineRemindersEnabled = s.optBoolean("vaccineRemindersEnabled", true),
                            medicineRemindersEnabled = s.optBoolean("medicineRemindersEnabled", true),
                            autoLockSeconds = s.optInt("autoLockSeconds", 60),
                            autoBackupSchedule = s.optString("autoBackupSchedule", "MANUAL"),
                            hiddenBuiltInTrackers = hiddenTrackers,
                            renamedBuiltInTrackers = renamedTrackers,
                            noteGroups = noteGroups
                        )
                    )
                }

                val totalRecords = measurements.size + vaccinations.size + medicines.size + medicineLogs.size +
                    diapers.size + feedings.size + sleeps.size + symptoms.size + doctorVisits.size +
                    notes.size + calendarEvents.size + customMetricEntries.size + trackerLogs.size

                BackupSummary(
                    recordCount = totalRecords,
                    photoCount = photos.size,
                    bytesWritten = rawBytes.size.toLong()
                )
            }
        }

    private suspend fun buildFullJsonPayload(): Triple<JSONObject, Int, Int> {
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
        val photos = dao.getAllPhotosOnce()
        val notes = dao.getAllNotesOnce()
        val calendarEvents = dao.getAllCalendarEventsOnce()
        val customMetricTypes = dao.getAllCustomMetricTypesOnce()
        val customMetricEntries = dao.getAllCustomMetricEntriesOnce()
        val customTrackers = dao.getAllCustomTrackersOnce()
        val trackerLogs = dao.getAllTrackerLogsOnce()
        val settings = settingsStore.getSettingsOnce()

        val root = JSONObject().apply {
            put("schemaVersion", 2)
            put("app", "Kusu")
            put("exportedAtMillis", System.currentTimeMillis())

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
                    put("profilePhotoFileName", p.profilePhotoPath?.let { File(it).name } ?: "")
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
                put("autoBackupSchedule", settings.autoBackupSchedule)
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

            put("measurements", JSONArray().apply {
                measurements.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id)
                        put("timestamp", m.timestamp)
                        put("weightKg", m.weightKg)
                        put("heightCm", m.heightCm)
                        put("headCircumferenceCm", m.headCircumferenceCm)
                        put("muacCm", m.muacCm)
                        put("temperatureC", m.temperatureC)
                        put("notes", m.notes)
                    })
                }
            })

            put("vaccinations", JSONArray().apply {
                vaccinations.forEach { v ->
                    put(JSONObject().apply {
                        put("id", v.id)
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
            })

            put("medicines", JSONArray().apply {
                medicines.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id)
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
            })

            put("medicineLogs", JSONArray().apply {
                medicineLogs.forEach { l ->
                    put(JSONObject().apply {
                        put("id", l.id)
                        put("medicineId", l.medicineId)
                        put("medicineName", l.medicineName)
                        put("dosageGiven", l.dosageGiven)
                        put("timestamp", l.timestamp)
                        put("notes", l.notes)
                    })
                }
            })

            put("diapers", JSONArray().apply {
                diapers.forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id)
                        put("type", d.type)
                        put("timestamp", d.timestamp)
                        put("notes", d.notes)
                    })
                }
            })

            put("feedings", JSONArray().apply {
                feedings.forEach { f ->
                    put(JSONObject().apply {
                        put("id", f.id)
                        put("type", f.type)
                        put("amountMl", f.amountMl)
                        put("durationMinutes", f.durationMinutes)
                        put("foodDescription", f.foodDescription)
                        put("timestamp", f.timestamp)
                        put("notes", f.notes)
                    })
                }
            })

            put("sleeps", JSONArray().apply {
                sleeps.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("startTimeMillis", s.startTimeMillis)
                        put("endTimeMillis", s.endTimeMillis)
                        put("quality", s.quality)
                        put("notes", s.notes)
                    })
                }
            })

            put("symptoms", JSONArray().apply {
                symptoms.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("symptomName", s.symptomName)
                        put("severity", s.severity)
                        put("temperatureC", s.temperatureC)
                        put("timestamp", s.timestamp)
                        put("notes", s.notes)
                    })
                }
            })

            put("doctorVisits", JSONArray().apply {
                doctorVisits.forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id)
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
            })

            put("photos", JSONArray().apply {
                photos.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("fileName", p.fileName)
                        put("capturedAtMillis", p.capturedAtMillis)
                        put("latitude", p.latitude)
                        put("longitude", p.longitude)
                        put("locationLabel", p.locationLabel)
                        put("caption", p.caption)
                        put("notes", p.notes)
                        put("isFrontCamera", p.isFrontCamera)
                    })
                }
            })

            put("notes", JSONArray().apply {
                notes.forEach { n ->
                    put(JSONObject().apply {
                        put("id", n.id)
                        put("title", n.title)
                        put("content", n.content)
                        put("category", n.category)
                        put("associatedDateMillis", n.associatedDateMillis)
                        put("createdAtMillis", n.createdAtMillis)
                        put("updatedAtMillis", n.updatedAtMillis)
                    })
                }
            })

            put("calendarEvents", JSONArray().apply {
                calendarEvents.forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id)
                        put("title", e.title)
                        put("description", e.description)
                        put("eventDateMillis", e.eventDateMillis)
                        put("category", e.category)
                        put("reminderEnabled", e.reminderEnabled)
                        put("createdAtMillis", e.createdAtMillis)
                    })
                }
            })

            put("customMetricTypes", JSONArray().apply {
                customMetricTypes.forEach { t ->
                    put(JSONObject().apply {
                        put("id", t.id)
                        put("name", t.name)
                        put("unit", t.unit)
                        put("createdAt", t.createdAt)
                    })
                }
            })

            put("customMetricEntries", JSONArray().apply {
                customMetricEntries.forEach { ce ->
                    put(JSONObject().apply {
                        put("id", ce.id)
                        put("metricTypeId", ce.metricTypeId)
                        put("value", ce.value)
                        put("timestamp", ce.timestamp)
                        put("notes", ce.notes)
                    })
                }
            })

            put("customTrackers", JSONArray().apply {
                customTrackers.forEach { ct ->
                    put(JSONObject().apply {
                        put("id", ct.id)
                        put("name", ct.name)
                        put("iconKey", ct.iconKey)
                        put("accentKey", ct.accentKey)
                        put("description", ct.description)
                        put("createdAt", ct.createdAt)
                    })
                }
            })

            put("trackerLogs", JSONArray().apply {
                trackerLogs.forEach { tl ->
                    put(JSONObject().apply {
                        put("id", tl.id)
                        put("parentKey", tl.parentKey)
                        put("valueText", tl.valueText)
                        put("timestamp", tl.timestamp)
                        put("notes", tl.notes)
                    })
                }
            })
        }

        val totalRecords = measurements.size + vaccinations.size + medicines.size + medicineLogs.size +
            diapers.size + feedings.size + sleeps.size + symptoms.size + doctorVisits.size +
            notes.size + calendarEvents.size + customMetricEntries.size + trackerLogs.size

        return Triple(root, totalRecords, photos.size)
    }

    private fun buildZipArchive(json: JSONObject): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("data.json"))
            zos.write(json.toString().toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            photosDir.listFiles()?.filter { it.isFile }?.forEach { file ->
                zos.putNextEntry(ZipEntry("photos/${file.name}"))
                zos.write(file.readBytes())
                zos.closeEntry()
            }

            profileDir.listFiles()?.filter { it.isFile }?.forEach { file ->
                zos.putNextEntry(ZipEntry("profile/${file.name}"))
                zos.write(file.readBytes())
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun encryptPayload(plainZip: ByteArray, passphrase: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val key = deriveAesKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plainZip)

        val out = ByteArrayOutputStream()
        out.write(MAGIC_HEADER)
        out.write(salt)
        out.write(iv)
        out.write(ciphertext)
        return out.toByteArray()
    }

    private fun decryptPayload(raw: ByteArray, passphrase: String): ByteArray {
        val headerSize = MAGIC_HEADER.size + 16 + 12
        if (raw.size <= headerSize) throw IllegalArgumentException("Invalid or corrupted Kusu backup file.")
        val header = raw.copyOfRange(0, MAGIC_HEADER.size)
        if (!header.contentEquals(MAGIC_HEADER)) {
            throw IllegalArgumentException("Unrecognized file format. Please select a valid Kusu backup.")
        }
        val salt = raw.copyOfRange(MAGIC_HEADER.size, MAGIC_HEADER.size + 16)
        val iv = raw.copyOfRange(MAGIC_HEADER.size + 16, headerSize)
        val ciphertext = raw.copyOfRange(headerSize, raw.size)
        val key = deriveAesKey(passphrase, salt)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.doFinal(ciphertext)
        } catch (e: Exception) {
            throw IllegalArgumentException("Incorrect passphrase or corrupted backup file.")
        }
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 100_000, 256)
        val secret = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(secret, "AES")
    }

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (has(key) && !isNull(key)) optLong(key) else null

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (has(key) && !isNull(key)) optInt(key) else null

    private fun JSONObject.optNullableDouble(key: String): Double? =
        if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null

    private fun JSONObject.optNullableString(key: String): String? =
        if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null

    private inline fun <T> JSONArray?.toList(mapper: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        val result = ArrayList<T>(length())
        for (i in 0 until length()) {
            val obj = optJSONObject(i) ?: continue
            result.add(mapper(obj))
        }
        return result
    }

    companion object {
        private val MAGIC_HEADER = "BALYA1".toByteArray(Charsets.US_ASCII)
    }
}
