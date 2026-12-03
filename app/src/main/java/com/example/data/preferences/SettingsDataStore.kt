package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import com.example.util.WatermarkConfig
import com.example.util.WatermarkPlacement
import com.example.util.WatermarkSize
import com.example.util.WatermarkStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.balyaDataStore: DataStore<Preferences> by preferencesDataStore(name = "balya_settings")

val DEFAULT_NOTE_GROUPS = listOf("General", "Health", "Milestones", "Other")

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeAccentArgb: Long? = null,
    val locationTaggingEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val vaccineRemindersEnabled: Boolean = true,
    val medicineRemindersEnabled: Boolean = true,
    val pinLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val autoLockSeconds: Int = 60,
    val lastBackupTimestamp: Long = 0L,
    val autoBackupSchedule: String = "MANUAL",
    val watermarkConfig: WatermarkConfig = WatermarkConfig(),
    val hiddenBuiltInTrackers: Set<String> = emptySet(),
    val renamedBuiltInTrackers: Map<String, String> = emptyMap(),
    val noteGroups: List<String> = DEFAULT_NOTE_GROUPS
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_ACCENT_ARGB = longPreferencesKey("theme_accent_argb")
        val LOCATION_TAGGING = booleanPreferencesKey("location_tagging")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val VACCINE_REMINDERS = booleanPreferencesKey("vaccine_reminders")
        val MEDICINE_REMINDERS = booleanPreferencesKey("medicine_reminders")
        val PIN_LOCK_ENABLED = booleanPreferencesKey("pin_lock_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val AUTO_LOCK_SECONDS = intPreferencesKey("auto_lock_seconds")
        val LAST_BACKUP_TIMESTAMP = longPreferencesKey("last_backup_timestamp")
        val AUTO_BACKUP_SCHEDULE = stringPreferencesKey("auto_backup_schedule")
        val WATERMARK_ENABLED = booleanPreferencesKey("watermark_enabled")
        val WATERMARK_STYLE = stringPreferencesKey("watermark_style")
        val WATERMARK_PLACEMENT = stringPreferencesKey("watermark_placement")
        val WATERMARK_SIZE = stringPreferencesKey("watermark_size")
        val WATERMARK_INCLUDE_LOCATION = booleanPreferencesKey("watermark_include_location")
        val HIDDEN_BUILTIN_TRACKERS = stringPreferencesKey("hidden_builtin_trackers")
        val RENAMED_BUILTIN_TRACKERS = stringPreferencesKey("renamed_builtin_trackers")
        val NOTE_GROUPS = stringPreferencesKey("note_groups")
    }

    val settingsFlow: Flow<AppSettings> = context.balyaDataStore.data.map { prefs ->
        AppSettings(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            themeAccentArgb = prefs[Keys.THEME_ACCENT_ARGB],
            locationTaggingEnabled = prefs[Keys.LOCATION_TAGGING] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            vaccineRemindersEnabled = prefs[Keys.VACCINE_REMINDERS] ?: true,
            medicineRemindersEnabled = prefs[Keys.MEDICINE_REMINDERS] ?: true,
            pinLockEnabled = prefs[Keys.PIN_LOCK_ENABLED] ?: false,
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            autoLockSeconds = prefs[Keys.AUTO_LOCK_SECONDS] ?: 60,
            lastBackupTimestamp = prefs[Keys.LAST_BACKUP_TIMESTAMP] ?: 0L,
            autoBackupSchedule = prefs[Keys.AUTO_BACKUP_SCHEDULE] ?: "MANUAL",
            watermarkConfig = WatermarkConfig(
                enabled = prefs[Keys.WATERMARK_ENABLED] ?: true,
                style = runCatching {
                    WatermarkStyle.valueOf(prefs[Keys.WATERMARK_STYLE] ?: WatermarkStyle.MINIMAL_FROST.name)
                }.getOrDefault(WatermarkStyle.MINIMAL_FROST),
                placement = runCatching {
                    WatermarkPlacement.valueOf(prefs[Keys.WATERMARK_PLACEMENT] ?: WatermarkPlacement.BOTTOM_RIGHT.name)
                }.getOrDefault(WatermarkPlacement.BOTTOM_RIGHT),
                size = runCatching {
                    WatermarkSize.valueOf(prefs[Keys.WATERMARK_SIZE] ?: WatermarkSize.MEDIUM.name)
                }.getOrDefault(WatermarkSize.MEDIUM),
                includeLocation = prefs[Keys.WATERMARK_INCLUDE_LOCATION] ?: true
            ),
            hiddenBuiltInTrackers = parseStringSet(prefs[Keys.HIDDEN_BUILTIN_TRACKERS]),
            renamedBuiltInTrackers = parseStringMap(prefs[Keys.RENAMED_BUILTIN_TRACKERS]),
            noteGroups = parseStringList(prefs[Keys.NOTE_GROUPS], DEFAULT_NOTE_GROUPS)
        )
    }

    suspend fun getSettingsOnce(): AppSettings = settingsFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.balyaDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setThemeAccentArgb(argb: Long?) {
        context.balyaDataStore.edit { prefs ->
            if (argb == null) prefs.remove(Keys.THEME_ACCENT_ARGB)
            else prefs[Keys.THEME_ACCENT_ARGB] = argb
        }
    }

    suspend fun setLocationTaggingEnabled(enabled: Boolean) {
        context.balyaDataStore.edit { it[Keys.LOCATION_TAGGING] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.balyaDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setVaccineRemindersEnabled(enabled: Boolean) {
        context.balyaDataStore.edit { it[Keys.VACCINE_REMINDERS] = enabled }
    }

    suspend fun setMedicineRemindersEnabled(enabled: Boolean) {
        context.balyaDataStore.edit { it[Keys.MEDICINE_REMINDERS] = enabled }
    }

    suspend fun setPinLockEnabled(enabled: Boolean) {
        context.balyaDataStore.edit { it[Keys.PIN_LOCK_ENABLED] = enabled }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.balyaDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setAutoLockSeconds(seconds: Int) {
        context.balyaDataStore.edit { it[Keys.AUTO_LOCK_SECONDS] = seconds }
    }

    suspend fun setLastBackupTimestamp(millis: Long) {
        context.balyaDataStore.edit { it[Keys.LAST_BACKUP_TIMESTAMP] = millis }
    }

    suspend fun setAutoBackupSchedule(schedule: String) {
        context.balyaDataStore.edit { it[Keys.AUTO_BACKUP_SCHEDULE] = schedule }
    }

    suspend fun setWatermarkConfig(config: WatermarkConfig) {
        context.balyaDataStore.edit { prefs ->
            prefs[Keys.WATERMARK_ENABLED] = config.enabled
            prefs[Keys.WATERMARK_STYLE] = config.style.name
            prefs[Keys.WATERMARK_PLACEMENT] = config.placement.name
            prefs[Keys.WATERMARK_SIZE] = config.size.name
            prefs[Keys.WATERMARK_INCLUDE_LOCATION] = config.includeLocation
        }
    }

    suspend fun setBuiltInTrackerHidden(tabKey: String, hidden: Boolean) {
        context.balyaDataStore.edit { prefs ->
            val current = parseStringSet(prefs[Keys.HIDDEN_BUILTIN_TRACKERS]).toMutableSet()
            if (hidden) current.add(tabKey) else current.remove(tabKey)
            prefs[Keys.HIDDEN_BUILTIN_TRACKERS] = encodeStringSet(current)
        }
    }

    suspend fun setBuiltInTrackerLabel(tabKey: String, newLabel: String?) {
        context.balyaDataStore.edit { prefs ->
            val current = parseStringMap(prefs[Keys.RENAMED_BUILTIN_TRACKERS]).toMutableMap()
            val cleaned = newLabel?.trim().orEmpty()
            if (cleaned.isBlank()) current.remove(tabKey) else current[tabKey] = cleaned
            prefs[Keys.RENAMED_BUILTIN_TRACKERS] = encodeStringMap(current)
        }
    }

    suspend fun setNoteGroups(groups: List<String>) {
        context.balyaDataStore.edit { prefs ->
            prefs[Keys.NOTE_GROUPS] = encodeStringList(groups)
        }
    }

    suspend fun restoreSettings(settings: AppSettings) {
        context.balyaDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = settings.themeMode.name
            if (settings.themeAccentArgb == null) prefs.remove(Keys.THEME_ACCENT_ARGB)
            else prefs[Keys.THEME_ACCENT_ARGB] = settings.themeAccentArgb
            prefs[Keys.LOCATION_TAGGING] = settings.locationTaggingEnabled
            prefs[Keys.NOTIFICATIONS_ENABLED] = settings.notificationsEnabled
            prefs[Keys.VACCINE_REMINDERS] = settings.vaccineRemindersEnabled
            prefs[Keys.MEDICINE_REMINDERS] = settings.medicineRemindersEnabled
            prefs[Keys.AUTO_LOCK_SECONDS] = settings.autoLockSeconds
            prefs[Keys.AUTO_BACKUP_SCHEDULE] = settings.autoBackupSchedule
            prefs[Keys.HIDDEN_BUILTIN_TRACKERS] = encodeStringSet(settings.hiddenBuiltInTrackers)
            prefs[Keys.RENAMED_BUILTIN_TRACKERS] = encodeStringMap(settings.renamedBuiltInTrackers)
            prefs[Keys.NOTE_GROUPS] = encodeStringList(settings.noteGroups)
        }
    }

    private fun parseStringSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun encodeStringSet(values: Set<String>): String =
        JSONArray().apply { values.forEach { put(it) } }.toString()

    private fun parseStringList(raw: String?, default: List<String>): List<String> {
        if (raw == null) return default
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotBlank()) add(v)
                }
            }
        }.getOrDefault(default)
    }

    private fun encodeStringList(values: List<String>): String =
        JSONArray().apply { values.forEach { put(it) } }.toString()

    private fun parseStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k)
                    if (v.isNotBlank()) put(k, v)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeStringMap(values: Map<String, String>): String =
        JSONObject().apply { values.forEach { (k, v) -> put(k, v) } }.toString()
}
