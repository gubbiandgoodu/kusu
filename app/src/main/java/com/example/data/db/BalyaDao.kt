package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BalyaDao {

    // Baby Profile
    @Query("SELECT * FROM baby_profile WHERE id = 1 LIMIT 1")
    fun observeBabyProfile(): Flow<BabyProfileEntity?>

    @Query("SELECT * FROM baby_profile WHERE id = 1 LIMIT 1")
    suspend fun getBabyProfileOnce(): BabyProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBabyProfile(profile: BabyProfileEntity)

    // Measurements
    @Query("SELECT * FROM measurements ORDER BY timestamp DESC")
    fun observeMeasurements(): Flow<List<MeasurementEntity>>

    @Query("SELECT * FROM measurements ORDER BY timestamp DESC")
    suspend fun getAllMeasurementsOnce(): List<MeasurementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeasurement(item: MeasurementEntity): Long

    @Delete
    suspend fun deleteMeasurement(item: MeasurementEntity)

    // Vaccinations
    @Query("SELECT * FROM vaccinations ORDER BY isCompleted ASC, COALESCE(nextDueDateMillis, administeredDateMillis, createdAt) ASC")
    fun observeVaccinations(): Flow<List<VaccinationEntity>>

    @Query("SELECT * FROM vaccinations")
    suspend fun getAllVaccinationsOnce(): List<VaccinationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVaccination(item: VaccinationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVaccinations(items: List<VaccinationEntity>)

    @Delete
    suspend fun deleteVaccination(item: VaccinationEntity)

    // Medicines & Administration Logs
    @Query("SELECT * FROM medicines ORDER BY isActive DESC, startDateMillis DESC")
    fun observeMedicines(): Flow<List<MedicineEntity>>

    @Query("SELECT * FROM medicines")
    suspend fun getAllMedicinesOnce(): List<MedicineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMedicine(item: MedicineEntity): Long

    @Delete
    suspend fun deleteMedicine(item: MedicineEntity)

    @Query("SELECT * FROM medicine_logs ORDER BY timestamp DESC")
    fun observeMedicineLogs(): Flow<List<MedicineLogEntity>>

    @Query("SELECT * FROM medicine_logs")
    suspend fun getAllMedicineLogsOnce(): List<MedicineLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMedicineLog(item: MedicineLogEntity): Long

    @Delete
    suspend fun deleteMedicineLog(item: MedicineLogEntity)

    // Diapers
    @Query("SELECT * FROM diapers ORDER BY timestamp DESC")
    fun observeDiapers(): Flow<List<DiaperEntity>>

    @Query("SELECT * FROM diapers")
    suspend fun getAllDiapersOnce(): List<DiaperEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDiaper(item: DiaperEntity): Long

    @Delete
    suspend fun deleteDiaper(item: DiaperEntity)

    // Feedings
    @Query("SELECT * FROM feedings ORDER BY timestamp DESC")
    fun observeFeedings(): Flow<List<FeedingEntity>>

    @Query("SELECT * FROM feedings")
    suspend fun getAllFeedingsOnce(): List<FeedingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFeeding(item: FeedingEntity): Long

    @Delete
    suspend fun deleteFeeding(item: FeedingEntity)

    // Sleep
    @Query("SELECT * FROM sleep_logs ORDER BY startTimeMillis DESC")
    fun observeSleeps(): Flow<List<SleepEntity>>

    @Query("SELECT * FROM sleep_logs")
    suspend fun getAllSleepsOnce(): List<SleepEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSleep(item: SleepEntity): Long

    @Delete
    suspend fun deleteSleep(item: SleepEntity)

    // Symptoms
    @Query("SELECT * FROM symptoms ORDER BY timestamp DESC")
    fun observeSymptoms(): Flow<List<SymptomEntity>>

    @Query("SELECT * FROM symptoms")
    suspend fun getAllSymptomsOnce(): List<SymptomEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSymptom(item: SymptomEntity): Long

    @Delete
    suspend fun deleteSymptom(item: SymptomEntity)

    // Doctor Visits
    @Query("SELECT * FROM doctor_visits ORDER BY visitDateMillis DESC")
    fun observeDoctorVisits(): Flow<List<DoctorVisitEntity>>

    @Query("SELECT * FROM doctor_visits")
    suspend fun getAllDoctorVisitsOnce(): List<DoctorVisitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDoctorVisit(item: DoctorVisitEntity): Long

    @Delete
    suspend fun deleteDoctorVisit(item: DoctorVisitEntity)

    // Private In-App Photos
    @Query("SELECT * FROM photos ORDER BY capturedAtMillis DESC")
    fun observePhotos(): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos")
    suspend fun getAllPhotosOnce(): List<PhotoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPhoto(item: PhotoEntity): Long

    @Update
    suspend fun updatePhoto(item: PhotoEntity)

    @Delete
    suspend fun deletePhoto(item: PhotoEntity)

    // Notes
    @Query("SELECT * FROM notes ORDER BY updatedAtMillis DESC")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes")
    suspend fun getAllNotesOnce(): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(item: NoteEntity): Long

    @Delete
    suspend fun deleteNote(item: NoteEntity)

    @Query("UPDATE notes SET category = :newCategory WHERE LOWER(category) = LOWER(:oldCategory)")
    suspend fun renameNoteCategory(oldCategory: String, newCategory: String)

    @Query("UPDATE notes SET category = '' WHERE LOWER(category) = LOWER(:category)")
    suspend fun clearNoteCategory(category: String)

    // Calendar Events
    @Query("SELECT * FROM calendar_events ORDER BY eventDateMillis ASC")
    fun observeCalendarEvents(): Flow<List<CalendarEventEntity>>

    @Query("SELECT * FROM calendar_events")
    suspend fun getAllCalendarEventsOnce(): List<CalendarEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCalendarEvent(item: CalendarEventEntity): Long

    @Delete
    suspend fun deleteCalendarEvent(item: CalendarEventEntity)

    // Custom Measurement Metrics & Entries
    @Query("SELECT * FROM custom_metric_types ORDER BY createdAt ASC")
    fun observeCustomMetricTypes(): Flow<List<CustomMetricTypeEntity>>

    @Query("SELECT * FROM custom_metric_types ORDER BY createdAt ASC")
    suspend fun getAllCustomMetricTypesOnce(): List<CustomMetricTypeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomMetricType(item: CustomMetricTypeEntity): Long

    @Delete
    suspend fun deleteCustomMetricType(item: CustomMetricTypeEntity)

    @Query("SELECT * FROM custom_metric_entries ORDER BY timestamp DESC")
    fun observeCustomMetricEntries(): Flow<List<CustomMetricEntryEntity>>

    @Query("SELECT * FROM custom_metric_entries ORDER BY timestamp DESC")
    suspend fun getAllCustomMetricEntriesOnce(): List<CustomMetricEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomMetricEntry(item: CustomMetricEntryEntity): Long

    @Delete
    suspend fun deleteCustomMetricEntry(item: CustomMetricEntryEntity)

    @Query("DELETE FROM custom_metric_entries WHERE metricTypeId = :metricTypeId")
    suspend fun deleteEntriesForMetricType(metricTypeId: Long)

    // Custom Trackers & Tracker Logs
    @Query("SELECT * FROM custom_trackers ORDER BY createdAt ASC")
    fun observeCustomTrackers(): Flow<List<CustomTrackerEntity>>

    @Query("SELECT * FROM custom_trackers ORDER BY createdAt ASC")
    suspend fun getAllCustomTrackersOnce(): List<CustomTrackerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomTracker(item: CustomTrackerEntity): Long

    @Delete
    suspend fun deleteCustomTracker(item: CustomTrackerEntity)

    @Query("SELECT * FROM tracker_logs ORDER BY timestamp DESC")
    fun observeTrackerLogs(): Flow<List<TrackerLogEntity>>

    @Query("SELECT * FROM tracker_logs ORDER BY timestamp DESC")
    suspend fun getAllTrackerLogsOnce(): List<TrackerLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrackerLog(item: TrackerLogEntity): Long

    @Delete
    suspend fun deleteTrackerLog(item: TrackerLogEntity)

    @Query("DELETE FROM tracker_logs WHERE parentKey = :parentKey")
    suspend fun deleteLogsForParent(parentKey: String)

    // Clear helpers for transactional backup restore
    @Query("DELETE FROM baby_profile") suspend fun clearBabyProfile()
    @Query("DELETE FROM measurements") suspend fun clearMeasurements()
    @Query("DELETE FROM vaccinations") suspend fun clearVaccinations()
    @Query("DELETE FROM medicines") suspend fun clearMedicines()
    @Query("DELETE FROM medicine_logs") suspend fun clearMedicineLogs()
    @Query("DELETE FROM diapers") suspend fun clearDiapers()
    @Query("DELETE FROM feedings") suspend fun clearFeedings()
    @Query("DELETE FROM sleep_logs") suspend fun clearSleeps()
    @Query("DELETE FROM symptoms") suspend fun clearSymptoms()
    @Query("DELETE FROM doctor_visits") suspend fun clearDoctorVisits()
    @Query("DELETE FROM photos") suspend fun clearPhotos()
    @Query("DELETE FROM notes") suspend fun clearNotes()
    @Query("DELETE FROM calendar_events") suspend fun clearCalendarEvents()
    @Query("DELETE FROM custom_metric_types") suspend fun clearCustomMetricTypes()
    @Query("DELETE FROM custom_metric_entries") suspend fun clearCustomMetricEntries()
    @Query("DELETE FROM custom_trackers") suspend fun clearCustomTrackers()
    @Query("DELETE FROM tracker_logs") suspend fun clearTrackerLogs()

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllMeasurements(items: List<MeasurementEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllMedicines(items: List<MedicineEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllMedicineLogs(items: List<MedicineLogEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllDiapers(items: List<DiaperEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllFeedings(items: List<FeedingEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllSleeps(items: List<SleepEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllSymptoms(items: List<SymptomEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllDoctorVisits(items: List<DoctorVisitEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllPhotos(items: List<PhotoEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllNotes(items: List<NoteEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllCalendarEvents(items: List<CalendarEventEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllCustomMetricTypes(items: List<CustomMetricTypeEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllCustomMetricEntries(items: List<CustomMetricEntryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllCustomTrackers(items: List<CustomTrackerEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAllTrackerLogs(items: List<TrackerLogEntity>)

    @Transaction
    suspend fun restoreSnapshot(
        profile: BabyProfileEntity?,
        measurements: List<MeasurementEntity>,
        vaccinations: List<VaccinationEntity>,
        medicines: List<MedicineEntity>,
        medicineLogs: List<MedicineLogEntity>,
        diapers: List<DiaperEntity>,
        feedings: List<FeedingEntity>,
        sleeps: List<SleepEntity>,
        symptoms: List<SymptomEntity>,
        doctorVisits: List<DoctorVisitEntity>,
        photos: List<PhotoEntity>,
        notes: List<NoteEntity>,
        calendarEvents: List<CalendarEventEntity>,
        customMetricTypes: List<CustomMetricTypeEntity> = emptyList(),
        customMetricEntries: List<CustomMetricEntryEntity> = emptyList(),
        customTrackers: List<CustomTrackerEntity> = emptyList(),
        trackerLogs: List<TrackerLogEntity> = emptyList()
    ) {
        clearBabyProfile()
        clearMeasurements()
        clearVaccinations()
        clearMedicines()
        clearMedicineLogs()
        clearDiapers()
        clearFeedings()
        clearSleeps()
        clearSymptoms()
        clearDoctorVisits()
        clearPhotos()
        clearNotes()
        clearCalendarEvents()
        clearCustomMetricTypes()
        clearCustomMetricEntries()
        clearCustomTrackers()
        clearTrackerLogs()

        profile?.let { upsertBabyProfile(it) }
        insertAllMeasurements(measurements)
        insertVaccinations(vaccinations)
        insertAllMedicines(medicines)
        insertAllMedicineLogs(medicineLogs)
        insertAllDiapers(diapers)
        insertAllFeedings(feedings)
        insertAllSleeps(sleeps)
        insertAllSymptoms(symptoms)
        insertAllDoctorVisits(doctorVisits)
        insertAllPhotos(photos)
        insertAllNotes(notes)
        insertAllCalendarEvents(calendarEvents)
        insertAllCustomMetricTypes(customMetricTypes)
        insertAllCustomMetricEntries(customMetricEntries)
        insertAllCustomTrackers(customTrackers)
        insertAllTrackerLogs(trackerLogs)
    }
}
