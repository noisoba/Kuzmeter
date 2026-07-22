package com.kuzma.metr.data

import android.content.Context
import androidx.datastore.preferences.core.stringPreferencesKey
import com.kuzma.metr.audio.VoiceType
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
    val appLanguageTag: String? = null,
    val keepScreenOn: Boolean = true,
    val warningsEnabled: Boolean = true,
    val voiceVolume: Float = 1.0f,
    val voiceName: String? = null,
    val voiceType: VoiceType = VoiceType.MALE,
    val voiceEnabled: Boolean = true,
    val censoredMode: Boolean = false,
    val smartDetectionEnabled: Boolean = false,
    val launchCount: Int = 0,
    val lastReviewPromptVersion: Int = 0,
    val premiumUnlocked: Boolean = false,
)

class SettingsRepository(
    private val context: Context,
) {
    val settings: Flow<SettingsState> = context.settingsDataStore.data.map { preferences ->
        SettingsState(
            thresholdDb = preferences[ThresholdDbKey] ?: 80,
            appLanguageTag = preferences[AppLanguageTagKey],
            keepScreenOn = preferences[KeepScreenOnKey] ?: true,
            warningsEnabled = preferences[WarningsEnabledKey] ?: true,
            voiceVolume = preferences[VoiceVolumeKey] ?: 1.0f,
            voiceName = preferences[VoiceNameKey],
            voiceType = VoiceType.fromStorage(preferences[VoiceTypeKey]),
            voiceEnabled = preferences[VoiceEnabledKey] ?: true,
            censoredMode = preferences[CensoredModeKey] ?: false,
            smartDetectionEnabled = preferences[SmartDetectionKey] ?: false,
            launchCount = preferences[LaunchCountKey] ?: 0,
            lastReviewPromptVersion = preferences[LastReviewPromptVersionKey] ?: 0,
            premiumUnlocked = preferences[PremiumUnlockedKey] ?: false,
        )
    }

    suspend fun setThresholdDb(value: Int) {
        context.settingsDataStore.edit { preferences ->
            preferences[ThresholdDbKey] = value.coerceIn(50, 120)
        }
    }

    suspend fun setAppLanguageTag(value: String?) {
        context.settingsDataStore.edit { preferences ->
            if (value.isNullOrBlank()) {
                preferences.remove(AppLanguageTagKey)
            } else {
                preferences[AppLanguageTagKey] = value
            }
        }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[KeepScreenOnKey] = enabled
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

    suspend fun setVoiceName(value: String?) {
        context.settingsDataStore.edit { preferences ->
            if (value.isNullOrBlank()) {
                preferences.remove(VoiceNameKey)
            } else {
                preferences[VoiceNameKey] = value
            }
        }
    }

    suspend fun setVoiceType(value: VoiceType) {
        context.settingsDataStore.edit { preferences ->
            preferences[VoiceTypeKey] = value.name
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

    suspend fun incrementLaunchCount() {
        context.settingsDataStore.edit { preferences ->
            val current = preferences[LaunchCountKey] ?: 0
            preferences[LaunchCountKey] = current + 1
        }
    }

    suspend fun setLastReviewPromptVersion(versionCode: Int) {
        context.settingsDataStore.edit { preferences ->
            preferences[LastReviewPromptVersionKey] = versionCode
        }
    }

    suspend fun setPremiumUnlocked(unlocked: Boolean) {
        context.settingsDataStore.edit { preferences ->
            preferences[PremiumUnlockedKey] = unlocked
        }
    }

    private companion object {
        val ThresholdDbKey = intPreferencesKey("threshold_db")
        val AppLanguageTagKey = stringPreferencesKey("app_language_tag")
        val KeepScreenOnKey = booleanPreferencesKey("keep_screen_on")
        val WarningsEnabledKey = booleanPreferencesKey("warnings_enabled")
        val VoiceVolumeKey = floatPreferencesKey("voice_volume")
        val VoiceNameKey = stringPreferencesKey("voice_name")
        val VoiceTypeKey = stringPreferencesKey("voice_type")
        val VoiceEnabledKey = booleanPreferencesKey("voice_enabled")
        val CensoredModeKey = booleanPreferencesKey("censored_mode")
        val SmartDetectionKey = booleanPreferencesKey("smart_detection_enabled")
        val LaunchCountKey = intPreferencesKey("launch_count")
        val LastReviewPromptVersionKey = intPreferencesKey("last_review_prompt_version")
        val PremiumUnlockedKey = booleanPreferencesKey("premium_unlocked")
    }
}
