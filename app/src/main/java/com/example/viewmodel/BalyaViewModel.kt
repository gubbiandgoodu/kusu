package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupSummary
import com.example.data.backup.SafBackupResult
import com.example.data.backup.SafBackupState
import com.example.data.backup.SafRestoreResult
import com.example.data.backup.StorageStats
import com.example.data.db.*
import com.example.data.preferences.AppSettings
import com.example.data.repository.BalyaRepository
import com.example.ui.theme.ThemeMode
import com.example.util.Formatters
import com.example.util.PhotoWatermarkEngine
import com.example.util.WatermarkConfig
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

enum class TimelineCategory {
    MEASUREMENT, VACCINATION, MEDICINE, DIAPER, FEEDING, SLEEP, SYMPTOM, DOCTOR, PHOTO, NOTE
}

data class TimelineEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val timestamp: Long,
    val category: TimelineCategory
)

enum class CalendarItemCategory(val label: String) {
    VACCINATION("Vaccination"),
    MEDICINE("Medication"),
    APPOINTMENT("Doctor Visit"),
    MEASUREMENT("Measurement"),
    MILESTONE("Milestone"),
    CUSTOM("Event")
}

data class UnifiedCalendarItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val dateMillis: Long,
    val category: CalendarItemCategory,
    val sourceEvent: CalendarEventEntity? = null
)

class BalyaViewModel(application: Application) : AndroidViewModel(application) {

    val repository = BalyaRepository(application.applicationContext)

    val babyProfile: StateFlow<BabyProfileEntity> = repository.babyProfile
        .map { it ?: BabyProfileEntity() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BabyProfileEntity())

    val measurements: StateFlow<List<MeasurementEntity>> = repository.measurements
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vaccinations: StateFlow<List<VaccinationEntity>> = repository.vaccinations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val medicines: StateFlow<List<MedicineEntity>> = repository.medicines
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val medicineLogs: StateFlow<List<MedicineLogEntity>> = repository.medicineLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val diapers: StateFlow<List<DiaperEntity>> = repository.diapers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val feedings: StateFlow<List<FeedingEntity>> = repository.feedings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sleeps: StateFlow<List<SleepEntity>> = repository.sleeps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val symptoms: StateFlow<List<SymptomEntity>> = repository.symptoms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val doctorVisits: StateFlow<List<DoctorVisitEntity>> = repository.doctorVisits
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val photos: StateFlow<List<PhotoEntity>> = repository.photos
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notes: StateFlow<List<NoteEntity>> = repository.notes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val calendarEvents: StateFlow<List<CalendarEventEntity>> = repository.calendarEvents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customMetricTypes: StateFlow<List<CustomMetricTypeEntity>> = repository.customMetricTypes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customMetricEntries: StateFlow<List<CustomMetricEntryEntity>> = repository.customMetricEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customTrackers: StateFlow<List<CustomTrackerEntity>> = repository.customTrackers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trackerLogs: StateFlow<List<TrackerLogEntity>> = repository.trackerLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AppSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _storageStats = MutableStateFlow(StorageStats(0, 0, 0, 0))
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    // Active Track module selection (supports deep-linking from Profile to Measure/Vaccines/Medicines)
    private val _selectedTrackTab = MutableStateFlow("MEASURE")
    val selectedTrackTab: StateFlow<String> = _selectedTrackTab.asStateFlow()

    fun selectTrackTab(tabName: String) {
        _selectedTrackTab.value = tabName
    }

    // SAF Backup & Restore State
    val safBackupState: StateFlow<SafBackupState> = repository.safBackupState

    // App Lock State
    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()
    private var lastBackgroundedAt: Long = 0L
    private var initialLockEvaluated = false
    private var suppressNextAutoLock = false

    // Aggregated Recent Timeline for Home Dashboard
    val recentTimeline: StateFlow<List<TimelineEntry>> = combine(
        combine(measurements, vaccinations, medicineLogs, diapers, feedings) { m, v, ml, d, f ->
            buildList {
                m.take(8).forEach { item ->
                    val parts = buildList {
                        item.weightKg?.let { add(Formatters.formatWeight(it)) }
                        item.heightCm?.let { add(Formatters.formatLength(it)) }
                        item.headCircumferenceCm?.let { add("Head ${Formatters.formatLength(it)}") }
                    }
                    add(
                        TimelineEntry(
                            id = "m_${item.id}",
                            title = "Growth Measurement",
                            subtitle = parts.joinToString(" · ").ifBlank { item.notes.ifBlank { "Recorded" } },
                            timestamp = item.timestamp,
                            category = TimelineCategory.MEASUREMENT
                        )
                    )
                }
                v.filter { it.isCompleted }.take(6).forEach { item ->
                    add(
                        TimelineEntry(
                            id = "v_${item.id}",
                            title = "${item.vaccineName} (${item.doseNumber})",
                            subtitle = item.centreOrDoctor.ifBlank { "Vaccination completed" },
                            timestamp = item.administeredDateMillis ?: item.createdAt,
                            category = TimelineCategory.VACCINATION
                        )
                    )
                }
                ml.take(8).forEach { item ->
                    add(
                        TimelineEntry(
                            id = "ml_${item.id}",
                            title = "${item.medicineName} given",
                            subtitle = item.dosageGiven.ifBlank { "Dose administered" },
                            timestamp = item.timestamp,
                            category = TimelineCategory.MEDICINE
                        )
                    )
                }
                d.take(10).forEach { item ->
                    val label = when (item.type) {
                        "WET" -> "Wet diaper"
                        "DIRTY" -> "Dirty diaper"
                        else -> "Mixed diaper"
                    }
                    add(
                        TimelineEntry(
                            id = "d_${item.id}",
                            title = label,
                            subtitle = item.notes.ifBlank { "Diaper change logged" },
                            timestamp = item.timestamp,
                            category = TimelineCategory.DIAPER
                        )
                    )
                }
                f.take(10).forEach { item ->
                    val typeLabel = when (item.type) {
                        "BREAST_LEFT" -> "Nursing (Left)"
                        "BREAST_RIGHT" -> "Nursing (Right)"
                        "BOTTLE" -> "Bottle Feed"
                        else -> "Solids"
                    }
                    val detail = buildList {
                        item.amountMl?.let { add("${it.toInt()} ml") }
                        item.durationMinutes?.let { add("${it} min") }
                        if (item.foodDescription.isNotBlank()) add(item.foodDescription)
                    }.joinToString(" · ").ifBlank { item.notes.ifBlank { "Feeding recorded" } }
                    add(
                        TimelineEntry(
                            id = "f_${item.id}",
                            title = typeLabel,
                            subtitle = detail,
                            timestamp = item.timestamp,
                            category = TimelineCategory.FEEDING
                        )
                    )
                }
            }
        },
        combine(sleeps, symptoms, doctorVisits, photos, notes) { sl, sy, dv, ph, nt ->
            buildList {
                sl.take(8).forEach { item ->
                    val duration = if (item.endTimeMillis != null) {
                        val mins = ((item.endTimeMillis - item.startTimeMillis) / 60_000L).toInt().coerceAtLeast(1)
                        Formatters.formatDurationMinutes(mins)
                    } else "Sleeping now"
                    add(
                        TimelineEntry(
                            id = "sl_${item.id}",
                            title = "Sleep · ${item.quality.lowercase().replaceFirstChar { it.uppercase() }}",
                            subtitle = duration,
                            timestamp = item.startTimeMillis,
                            category = TimelineCategory.SLEEP
                        )
                    )
                }
                sy.take(6).forEach { item ->
                    val temp = item.temperatureC?.let { " · %.1f°C".format(it) }.orEmpty()
                    add(
                        TimelineEntry(
                            id = "sy_${item.id}",
                            title = item.symptomName,
                            subtitle = "${item.severity.lowercase().replaceFirstChar { it.uppercase() }}$temp",
                            timestamp = item.timestamp,
                            category = TimelineCategory.SYMPTOM
                        )
                    )
                }
                dv.take(6).forEach { item ->
                    add(
                        TimelineEntry(
                            id = "dv_${item.id}",
                            title = "Visit: Dr. ${item.doctorName.removePrefix("Dr.").trim()}",
                            subtitle = item.reason.ifBlank { item.clinicName },
                            timestamp = item.visitDateMillis,
                            category = TimelineCategory.DOCTOR
                        )
                    )
                }
                ph.take(6).forEach { item ->
                    add(
                        TimelineEntry(
                            id = "ph_${item.id}",
                            title = item.caption.ifBlank { "Photo captured" },
                            subtitle = item.locationLabel ?: "Saved to private gallery",
                            timestamp = item.capturedAtMillis,
                            category = TimelineCategory.PHOTO
                        )
                    )
                }
                nt.take(6).forEach { item ->
                    val groupLabel = item.category.trim().ifBlank { "Note" }
                    add(
                        TimelineEntry(
                            id = "nt_${item.id}",
                            title = item.title,
                            subtitle = groupLabel,
                            timestamp = item.updatedAtMillis,
                            category = TimelineCategory.NOTE
                        )
                    )
                }
            }
        },
        combine(customMetricTypes, customMetricEntries, customTrackers, trackerLogs) { types, entries, trackers, tLogs ->
            val typeMap = types.associateBy { it.id }
            val trackerMap = trackers.associateBy { "CUSTOM_${it.id}" }
            buildList {
                entries.take(10).forEach { entry ->
                    val type = typeMap[entry.metricTypeId] ?: return@forEach
                    add(
                        TimelineEntry(
                            id = "cm_${entry.id}",
                            title = type.name,
                            subtitle = Formatters.formatCustomValue(entry.value, type.unit) +
                                if (entry.notes.isNotBlank()) " · ${entry.notes}" else "",
                            timestamp = entry.timestamp,
                            category = TimelineCategory.MEASUREMENT
                        )
                    )
                }
                tLogs.take(10).forEach { log ->
                    val parentLabel = trackerMap[log.parentKey]?.name
                        ?: log.parentKey.removePrefix("BUILTIN_").lowercase().replaceFirstChar { it.uppercase() }
                    val subtitle = buildList {
                        if (log.valueText.isNotBlank()) add(log.valueText)
                        if (log.notes.isNotBlank()) add(log.notes)
                    }.joinToString(" · ").ifBlank { "Tracked" }
                    add(
                        TimelineEntry(
                            id = "tl_${log.id}",
                            title = parentLabel,
                            subtitle = subtitle,
                            timestamp = log.timestamp,
                            category = TimelineCategory.NOTE
                        )
                    )
                }
            }
        }
    ) { part1, part2, part3 ->
        (part1 + part2 + part3).sortedByDescending { it.timestamp }.take(25)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Unified Calendar Items aggregating every module
    val unifiedCalendarItems: StateFlow<List<UnifiedCalendarItem>> = combine(
        combine(vaccinations, medicines, doctorVisits) { v, m, dv ->
            buildList {
                v.forEach { vac ->
                    vac.nextDueDateMillis?.let { due ->
                        add(
                            UnifiedCalendarItem(
                                id = "vac_due_${vac.id}",
                                title = "${vac.vaccineName} (${vac.doseNumber})",
                                subtitle = if (vac.isCompleted) "Completed" else "Vaccination due" +
                                    if (vac.centreOrDoctor.isNotBlank()) " · ${vac.centreOrDoctor}" else "",
                                dateMillis = due,
                                category = CalendarItemCategory.VACCINATION
                            )
                        )
                    }
                    vac.administeredDateMillis?.let { admin ->
                        if (vac.nextDueDateMillis == null || Formatters.startOfDay(admin) != Formatters.startOfDay(vac.nextDueDateMillis)) {
                            add(
                                UnifiedCalendarItem(
                                    id = "vac_done_${vac.id}",
                                    title = "${vac.vaccineName} administered",
                                    subtitle = vac.centreOrDoctor.ifBlank { vac.doseNumber },
                                    dateMillis = admin,
                                    category = CalendarItemCategory.VACCINATION
                                )
                            )
                        }
                    }
                }
                m.filter { it.isActive }.forEach { med ->
                    val timeLabel = med.reminderTimeMinutes?.let { Formatters.formatReminderTime(it) }.orEmpty()
                    add(
                        UnifiedCalendarItem(
                            id = "med_start_${med.id}",
                            title = "Medicine: ${med.name}",
                            subtitle = "${med.dosage} · ${med.frequency}" + if (timeLabel.isNotBlank()) " · $timeLabel" else "",
                            dateMillis = med.startDateMillis,
                            category = CalendarItemCategory.MEDICINE
                        )
                    )
                    med.endDateMillis?.let { end ->
                        if (Formatters.startOfDay(end) != Formatters.startOfDay(med.startDateMillis)) {
                            add(
                                UnifiedCalendarItem(
                                    id = "med_end_${med.id}",
                                    title = "Finish ${med.name}",
                                    subtitle = "Course end · ${med.dosage}",
                                    dateMillis = end,
                                    category = CalendarItemCategory.MEDICINE
                                )
                            )
                        }
                    }
                }
                dv.forEach { visit ->
                    add(
                        UnifiedCalendarItem(
                            id = "doc_${visit.id}",
                            title = "Doctor: ${visit.doctorName}",
                            subtitle = visit.reason.ifBlank { visit.clinicName },
                            dateMillis = visit.visitDateMillis,
                            category = CalendarItemCategory.APPOINTMENT
                        )
                    )
                    visit.followUpDateMillis?.let { followUp ->
                        add(
                            UnifiedCalendarItem(
                                id = "doc_fu_${visit.id}",
                                title = "Follow-up: ${visit.doctorName}",
                                subtitle = visit.clinicName.ifBlank { visit.reason },
                                dateMillis = followUp,
                                category = CalendarItemCategory.APPOINTMENT
                            )
                        )
                    }
                }
            }
        },
        combine(measurements, calendarEvents) { meas, events ->
            buildList {
                meas.forEach { m ->
                    val summary = buildList {
                        m.weightKg?.let { add(Formatters.formatWeight(it)) }
                        m.heightCm?.let { add(Formatters.formatLength(it)) }
                        m.headCircumferenceCm?.let { add("HC ${Formatters.formatLength(it)}") }
                    }.joinToString(" · ")
                    add(
                        UnifiedCalendarItem(
                            id = "meas_${m.id}",
                            title = "Growth Check",
                            subtitle = summary.ifBlank { "Measurement logged" },
                            dateMillis = m.timestamp,
                            category = CalendarItemCategory.MEASUREMENT
                        )
                    )
                }
                events.forEach { ev ->
                    val cat = when (ev.category) {
                        "MILESTONE" -> CalendarItemCategory.MILESTONE
                        "APPOINTMENT" -> CalendarItemCategory.APPOINTMENT
                        "REMINDER" -> CalendarItemCategory.MEDICINE
                        else -> CalendarItemCategory.CUSTOM
                    }
                    add(
                        UnifiedCalendarItem(
                            id = "ev_${ev.id}",
                            title = ev.title,
                            subtitle = ev.description,
                            dateMillis = ev.eventDateMillis,
                            category = cat,
                            sourceEvent = ev
                        )
                    )
                }
            }
        },
        combine(customMetricTypes, customMetricEntries) { types, entries ->
            val typeMap = types.associateBy { it.id }
            entries.mapNotNull { entry ->
                val type = typeMap[entry.metricTypeId] ?: return@mapNotNull null
                UnifiedCalendarItem(
                    id = "cmeas_${entry.id}",
                    title = type.name,
                    subtitle = Formatters.formatCustomValue(entry.value, type.unit),
                    dateMillis = entry.timestamp,
                    category = CalendarItemCategory.MEASUREMENT
                )
            }
        }
    ) { first, second, third ->
        (first + second + third).sortedBy { it.dateMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            val currentSettings = repository.settingsStore.getSettingsOnce()
            if (!initialLockEvaluated) {
                initialLockEvaluated = true
                if (currentSettings.pinLockEnabled && repository.securityManager.hasPinConfigured()) {
                    _isLocked.value = true
                }
            }
            refreshStorageStats()
            // Silent automatic daily backup on app open if a folder is configured and today differs
            runCatching { repository.runDailyAutoBackupIfNeeded() }
        }
    }

    fun suppressNextAppLockForExternalPicker() {
        suppressNextAutoLock = true
    }

    fun onAppBackgrounded() {
        lastBackgroundedAt = System.currentTimeMillis()
    }

    fun onAppResumed() {
        viewModelScope.launch {
            if (suppressNextAutoLock) {
                suppressNextAutoLock = false
                lastBackgroundedAt = 0L
            } else {
                val currentSettings = repository.settingsStore.getSettingsOnce()
                if (currentSettings.pinLockEnabled && repository.securityManager.hasPinConfigured() && lastBackgroundedAt > 0L) {
                    val elapsedSec = (System.currentTimeMillis() - lastBackgroundedAt) / 1000L
                    if (elapsedSec >= currentSettings.autoLockSeconds) {
                        _isLocked.value = true
                    }
                }
            }
            // Check again on resume in case day rolled over while app stayed alive
            runCatching { repository.runDailyAutoBackupIfNeeded() }
        }
    }

    fun unlockApp() {
        _isLocked.value = false
        lastBackgroundedAt = 0L
    }

    fun lockNow() {
        if (repository.securityManager.hasPinConfigured()) {
            _isLocked.value = true
        }
    }

    fun emitMessage(message: String) {
        _snackbarMessage.tryEmit(message)
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            _storageStats.value = repository.getStorageStats()
        }
    }

    fun resolvePhotoFile(fileName: String): File = repository.resolvePhotoFile(fileName)
    fun createNewCaptureFile(): File = repository.createNewCaptureFile()

    // Profile actions
    fun saveBabyProfile(profile: BabyProfileEntity) {
        viewModelScope.launch {
            repository.saveBabyProfile(profile)
            emitMessage("Baby profile saved")
        }
    }

    fun updateProfilePhoto(uri: Uri) {
        viewModelScope.launch {
            val saved = repository.saveProfilePhotoFromUri(uri)
            if (saved != null) {
                emitMessage("Profile picture updated")
                refreshStorageStats()
            } else {
                emitMessage("Could not update profile picture")
            }
        }
    }

    fun clearProfilePhoto() {
        viewModelScope.launch {
            repository.clearProfilePhoto()
            emitMessage("Profile picture removed")
            refreshStorageStats()
        }
    }

    // Measurement actions
    fun saveMeasurement(item: MeasurementEntity) {
        viewModelScope.launch {
            repository.saveMeasurement(item)
            emitMessage(if (item.id == 0L) "Measurement saved" else "Measurement updated")
        }
    }

    fun deleteMeasurement(item: MeasurementEntity) {
        viewModelScope.launch {
            repository.deleteMeasurement(item)
            emitMessage("Measurement deleted")
        }
    }

    // Custom Measurement actions
    fun saveCustomMetricType(name: String, unit: String, onCreated: ((Long) -> Unit)? = null) {
        viewModelScope.launch {
            val id = repository.saveCustomMetricType(
                CustomMetricTypeEntity(name = name.trim(), unit = unit.trim())
            )
            emitMessage("Added \"$name\" to measurements")
            onCreated?.invoke(id)
        }
    }

    fun deleteCustomMetricType(type: CustomMetricTypeEntity) {
        viewModelScope.launch {
            repository.deleteCustomMetricType(type)
            emitMessage("Removed \"${type.name}\"")
        }
    }

    fun saveCustomMetricEntry(entry: CustomMetricEntryEntity, metricName: String) {
        viewModelScope.launch {
            repository.saveCustomMetricEntry(entry)
            emitMessage(if (entry.id == 0L) "$metricName saved" else "$metricName updated")
        }
    }

    fun deleteCustomMetricEntry(entry: CustomMetricEntryEntity) {
        viewModelScope.launch {
            repository.deleteCustomMetricEntry(entry)
            emitMessage("Measurement deleted")
        }
    }

    // Vaccination actions
    fun saveVaccination(item: VaccinationEntity) {
        viewModelScope.launch {
            repository.saveVaccination(item)
            emitMessage(if (item.id == 0L) "Vaccination added" else "Vaccination updated")
        }
    }

    fun toggleVaccinationCompleted(item: VaccinationEntity) {
        viewModelScope.launch {
            val nowCompleted = !item.isCompleted
            repository.saveVaccination(
                item.copy(
                    isCompleted = nowCompleted,
                    administeredDateMillis = if (nowCompleted) (item.administeredDateMillis ?: System.currentTimeMillis()) else null
                )
            )
            emitMessage(if (nowCompleted) "${item.vaccineName} marked completed" else "${item.vaccineName} marked pending")
        }
    }

    fun deleteVaccination(item: VaccinationEntity) {
        viewModelScope.launch {
            repository.deleteVaccination(item)
            emitMessage("Vaccination removed")
        }
    }

    fun generateIapSchedule() {
        viewModelScope.launch {
            val dob = babyProfile.value.dateOfBirthMillis
            if (dob == null) {
                emitMessage("Please set your baby's Date of Birth in Settings first")
                return@launch
            }
            repository.generateIapVaccinationSchedule(dob)
            emitMessage("IAP India immunization schedule added")
        }
    }

    // Medicine actions
    fun saveMedicine(item: MedicineEntity) {
        viewModelScope.launch {
            repository.saveMedicine(item)
            emitMessage(if (item.id == 0L) "Medicine added" else "Medicine updated")
        }
    }

    fun deleteMedicine(item: MedicineEntity) {
        viewModelScope.launch {
            repository.deleteMedicine(item)
            emitMessage("Medicine removed")
        }
    }

    fun logMedicineDose(medicine: MedicineEntity, notes: String = "") {
        viewModelScope.launch {
            repository.logMedicineDose(medicine, notes)
            emitMessage("Logged dose for ${medicine.name}")
        }
    }

    fun deleteMedicineLog(log: MedicineLogEntity) {
        viewModelScope.launch {
            repository.deleteMedicineLog(log)
            emitMessage("Dose entry deleted")
        }
    }

    // Diaper actions
    fun saveDiaper(item: DiaperEntity) {
        viewModelScope.launch {
            repository.saveDiaper(item)
            emitMessage(if (item.id == 0L) "Diaper logged" else "Diaper updated")
        }
    }

    fun deleteDiaper(item: DiaperEntity) {
        viewModelScope.launch {
            repository.deleteDiaper(item)
            emitMessage("Diaper entry deleted")
        }
    }

    // Feeding actions
    fun saveFeeding(item: FeedingEntity) {
        viewModelScope.launch {
            repository.saveFeeding(item)
            emitMessage(if (item.id == 0L) "Feeding logged" else "Feeding updated")
        }
    }

    fun deleteFeeding(item: FeedingEntity) {
        viewModelScope.launch {
            repository.deleteFeeding(item)
            emitMessage("Feeding entry deleted")
        }
    }

    // Sleep actions
    fun saveSleep(item: SleepEntity) {
        viewModelScope.launch {
            repository.saveSleep(item)
            emitMessage(if (item.id == 0L) "Sleep logged" else "Sleep updated")
        }
    }

    fun startSleepNow(quality: String = "PEACEFUL") {
        viewModelScope.launch {
            repository.saveSleep(
                SleepEntity(
                    startTimeMillis = System.currentTimeMillis(),
                    endTimeMillis = null,
                    quality = quality
                )
            )
            emitMessage("Sleep timer started")
        }
    }

    fun stopActiveSleep(active: SleepEntity) {
        viewModelScope.launch {
            repository.saveSleep(active.copy(endTimeMillis = System.currentTimeMillis()))
            emitMessage("Sleep session saved")
        }
    }

    fun deleteSleep(item: SleepEntity) {
        viewModelScope.launch {
            repository.deleteSleep(item)
            emitMessage("Sleep entry deleted")
        }
    }

    // Symptoms actions
    fun saveSymptom(item: SymptomEntity) {
        viewModelScope.launch {
            repository.saveSymptom(item)
            emitMessage(if (item.id == 0L) "Symptom recorded" else "Symptom updated")
        }
    }

    fun deleteSymptom(item: SymptomEntity) {
        viewModelScope.launch {
            repository.deleteSymptom(item)
            emitMessage("Symptom deleted")
        }
    }

    // Doctor Visits
    fun saveDoctorVisit(item: DoctorVisitEntity) {
        viewModelScope.launch {
            repository.saveDoctorVisit(item)
            emitMessage(if (item.id == 0L) "Doctor visit saved" else "Doctor visit updated")
        }
    }

    fun deleteDoctorVisit(item: DoctorVisitEntity) {
        viewModelScope.launch {
            repository.deleteDoctorVisit(item)
            emitMessage("Doctor visit deleted")
        }
    }

    // Photos
    private val _photoRenderVersion = MutableStateFlow(0L)
    val photoRenderVersion: StateFlow<Long> = _photoRenderVersion.asStateFlow()

    fun saveCapturedPhoto(
        fileName: String,
        latitude: Double?,
        longitude: Double?,
        locationLabel: String?,
        isFrontCamera: Boolean,
        onSaved: (PhotoEntity) -> Unit
    ) {
        viewModelScope.launch {
            val entity = PhotoEntity(
                fileName = fileName,
                capturedAtMillis = System.currentTimeMillis(),
                latitude = latitude,
                longitude = longitude,
                locationLabel = locationLabel,
                isFrontCamera = isFrontCamera
            )
            val id = repository.saveCapturedPhotoWithWatermark(entity)
            _photoRenderVersion.value += 1L
            refreshStorageStats()
            onSaved(entity.copy(id = id))
        }
    }

    fun reapplyWatermarkToPhoto(photo: PhotoEntity, config: WatermarkConfig, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.setWatermarkConfig(config)
            val ok = repository.reapplyWatermark(photo, config)
            if (ok) {
                _photoRenderVersion.value += 1L
                emitMessage(if (config.enabled) "Watermark updated" else "Watermark removed")
            } else {
                emitMessage("Could not update watermark")
            }
            onDone()
        }
    }

    fun savePhotoToDeviceGallery(photo: PhotoEntity) {
        viewModelScope.launch {
            val file = resolvePhotoFile(photo.fileName)
            val result = PhotoWatermarkEngine.savePhotoToDeviceGallery(
                context = getApplication(),
                file = file,
                displayName = "Kusu_${photo.capturedAtMillis}.jpg"
            )
            result.onSuccess {
                emitMessage("Saved to device gallery (Pictures/Kusu)")
            }.onFailure {
                emitMessage(it.message ?: "Could not save photo to gallery")
            }
        }
    }

    fun sharePhoto(photo: PhotoEntity) {
        val file = resolvePhotoFile(photo.fileName)
        val ok = PhotoWatermarkEngine.sharePhoto(getApplication(), file, photo.caption)
        if (!ok) emitMessage("Could not share photo")
    }

    fun updatePhoto(photo: PhotoEntity) {
        viewModelScope.launch {
            repository.updatePhotoDetails(photo)
            emitMessage("Photo details saved")
        }
    }

    fun deletePhoto(photo: PhotoEntity) {
        viewModelScope.launch {
            repository.deletePhoto(photo)
            refreshStorageStats()
            emitMessage("Photo deleted")
        }
    }

    // Notes & Note Groups
    fun saveNote(note: NoteEntity) {
        viewModelScope.launch {
            repository.saveNote(note.copy(associatedDateMillis = null, updatedAtMillis = System.currentTimeMillis()))
            emitMessage(if (note.id == 0L) "Note saved" else "Note updated")
        }
    }

    fun deleteNote(note: NoteEntity) {
        viewModelScope.launch {
            repository.deleteNote(note)
            emitMessage("Note deleted")
        }
    }

    fun addNoteGroup(name: String, onAdded: (String) -> Unit = {}) {
        viewModelScope.launch {
            val cleaned = name.trim()
            if (repository.addNoteGroup(cleaned)) {
                emitMessage("Group \"$cleaned\" added")
                onAdded(cleaned)
            } else {
                emitMessage("Group name is empty or already exists")
            }
        }
    }

    fun renameNoteGroup(oldName: String, newName: String, onRenamed: (String) -> Unit = {}) {
        viewModelScope.launch {
            val cleaned = newName.trim()
            if (repository.renameNoteGroup(oldName, cleaned)) {
                emitMessage("Renamed to \"$cleaned\"")
                onRenamed(cleaned)
            } else {
                emitMessage("Group name is empty or already exists")
            }
        }
    }

    fun removeNoteGroup(name: String) {
        viewModelScope.launch {
            repository.removeNoteGroup(name)
            emitMessage("Group \"$name\" removed")
        }
    }

    // Calendar Events
    fun saveCalendarEvent(event: CalendarEventEntity) {
        viewModelScope.launch {
            repository.saveCalendarEvent(event)
            emitMessage(if (event.id == 0L) "Event added" else "Event updated")
        }
    }

    fun deleteCalendarEvent(event: CalendarEventEntity) {
        viewModelScope.launch {
            repository.deleteCalendarEvent(event)
            emitMessage("Event deleted")
        }
    }

    // Settings & Security
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { repository.setThemeMode(mode) }
    fun setThemeAccentArgb(argb: Long?) = viewModelScope.launch { repository.setThemeAccentArgb(argb) }
    fun setLocationTagging(enabled: Boolean) = viewModelScope.launch { repository.setLocationTagging(enabled) }
    fun setNotificationsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setNotificationsEnabled(enabled) }
    fun setVaccineRemindersEnabled(enabled: Boolean) = viewModelScope.launch { repository.setVaccineRemindersEnabled(enabled) }
    fun setMedicineRemindersEnabled(enabled: Boolean) = viewModelScope.launch { repository.setMedicineRemindersEnabled(enabled) }
    fun setAutoLockSeconds(seconds: Int) = viewModelScope.launch { repository.setAutoLockSeconds(seconds) }
    fun setBiometricEnabled(enabled: Boolean) = viewModelScope.launch { repository.setBiometricEnabled(enabled) }
    fun setAutoBackupSchedule(schedule: String) = viewModelScope.launch { repository.setAutoBackupSchedule(schedule) }
    fun setWatermarkConfig(config: WatermarkConfig) = viewModelScope.launch { repository.setWatermarkConfig(config) }

    // Custom Trackers, Sub-items & Built-in Tracker Customization
    fun saveCustomTracker(item: CustomTrackerEntity, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = repository.saveCustomTracker(item)
            val resolvedId = if (item.id == 0L) id else item.id
            emitMessage(if (item.id == 0L) "${item.name} tracker added" else "${item.name} updated")
            onSaved(resolvedId)
        }
    }

    fun deleteCustomTracker(item: CustomTrackerEntity) {
        viewModelScope.launch {
            repository.deleteCustomTracker(item)
            emitMessage("${item.name} removed")
        }
    }

    fun saveTrackerLog(item: TrackerLogEntity) {
        viewModelScope.launch {
            repository.saveTrackerLog(item)
            emitMessage(if (item.id == 0L) "Entry logged" else "Entry updated")
        }
    }

    fun deleteTrackerLog(item: TrackerLogEntity) {
        viewModelScope.launch {
            repository.deleteTrackerLog(item)
            emitMessage("Entry deleted")
        }
    }

    fun hideBuiltInTracker(tabKey: String, label: String) {
        viewModelScope.launch {
            repository.setBuiltInTrackerHidden(tabKey, true)
            emitMessage("$label removed from Track")
        }
    }

    fun restoreBuiltInTracker(tabKey: String, label: String) {
        viewModelScope.launch {
            repository.setBuiltInTrackerHidden(tabKey, false)
            emitMessage("$label restored")
        }
    }

    fun renameBuiltInTracker(tabKey: String, newLabel: String?) {
        viewModelScope.launch {
            repository.setBuiltInTrackerLabel(tabKey, newLabel)
            emitMessage(if (newLabel.isNullOrBlank()) "Tracker name reset to default" else "Renamed to ${newLabel.trim()}")
        }
    }

    fun setupPinLock(pin: String, question: String, answer: String, onRecoveryCode: (String) -> Unit) {
        viewModelScope.launch {
            val code = repository.enablePinLock(pin, question, answer)
            onRecoveryCode(code)
            emitMessage("App PIN lock enabled")
        }
    }

    fun disablePinLock() {
        viewModelScope.launch {
            repository.disablePinLock()
            _isLocked.value = false
            emitMessage("App PIN lock disabled")
        }
    }

    // Zero-Permission SAF Local Backup & Restore
    fun defaultSafExportFileName(): String = repository.defaultSafExportFileName()

    fun setPromptBackupOnOpen(enabled: Boolean) {
        repository.setPromptBackupOnOpen(enabled)
    }

    fun selectSafBackupFolder(
        treeUri: Uri,
        runBackupImmediately: Boolean = true,
        onComplete: (Result<String>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val folderResult = repository.saveSafBackupFolder(treeUri)
            folderResult.fold(
                onSuccess = { folderName ->
                    if (runBackupImmediately) {
                        val backupResult = repository.backupToSafFolder()
                        backupResult.fold(
                            onSuccess = { summary ->
                                onComplete(Result.success("Folder set to $folderName · Backed up ${summary.fileName}"))
                            },
                            onFailure = { err ->
                                onComplete(Result.failure(err))
                            }
                        )
                    } else {
                        onComplete(Result.success("Backup folder set to $folderName"))
                    }
                },
                onFailure = { err ->
                    onComplete(Result.failure(err))
                }
            )
        }
    }

    fun backupNowToSafFolder(onComplete: (Result<SafBackupResult>) -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.backupToSafFolder()
            onComplete(result)
        }
    }

    fun exportSafJsonBackup(uri: Uri, onComplete: (Result<SafBackupResult>) -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.exportSafJson(uri)
            onComplete(result)
        }
    }

    fun restoreSafJsonBackup(uri: Uri, onComplete: (Result<SafRestoreResult>) -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.restoreSafJson(uri)
            if (result.isSuccess) {
                refreshStorageStats()
            }
            onComplete(result)
        }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            val cleared = repository.clearTempCache()
            refreshStorageStats()
            emitMessage("Cleared ${Formatters.formatBytes(cleared)} of temporary cache")
        }
    }
}
