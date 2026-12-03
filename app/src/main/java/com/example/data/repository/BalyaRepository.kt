package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupSummary
import com.example.data.backup.SafBackupManager
import com.example.data.backup.SafBackupResult
import com.example.data.backup.SafBackupState
import com.example.data.backup.SafRestoreResult
import com.example.data.backup.StorageStats
import com.example.data.db.*
import com.example.data.notifications.ReminderScheduler
import com.example.data.preferences.AppSettings
import com.example.data.preferences.SettingsDataStore
import com.example.data.security.SecurityManager
import com.example.data.who.WhoGrowthReference
import com.example.ui.theme.ThemeMode
import com.example.util.PhotoWatermarkEngine
import com.example.util.WatermarkConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class BalyaRepository(private val context: Context) {

    private val database = BalyaDatabase.getInstance(context)
    private val dao = database.balyaDao()
    val settingsStore = SettingsDataStore(context)
    val securityManager = SecurityManager(context)
    val reminderScheduler = ReminderScheduler(context)
    val backupManager = BackupManager(context, dao, settingsStore)
    val safBackupManager = SafBackupManager(context, dao, settingsStore)

    val photosDirectory: File
        get() = File(context.filesDir, "balya_photos").apply { mkdirs() }

    private val originalsDirectory: File
        get() = File(context.filesDir, "balya_originals").apply { mkdirs() }

    private val profileDirectory: File
        get() = File(context.filesDir, "balya_profile").apply { mkdirs() }

    // Reactive Flows
    val babyProfile: Flow<BabyProfileEntity?> = dao.observeBabyProfile()
    val measurements: Flow<List<MeasurementEntity>> = dao.observeMeasurements()
    val vaccinations: Flow<List<VaccinationEntity>> = dao.observeVaccinations()
    val medicines: Flow<List<MedicineEntity>> = dao.observeMedicines()
    val medicineLogs: Flow<List<MedicineLogEntity>> = dao.observeMedicineLogs()
    val diapers: Flow<List<DiaperEntity>> = dao.observeDiapers()
    val feedings: Flow<List<FeedingEntity>> = dao.observeFeedings()
    val sleeps: Flow<List<SleepEntity>> = dao.observeSleeps()
    val symptoms: Flow<List<SymptomEntity>> = dao.observeSymptoms()
    val doctorVisits: Flow<List<DoctorVisitEntity>> = dao.observeDoctorVisits()
    val photos: Flow<List<PhotoEntity>> = dao.observePhotos()
    val notes: Flow<List<NoteEntity>> = dao.observeNotes()
    val calendarEvents: Flow<List<CalendarEventEntity>> = dao.observeCalendarEvents()
    val customMetricTypes: Flow<List<CustomMetricTypeEntity>> = dao.observeCustomMetricTypes()
    val customMetricEntries: Flow<List<CustomMetricEntryEntity>> = dao.observeCustomMetricEntries()
    val customTrackers: Flow<List<CustomTrackerEntity>> = dao.observeCustomTrackers()
    val trackerLogs: Flow<List<TrackerLogEntity>> = dao.observeTrackerLogs()
    val settings: Flow<AppSettings> = settingsStore.settingsFlow

    fun resolvePhotoFile(fileName: String): File = File(photosDirectory, fileName)
    fun resolveOriginalFile(fileName: String): File = File(originalsDirectory, fileName)

    fun createNewCaptureFile(): File {
        val fileName = "balya_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"
        return File(photosDirectory, fileName)
    }

    // Baby Profile
    suspend fun saveBabyProfile(profile: BabyProfileEntity) {
        dao.upsertBabyProfile(profile.copy(id = 1))
    }

    suspend fun saveProfilePhotoFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            profileDirectory.listFiles()?.forEach { it.delete() }
            val dest = File(profileDirectory, "baby_avatar_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
            val current = dao.getBabyProfileOnce() ?: BabyProfileEntity()
            dao.upsertBabyProfile(current.copy(id = 1, profilePhotoPath = dest.absolutePath))
            dest.absolutePath
        }.getOrNull()
    }

    suspend fun clearProfilePhoto() = withContext(Dispatchers.IO) {
        profileDirectory.listFiles()?.forEach { it.delete() }
        val current = dao.getBabyProfileOnce() ?: BabyProfileEntity()
        dao.upsertBabyProfile(current.copy(id = 1, profilePhotoPath = null))
    }

    // Measurements
    suspend fun saveMeasurement(item: MeasurementEntity) = dao.upsertMeasurement(item)
    suspend fun deleteMeasurement(item: MeasurementEntity) = dao.deleteMeasurement(item)

    // Custom Measurements
    suspend fun saveCustomMetricType(item: CustomMetricTypeEntity): Long = dao.upsertCustomMetricType(item)
    suspend fun deleteCustomMetricType(item: CustomMetricTypeEntity) {
        dao.deleteEntriesForMetricType(item.id)
        dao.deleteCustomMetricType(item)
    }
    suspend fun saveCustomMetricEntry(item: CustomMetricEntryEntity): Long = dao.upsertCustomMetricEntry(item)
    suspend fun deleteCustomMetricEntry(item: CustomMetricEntryEntity) = dao.deleteCustomMetricEntry(item)

    // Custom Trackers & Tracker Logs
    suspend fun saveCustomTracker(item: CustomTrackerEntity): Long = dao.upsertCustomTracker(item)
    suspend fun deleteCustomTracker(item: CustomTrackerEntity) {
        val key = "CUSTOM_${item.id}"
        dao.deleteLogsForParent(key)
        dao.deleteCustomTracker(item)
    }

    suspend fun saveTrackerLog(item: TrackerLogEntity): Long = dao.upsertTrackerLog(item)
    suspend fun deleteTrackerLog(item: TrackerLogEntity) = dao.deleteTrackerLog(item)

    suspend fun setBuiltInTrackerHidden(tabKey: String, hidden: Boolean) =
        settingsStore.setBuiltInTrackerHidden(tabKey, hidden)

    suspend fun setBuiltInTrackerLabel(tabKey: String, newLabel: String?) =
        settingsStore.setBuiltInTrackerLabel(tabKey, newLabel)

    // Vaccinations
    suspend fun saveVaccination(item: VaccinationEntity) {
        val id = dao.upsertVaccination(item)
        val saved = if (item.id == 0L) item.copy(id = id) else item
        val prefs = settingsStore.getSettingsOnce()
        reminderScheduler.scheduleVaccinationReminder(
            saved,
            globalEnabled = prefs.notificationsEnabled && prefs.vaccineRemindersEnabled
        )
    }

    suspend fun deleteVaccination(item: VaccinationEntity) {
        dao.deleteVaccination(item)
        reminderScheduler.cancelVaccinationReminder(item.id)
    }

    suspend fun generateIapVaccinationSchedule(dobMillis: Long) {
        val schedule = WhoGrowthReference.buildIapIndiaSchedule(dobMillis)
        dao.insertVaccinations(schedule)
    }

    // Medicines
    suspend fun saveMedicine(item: MedicineEntity) {
        val id = dao.upsertMedicine(item)
        val saved = if (item.id == 0L) item.copy(id = id) else item
        val prefs = settingsStore.getSettingsOnce()
        reminderScheduler.scheduleMedicineReminder(
            saved,
            globalEnabled = prefs.notificationsEnabled && prefs.medicineRemindersEnabled
        )
    }

    suspend fun deleteMedicine(item: MedicineEntity) {
        dao.deleteMedicine(item)
        reminderScheduler.cancelMedicineReminder(item.id)
    }

    suspend fun logMedicineDose(medicine: MedicineEntity, notes: String = "", timestamp: Long = System.currentTimeMillis()) {
        dao.insertMedicineLog(
            MedicineLogEntity(
                medicineId = medicine.id,
                medicineName = medicine.name,
                dosageGiven = medicine.dosage,
                timestamp = timestamp,
                notes = notes
            )
        )
    }

    suspend fun deleteMedicineLog(log: MedicineLogEntity) = dao.deleteMedicineLog(log)

    // Diapers
    suspend fun saveDiaper(item: DiaperEntity) = dao.upsertDiaper(item)
    suspend fun deleteDiaper(item: DiaperEntity) = dao.deleteDiaper(item)

    // Feedings
    suspend fun saveFeeding(item: FeedingEntity) = dao.upsertFeeding(item)
    suspend fun deleteFeeding(item: FeedingEntity) = dao.deleteFeeding(item)

    // Sleep
    suspend fun saveSleep(item: SleepEntity) = dao.upsertSleep(item)
    suspend fun deleteSleep(item: SleepEntity) = dao.deleteSleep(item)

    // Symptoms
    suspend fun saveSymptom(item: SymptomEntity) = dao.upsertSymptom(item)
    suspend fun deleteSymptom(item: SymptomEntity) = dao.deleteSymptom(item)

    // Doctor Visits
    suspend fun saveDoctorVisit(item: DoctorVisitEntity) = dao.upsertDoctorVisit(item)
    suspend fun deleteDoctorVisit(item: DoctorVisitEntity) = dao.deleteDoctorVisit(item)

    // Private In-App Photos
    suspend fun saveCapturedPhotoWithWatermark(photo: PhotoEntity): Long {
        val outputFile = resolvePhotoFile(photo.fileName)
        val originalFile = resolveOriginalFile(photo.fileName)
        withContext(Dispatchers.IO) {
            if (outputFile.exists() && !originalFile.exists()) {
                outputFile.copyTo(originalFile, overwrite = true)
            }
        }
        val config = settingsStore.getSettingsOnce().watermarkConfig
        PhotoWatermarkEngine.renderWatermarkedPhoto(
            originalFile = if (originalFile.exists()) originalFile else outputFile,
            outputFile = outputFile,
            timestampMillis = photo.capturedAtMillis,
            locationLabel = photo.locationLabel,
            config = config
        )
        return dao.upsertPhoto(photo)
    }

    suspend fun reapplyWatermark(photo: PhotoEntity, config: WatermarkConfig): Boolean {
        val outputFile = resolvePhotoFile(photo.fileName)
        val originalFile = resolveOriginalFile(photo.fileName)
        val source = if (originalFile.exists()) originalFile else outputFile
        return PhotoWatermarkEngine.renderWatermarkedPhoto(
            originalFile = source,
            outputFile = outputFile,
            timestampMillis = photo.capturedAtMillis,
            locationLabel = photo.locationLabel,
            config = config
        )
    }

    suspend fun updatePhotoDetails(photo: PhotoEntity) = dao.updatePhoto(photo)

    suspend fun deletePhoto(photo: PhotoEntity) = withContext(Dispatchers.IO) {
        dao.deletePhoto(photo)
        resolvePhotoFile(photo.fileName).delete()
        resolveOriginalFile(photo.fileName).delete()
    }

    // Notes & Note Groups
    suspend fun saveNote(note: NoteEntity) = dao.upsertNote(note)
    suspend fun deleteNote(note: NoteEntity) = dao.deleteNote(note)

    suspend fun addNoteGroup(name: String): Boolean {
        val cleaned = name.trim()
        if (cleaned.isBlank() || cleaned.equals("All", ignoreCase = true)) return false
        val current = settingsStore.getSettingsOnce().noteGroups
        if (current.any { it.equals(cleaned, ignoreCase = true) }) return false
        settingsStore.setNoteGroups(current + cleaned)
        return true
    }

    suspend fun renameNoteGroup(oldName: String, newName: String): Boolean {
        val cleaned = newName.trim()
        if (cleaned.isBlank() || cleaned.equals("All", ignoreCase = true)) return false
        val current = settingsStore.getSettingsOnce().noteGroups
        val duplicate = current.any {
            it.equals(cleaned, ignoreCase = true) && !it.equals(oldName, ignoreCase = true)
        }
        if (duplicate) return false
        val updated = current.map { if (it.equals(oldName, ignoreCase = true)) cleaned else it }
        settingsStore.setNoteGroups(updated)
        dao.renameNoteCategory(oldName, cleaned)
        return true
    }

    suspend fun removeNoteGroup(name: String) {
        val current = settingsStore.getSettingsOnce().noteGroups
        val updated = current.filterNot { it.equals(name, ignoreCase = true) }
        settingsStore.setNoteGroups(updated)
        dao.clearNoteCategory(name)
    }

    // Calendar Events
    suspend fun saveCalendarEvent(event: CalendarEventEntity) = dao.upsertCalendarEvent(event)
    suspend fun deleteCalendarEvent(event: CalendarEventEntity) = dao.deleteCalendarEvent(event)

    // Preferences & Security
    suspend fun setThemeMode(mode: ThemeMode) = settingsStore.setThemeMode(mode)
    suspend fun setThemeAccentArgb(argb: Long?) = settingsStore.setThemeAccentArgb(argb)
    suspend fun setLocationTagging(enabled: Boolean) = settingsStore.setLocationTaggingEnabled(enabled)
    suspend fun setNotificationsEnabled(enabled: Boolean) = settingsStore.setNotificationsEnabled(enabled)
    suspend fun setVaccineRemindersEnabled(enabled: Boolean) = settingsStore.setVaccineRemindersEnabled(enabled)
    suspend fun setMedicineRemindersEnabled(enabled: Boolean) = settingsStore.setMedicineRemindersEnabled(enabled)
    suspend fun setAutoLockSeconds(seconds: Int) = settingsStore.setAutoLockSeconds(seconds)
    suspend fun setBiometricEnabled(enabled: Boolean) = settingsStore.setBiometricEnabled(enabled)
    suspend fun setAutoBackupSchedule(schedule: String) = settingsStore.setAutoBackupSchedule(schedule)
    suspend fun setWatermarkConfig(config: WatermarkConfig) = settingsStore.setWatermarkConfig(config)

    suspend fun enablePinLock(pin: String, question: String, answer: String): String {
        val code = securityManager.setupPin(pin, question, answer)
        settingsStore.setPinLockEnabled(true)
        return code
    }

    suspend fun disablePinLock() {
        securityManager.clearPin()
        settingsStore.setPinLockEnabled(false)
        settingsStore.setBiometricEnabled(false)
    }

    // SAF Zero-Permission Local Backup & Restore
    val safBackupState = safBackupManager.state

    fun defaultSafExportFileName(): String = safBackupManager.defaultExportFileName()

    fun setPromptBackupOnOpen(enabled: Boolean) = safBackupManager.setPromptBackupOnOpen(enabled)

    suspend fun saveSafBackupFolder(treeUri: Uri): Result<String> =
        safBackupManager.saveBackupFolder(treeUri)

    suspend fun runDailyAutoBackupIfNeeded(): Result<SafBackupResult>? =
        safBackupManager.runDailyAutoBackupIfNeeded()

    suspend fun backupToSafFolder(): Result<SafBackupResult> =
        safBackupManager.backupToSavedFolder()

    suspend fun exportSafJson(uri: Uri): Result<SafBackupResult> =
        safBackupManager.exportJsonToUri(uri)

    suspend fun restoreSafJson(uri: Uri): Result<SafRestoreResult> =
        safBackupManager.restoreFromJsonUri(uri)

    // Backup & Storage
    suspend fun getStorageStats(): StorageStats = backupManager.calculateStorageStats()

    suspend fun createBackup(uri: Uri, passphrase: String): Result<BackupSummary> =
        backupManager.createEncryptedBackup(uri, passphrase)

    suspend fun restoreBackup(uri: Uri, passphrase: String): Result<BackupSummary> =
        backupManager.restoreEncryptedBackup(uri, passphrase)

    suspend fun exportJson(uri: Uri): Result<Int> =
        backupManager.exportReadableJson(uri)

    suspend fun clearTempCache(): Long = withContext(Dispatchers.IO) {
        var cleared = 0L
        context.cacheDir.walkBottomUp().forEach { file ->
            if (file.isFile) {
                cleared += file.length()
                file.delete()
            }
        }
        cleared
    }
}
