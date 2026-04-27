package com.kuzam.kuzzzmometer.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "kuzzzmometer_settings")

data class SettingsState(
    val thresholdDb: Int = 80,
    val warningsEnabled: Boolean = true,
    val voiceVolume: Float = 1.0f,
    val voiceEnabled: Boolean = true,
    val censoredMode: Boolean = false,
    val smartDetectionEnabled: Boolean = true,
)

class SettingsRepository(
    private val context: Context,
) {
    val settings: Flow<SettingsState> = context.settingsDataStore.data.map { preferences ->
        SettingsState(
            thresholdDb = preferences[ThresholdDbKey] ?: 80,
            warningsEnabled = preferences[WarningsEnabledKey] ?: true,
            voiceVolume = preferences[VoiceVolumeKey] ?: 1.0f,
            voiceEnabled = preferences[VoiceEnabledKey] ?: true,
            censoredMode = preferences[CensoredModeKey] ?: false,
            smartDetectionEnabled = preferences[SmartDetectionKey] ?: true,
        )
    }

    suspend fun setThresholdDb(value: Int) {
        context.settingsDataStore.edit { preferences ->
            preferences[ThresholdDbKey] = value.coerceIn(50, 120)
        }
    }

    suspend fun setWarningsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[WarningsEnabledKey] = enabled
        }
    }

    suspend fun setVoiceVolume(value: Float) {
        context.settingsDataStore.edit { preferences ->
            preferences[VoiceVolumeKey] = value.coerceIn(0f, 2f)
        }
    }

    suspend fun setVoiceEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[VoiceEnabledKey] = enabled
        }
    }

    suspend fun setCensoredMode(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[CensoredModeKey] = enabled
        }
    }

    suspend fun setSmartDetectionEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[SmartDetectionKey] = enabled
        }
    }

    private companion object {
        val ThresholdDbKey = intPreferencesKey("threshold_db")
        val WarningsEnabledKey = booleanPreferencesKey("warnings_enabled")
        val VoiceVolumeKey = floatPreferencesKey("voice_volume")
        val VoiceEnabledKey = booleanPreferencesKey("voice_enabled")
        val CensoredModeKey = booleanPreferencesKey("censored_mode")
        val SmartDetectionKey = booleanPreferencesKey("smart_detection_enabled")
    }
}
