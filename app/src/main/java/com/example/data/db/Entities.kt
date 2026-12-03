package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "baby_profile")
data class BabyProfileEntity(
    @PrimaryKey val id: Int = 1,
    val name: String = "",
    val dateOfBirthMillis: Long? = null,
    val gender: String = "Girl", // "Girl", "Boy", "Other"
    val birthWeightKg: Double? = null,
    val birthHeightCm: Double? = null,
    val birthHeadCircumferenceCm: Double? = null,
    val bloodGroup: String = "",
    val pediatricianName: String = "",
    val profilePhotoPath: String? = null
)

@Entity(tableName = "measurements")
data class MeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val weightKg: Double? = null,
    val heightCm: Double? = null,
    val headCircumferenceCm: Double? = null,
    val muacCm: Double? = null,
    val temperatureC: Double? = null,
    val notes: String = ""
)

@Entity(tableName = "vaccinations")
data class VaccinationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vaccineName: String,
    val doseNumber: String = "Dose 1",
    val administeredDateMillis: Long? = null,
    val nextDueDateMillis: Long? = null,
    val centreOrDoctor: String = "",
    val notes: String = "",
    val isCompleted: Boolean = false,
    val reminderEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "medicines")
data class MedicineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dosage: String,
    val frequency: String,
    val startDateMillis: Long = System.currentTimeMillis(),
    val endDateMillis: Long? = null,
    val reminderTimeMinutes: Int? = 540, // 09:00 AM default
    val reminderEnabled: Boolean = true,
    val notes: String = "",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "medicine_logs")
data class MedicineLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicineId: Long,
    val medicineName: String,
    val dosageGiven: String,
    val timestamp: Long = System.currentTimeMillis(),
    val notes: String = ""
)

@Entity(tableName = "diapers")
data class DiaperEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // WET, DIRTY, MIXED
    val timestamp: Long = System.currentTimeMillis(),
    val notes: String = ""
)

@Entity(tableName = "feedings")
data class FeedingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // BREAST_LEFT, BREAST_RIGHT, BOTTLE, SOLIDS
    val amountMl: Double? = null,
    val durationMinutes: Int? = null,
    val foodDescription: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val notes: String = ""
)

@Entity(tableName = "sleep_logs")
data class SleepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTimeMillis: Long,
    val endTimeMillis: Long? = null,
    val quality: String = "PEACEFUL", // PEACEFUL, RESTLESS, NAP
    val notes: String = ""
)

@Entity(tableName = "symptoms")
data class SymptomEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val symptomName: String,
    val severity: String = "MILD", // MILD, MODERATE, SEVERE
    val temperatureC: Double? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val notes: String = ""
)

@Entity(tableName = "doctor_visits")
data class DoctorVisitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val doctorName: String,
    val clinicName: String = "",
    val reason: String,
    val diagnosis: String = "",
    val prescription: String = "",
    val visitDateMillis: Long = System.currentTimeMillis(),
    val followUpDateMillis: Long? = null,
    val notes: String = ""
)

@Entity(tableName = "photos")
data class PhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val capturedAtMillis: Long = System.currentTimeMillis(),
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationLabel: String? = null,
    val caption: String = "",
    val notes: String = "",
    val isFrontCamera: Boolean = false
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val category: String = "GENERAL", // GENERAL, HEALTH, MILESTONES, OTHER
    val associatedDateMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "calendar_events")
data class CalendarEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val eventDateMillis: Long,
    val category: String = "CUSTOM", // MILESTONE, APPOINTMENT, REMINDER, CUSTOM
    val reminderEnabled: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_metric_types")
data class CustomMetricTypeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val unit: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_metric_entries")
data class CustomMetricEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val metricTypeId: Long,
    val value: Double,
    val timestamp: Long = System.currentTimeMillis(),
    val notes: String = ""
)

@Entity(tableName = "custom_trackers")
data class CustomTrackerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val iconKey: String = "STAR",
    val accentKey: String = "SAGE",
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tracker_logs")
data class TrackerLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val parentKey: String,
    val valueText: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val notes: String = ""
)
