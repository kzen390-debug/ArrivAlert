package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AlarmPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.MapProvider
import com.example.data.model.OsmMapStyle
import com.example.data.model.VibrationPattern
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.alarmDataStore: DataStore<Preferences> by preferencesDataStore(name = "arrivalarm_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_RADIUS = intPreferencesKey("default_radius_meters")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val VIBRATION_PATTERN = stringPreferencesKey("vibration_pattern")
        val GRADUAL_VOLUME_RAMP = booleanPreferencesKey("gradual_volume_ramp")
        val HEADPHONE_AWARE = booleanPreferencesKey("headphone_aware")
        val ACCURACY_BUFFER = booleanPreferencesKey("accuracy_buffer_enabled")
        val BATTERY_EFFICIENT_MODE = booleanPreferencesKey("battery_efficient_mode")
        val SNOOZE_MINUTES = intPreferencesKey("snooze_minutes")
        val RINGTONE_URI = stringPreferencesKey("ringtone_uri")
        val RINGTONE_TITLE = stringPreferencesKey("ringtone_title")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MAP_PROVIDER = stringPreferencesKey("map_provider")
        val OSM_MAP_STYLE = stringPreferencesKey("osm_map_style")
    }

    val preferences: Flow<AlarmPreferences> = context.alarmDataStore.data.map { prefs ->
        val legacyVibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true
        val pattern = prefs[Keys.VIBRATION_PATTERN]?.let { raw ->
            VibrationPattern.entries.firstOrNull { it.name == raw }
        } ?: if (legacyVibrationEnabled) VibrationPattern.RAPID_TRANSIT else VibrationPattern.OFF

        AlarmPreferences(
            defaultRadiusMeters = prefs[Keys.DEFAULT_RADIUS] ?: 500,
            vibrationPattern = pattern,
            gradualVolumeRamp = prefs[Keys.GRADUAL_VOLUME_RAMP] ?: true,
            headphoneAware = prefs[Keys.HEADPHONE_AWARE] ?: true,
            accuracyBufferEnabled = prefs[Keys.ACCURACY_BUFFER] ?: true,
            batteryEfficientMode = prefs[Keys.BATTERY_EFFICIENT_MODE] ?: true,
            snoozeMinutes = prefs[Keys.SNOOZE_MINUTES] ?: 2,
            ringtoneUri = prefs[Keys.RINGTONE_URI],
            ringtoneTitle = prefs[Keys.RINGTONE_TITLE] ?: "System Default Alarm",
            themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
                AppThemeMode.entries.firstOrNull { it.name == raw }
            } ?: AppThemeMode.NIGHT_COMMUTE,
            mapProvider = prefs[Keys.MAP_PROVIDER]?.let { raw ->
                MapProvider.entries.firstOrNull { it.name == raw }
            } ?: MapProvider.OPEN_STREET_MAP,
            osmMapStyle = prefs[Keys.OSM_MAP_STYLE]?.let { raw ->
                OsmMapStyle.entries.firstOrNull { it.name == raw }
            } ?: OsmMapStyle.STANDARD_OSM
        )
    }

    suspend fun setDefaultRadiusMeters(radiusMeters: Int) {
        context.alarmDataStore.edit { it[Keys.DEFAULT_RADIUS] = radiusMeters.coerceIn(200, 5000) }
    }

    suspend fun setVibrationPattern(pattern: VibrationPattern) {
        context.alarmDataStore.edit {
            it[Keys.VIBRATION_PATTERN] = pattern.name
            it[Keys.VIBRATION_ENABLED] = pattern != VibrationPattern.OFF
        }
    }

    suspend fun setGradualVolumeRamp(enabled: Boolean) {
        context.alarmDataStore.edit { it[Keys.GRADUAL_VOLUME_RAMP] = enabled }
    }

    suspend fun setHeadphoneAware(enabled: Boolean) {
        context.alarmDataStore.edit { it[Keys.HEADPHONE_AWARE] = enabled }
    }

    suspend fun setAccuracyBufferEnabled(enabled: Boolean) {
        context.alarmDataStore.edit { it[Keys.ACCURACY_BUFFER] = enabled }
    }

    suspend fun setBatteryEfficientMode(enabled: Boolean) {
        context.alarmDataStore.edit { it[Keys.BATTERY_EFFICIENT_MODE] = enabled }
    }

    suspend fun setSnoozeMinutes(minutes: Int) {
        context.alarmDataStore.edit { it[Keys.SNOOZE_MINUTES] = minutes.coerceIn(1, 15) }
    }

    suspend fun setRingtone(uri: String?, title: String) {
        context.alarmDataStore.edit { prefs ->
            if (uri == null) {
                prefs.remove(Keys.RINGTONE_URI)
            } else {
                prefs[Keys.RINGTONE_URI] = uri
            }
            prefs[Keys.RINGTONE_TITLE] = title
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.alarmDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setMapProvider(provider: MapProvider) {
        context.alarmDataStore.edit { it[Keys.MAP_PROVIDER] = provider.name }
    }

    suspend fun setOsmMapStyle(style: OsmMapStyle) {
        context.alarmDataStore.edit { it[Keys.OSM_MAP_STYLE] = style.name }
    }
}
