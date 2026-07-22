package com.kuzma.metr.ui.main

import android.Manifest
import android.annotation.SuppressLint
import android.util.Log
import androidx.annotation.RequiresPermission
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kuzma.metr.audio.NoiseMeter
import com.kuzma.metr.audio.NoiseMeterController
import com.kuzma.metr.domain.MAX_DB
import com.kuzma.metr.domain.NoiseAnalyzer
import com.kuzma.metr.domain.NoiseSample
import com.kuzma.metr.domain.WARNING_THRESHOLD_DB
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class UiState(
    val sample: NoiseSample = NoiseSample.Empty,
    val isRecording: Boolean = false,
    val showWarning: Boolean = false,
    val warningEventId: Int = 0,
    val hasPermission: Boolean = false,
    val permissionRequested: Boolean = false,
    val settingsVisible: Boolean = false,
)

class MainViewModel(
    private val meter: NoiseMeterController = NoiseMeter(),
) : ViewModel() {

    private val _warningThresholdDb = MutableStateFlow(WARNING_THRESHOLD_DB)
    private val _smartDetectionEnabled = MutableStateFlow(true)
    private val analyzer = NoiseAnalyzer(absoluteThresholdDb = WARNING_THRESHOLD_DB)

    private val _hasPermission = MutableStateFlow(false)
    private val _permissionRequested = MutableStateFlow(false)
    private val _showWarning = MutableStateFlow(false)
    private val _warningEventId = MutableStateFlow(0)
    private val _voicePlaybackActive = MutableStateFlow(false)
    private val _settingsVisible = MutableStateFlow(false)
    private val _appInForeground = MutableStateFlow(true)
    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()
    private val _audioPulseEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val audioPulseEvents: SharedFlow<Unit> = _audioPulseEvents

    private var lastWarningAtMs: Long = 0L
    private var suppressTriggersUntilMs: Long = 0L
    private var audioLevelEma: Float = 0f
    private var lastAudioPulseAtMs: Long = 0L
    private var restartJob: Job? = null
    private var recoveryJob: Job? = null
    private var warningHideJob: Job? = null
    private var warningVisibleUntilMs: Long = 0L
    private var warningReentryBlockedUntilMs: Long = 0L
    private var sampleWatchdogJob: Job? = null
    private var lastSampleTimestampMs: Long = 0L

    private val baseState: StateFlow<UiState> = combine(
        combine(
            meter.samples,
            meter.isRecording,
            _hasPermission,
            _permissionRequested,
            _showWarning,
        ) { sample, recording, perm, requested, warning ->
            StateSnapshot(sample, recording, perm, requested, warning)
        },
        _settingsVisible,
    ) { snapshot, settingsVisible ->
        UiState(
            sample = snapshot.sample,
            isRecording = snapshot.recording,
            hasPermission = snapshot.hasPermission,
            permissionRequested = snapshot.permissionRequested,
            showWarning = snapshot.showWarning,
            settingsVisible = settingsVisible,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    val state: StateFlow<UiState> = combine(baseState, _warningEventId) { uiState, warningEventId ->
        uiState.copy(warningEventId = warningEventId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    init {
        combine(
            _hasPermission,
            _settingsVisible,
            _voicePlaybackActive,
            _appInForeground,
        ) { hasPermission, settingsVisible, voicePlaybackActive, appInForeground ->
            hasPermission && !settingsVisible && !voicePlaybackActive && appInForeground
        }
            .distinctUntilChanged()
            .onEach { shouldMeasure ->
                applyMeasurementState(shouldMeasure)
            }
            .launchIn(viewModelScope)

        combine(
            _hasPermission,
            _settingsVisible,
            _voicePlaybackActive,
            _appInForeground,
            meter.isRecording,
        ) { hasPermission, settingsVisible, voicePlaybackActive, appInForeground, isRecording ->
            MeasurementSnapshot(
                shouldMeasure = hasPermission && !settingsVisible && !voicePlaybackActive && appInForeground,
                isRecording = isRecording,
            )
        }
            .distinctUntilChanged()
            .onEach { snapshot ->
                if (snapshot.shouldMeasure && !snapshot.isRecording) {
                    recoveryJob?.cancel()
                    recoveryJob = viewModelScope.launch {
                        delay(MEASUREMENT_RECOVERY_DELAY_MS)
                        if (shouldMeasureNow() && !meter.isRecording.value) {
                            applyMeasurementState(shouldMeasure = true, forceRestart = true)
                        }
                    }
                } else {
                    recoveryJob?.cancel()
                }
            }
            .launchIn(viewModelScope)

        meter.samples
            .onEach { sample ->
                val nowMs = System.currentTimeMillis()
                lastSampleTimestampMs = sample.timestampMs
                val dtMs = if (lastWarningAtMs == 0L) 0L else nowMs - lastWarningAtMs
                lastWarningAtMs = nowMs

                updateAudioReactivity(sample, nowMs)

                if (_settingsVisible.value) {
                    hideWarningImmediately()
                    return@onEach
                }

                if (_voicePlaybackActive.value) {
                    showWarning(nowMs, triggerEvent = false)
                    return@onEach
                }

                if (nowMs < suppressTriggersUntilMs) {
                    keepWarningVisibleIfNeeded(nowMs)
                    return@onEach
                }

                if (_smartDetectionEnabled.value) {
                    analyzer.absoluteThresholdDb = _warningThresholdDb.value
                    when (analyzer.update(sample.db, sample.speechScore, nowMs, dtMs)) {
                        NoiseAnalyzer.Result.Idle -> {
                            releaseWarningIfAllowed(nowMs)
                        }
                        NoiseAnalyzer.Result.Watching -> {
                            keepWarningVisibleIfNeeded(nowMs)
                        }
                        NoiseAnalyzer.Result.Trigger -> {
                            if (nowMs >= warningReentryBlockedUntilMs) {
                                showWarning(nowMs, triggerEvent = true)
                            } else {
                                keepWarningVisibleIfNeeded(nowMs)
                            }
                        }
                    }
                } else {
                    val shouldShow = sample.db >= _warningThresholdDb.value
                    if (shouldShow) {
                        if (nowMs >= warningReentryBlockedUntilMs) {
                            showWarning(nowMs, triggerEvent = !_showWarning.value)
                        } else {
                            keepWarningVisibleIfNeeded(nowMs)
                        }
                    } else {
                        releaseWarningIfAllowed(nowMs)
                    }
                }
            }
            .launchIn(viewModelScope)

        sampleWatchdogJob = viewModelScope.launch {
            while (true) {
                delay(SAMPLE_STALL_CHECK_INTERVAL_MS)
                val nowMs = System.currentTimeMillis()
                val sampleAgeMs = if (lastSampleTimestampMs == 0L) Long.MAX_VALUE else nowMs - lastSampleTimestampMs
                if (
                    shouldMeasureNow() &&
                    meter.isRecording.value &&
                    sampleAgeMs > SAMPLE_STALL_RESTART_MS
                ) {
                    debugLog("sample watchdog restart: sampleAgeMs=$sampleAgeMs isRecording=${meter.isRecording.value}")
                    applyMeasurementState(shouldMeasure = true, forceRestart = true)
                }
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _permissionRequested.value = true
        _hasPermission.value = granted
    }

    fun syncPermission(granted: Boolean) {
        _hasPermission.value = granted
    }

    fun onPermissionRequestLaunched() {
        _permissionRequested.value = true
    }

    fun onStartStopClicked() {
        if (meter.isRecording.value) {
            restartJob?.cancel()
            meter.stop()
        } else if (_hasPermission.value) {
            startInternal()
        }
    }

    fun onAppPaused() {
        _appInForeground.value = false
    }

    fun onAppResumed() {
        _appInForeground.value = true
        if (shouldMeasureNow()) {
            applyMeasurementState(shouldMeasure = true, forceRestart = true)
        }
    }

    fun onSettingsVisibilityChanged(visible: Boolean) {
        _settingsVisible.value = visible
        if (visible) {
            analyzer.reset()
            hideWarningImmediately()
            _warningEventId.value = 0
        } else {
            analyzer.reset()
            hideWarningImmediately()
            suppressTriggersUntilMs = System.currentTimeMillis() + 1_500L
            if (shouldMeasureNow()) {
                applyMeasurementState(shouldMeasure = true, forceRestart = true)
            }
        }
    }

    fun setWarningThresholdDb(value: Float) {
        _warningThresholdDb.value = value.coerceIn(50f, 120f)
    }

    fun setSmartDetectionEnabled(enabled: Boolean) {
        _smartDetectionEnabled.value = enabled
    }

    fun onVoicePlaybackChanged(active: Boolean) {
        _voicePlaybackActive.value = active
        if (active) {
            analyzer.reset()
            showWarning(System.currentTimeMillis(), triggerEvent = false)
        } else {
            analyzer.reset()
            hideWarningImmediately()
            suppressTriggersUntilMs = System.currentTimeMillis() + 2_200L
            if (shouldMeasureNow()) {
                applyMeasurementState(shouldMeasure = true, forceRestart = true)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startInternal() {
        meter.start(viewModelScope)
    }

    private fun updateAudioReactivity(sample: NoiseSample, nowMs: Long) {
        val normalizedLevel = (sample.db / MAX_DB).coerceIn(0f, 1f)
        val smoothedLevel = _audioLevel.value + (normalizedLevel - _audioLevel.value) * 0.18f
        _audioLevel.value = smoothedLevel

        audioLevelEma += (smoothedLevel - audioLevelEma) * 0.16f
        val isPulse = smoothedLevel > 0.10f &&
            smoothedLevel > audioLevelEma + 0.12f &&
            nowMs - lastAudioPulseAtMs >= 240L
        if (isPulse) {
            lastAudioPulseAtMs = nowMs
            _audioPulseEvents.tryEmit(Unit)
        }
    }

    private fun shouldMeasureNow(): Boolean =
        _hasPermission.value &&
            !_settingsVisible.value &&
            !_voicePlaybackActive.value &&
            _appInForeground.value

    private fun applyMeasurementState(shouldMeasure: Boolean, forceRestart: Boolean = false) {
        debugLog("applyMeasurementState shouldMeasure=$shouldMeasure forceRestart=$forceRestart isRecording=${meter.isRecording.value}")
        restartJob?.cancel()
        restartJob = viewModelScope.launch {
            if (!shouldMeasure) {
                meter.stopAndJoin()
                return@launch
            }

            if (forceRestart) {
                meter.stopAndJoin()
                delay(140L)
            }

            startInternal()
        }
    }

    override fun onCleared() {
        restartJob?.cancel()
        recoveryJob?.cancel()
        sampleWatchdogJob?.cancel()
        warningHideJob?.cancel()
        meter.stop()
        super.onCleared()
    }

    internal fun disposeForTest() {
        viewModelScope.cancel()
        onCleared()
    }

    private fun showWarning(nowMs: Long, triggerEvent: Boolean) {
        warningHideJob?.cancel()
        warningVisibleUntilMs = maxOf(warningVisibleUntilMs, nowMs + WARNING_MIN_VISIBLE_MS)
        if (!_showWarning.value && triggerEvent) {
            _warningEventId.value += 1
        }
        _showWarning.value = true
    }

    private fun keepWarningVisibleIfNeeded(nowMs: Long) {
        if (_showWarning.value && nowMs < warningVisibleUntilMs) {
            _showWarning.value = true
        }
    }

    private fun releaseWarningIfAllowed(nowMs: Long) {
        if (!_showWarning.value) return
        if (nowMs < warningVisibleUntilMs) {
            if (warningHideJob?.isActive != true) {
                warningHideJob = viewModelScope.launch {
                    delay((warningVisibleUntilMs - nowMs).coerceAtLeast(0L))
                    if (!_voicePlaybackActive.value && !_settingsVisible.value) {
                        _showWarning.value = false
                        warningReentryBlockedUntilMs =
                            System.currentTimeMillis() + WARNING_REENTRY_COOLDOWN_MS
                    }
                }
            }
        } else {
            _showWarning.value = false
            warningReentryBlockedUntilMs = nowMs + WARNING_REENTRY_COOLDOWN_MS
        }
    }

    private fun hideWarningImmediately() {
        warningHideJob?.cancel()
        _showWarning.value = false
        warningVisibleUntilMs = 0L
        warningReentryBlockedUntilMs = 0L
    }

    private data class StateSnapshot(
        val sample: NoiseSample,
        val recording: Boolean,
        val hasPermission: Boolean,
        val permissionRequested: Boolean,
        val showWarning: Boolean,
    )

    private data class MeasurementSnapshot(
        val shouldMeasure: Boolean,
        val isRecording: Boolean,
    )

    private fun debugLog(message: String) {
        runCatching { Log.d(TAG, message) }
    }

    private companion object {
        private const val TAG = "KuzmetrMainVM"
        const val WARNING_MIN_VISIBLE_MS = 1_600L
        const val WARNING_REENTRY_COOLDOWN_MS = 1_100L
        const val MEASUREMENT_RECOVERY_DELAY_MS = 450L
        const val SAMPLE_STALL_CHECK_INTERVAL_MS = 900L
        const val SAMPLE_STALL_RESTART_MS = 1_500L
    }
}
