package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BabyProfileEntity::class,
        MeasurementEntity::class,
        VaccinationEntity::class,
        MedicineEntity::class,
        MedicineLogEntity::class,
        DiaperEntity::class,
        FeedingEntity::class,
        SleepEntity::class,
        SymptomEntity::class,
        DoctorVisitEntity::class,
        PhotoEntity::class,
        NoteEntity::class,
        CalendarEventEntity::class,
        CustomMetricTypeEntity::class,
        CustomMetricEntryEntity::class,
        CustomTrackerEntity::class,
        TrackerLogEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class BalyaDatabase : RoomDatabase() {
    abstract fun balyaDao(): BalyaDao

    companion object {
        @Volatile
        private var INSTANCE: BalyaDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_metric_types` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `unit` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_metric_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `metricTypeId` INTEGER NOT NULL,
                        `value` REAL NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_trackers` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `iconKey` TEXT NOT NULL,
                        `accentKey` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tracker_sub_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `parentKey` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `unit` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tracker_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `parentKey` TEXT NOT NULL,
                        `subItemId` INTEGER,
                        `subItemName` TEXT NOT NULL,
                        `valueText` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `tracker_sub_items`")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tracker_logs_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `parentKey` TEXT NOT NULL,
                        `valueText` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `tracker_logs_new` (`id`, `parentKey`, `valueText`, `timestamp`, `notes`)
                    SELECT `id`, `parentKey`, `valueText`, `timestamp`, `notes` FROM `tracker_logs`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `tracker_logs`")
                db.execSQL("ALTER TABLE `tracker_logs_new` RENAME TO `tracker_logs`")
            }
        }

        fun getInstance(context: Context): BalyaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BalyaDatabase::class.java,
                    "balya_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
