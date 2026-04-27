package com.kuzam.kuzzzmometer.ui.main

import android.Manifest
import android.annotation.SuppressLint
import androidx.annotation.RequiresPermission
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kuzam.kuzzzmometer.audio.NoiseMeter
import com.kuzam.kuzzzmometer.domain.MAX_DB
import com.kuzam.kuzzzmometer.domain.NoiseAnalyzer
import com.kuzam.kuzzzmometer.domain.NoiseSample
import com.kuzam.kuzzzmometer.domain.WARNING_THRESHOLD_DB
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

data class UiState(
    val sample: NoiseSample = NoiseSample.Empty,
    val isRecording: Boolean = false,
    val showWarning: Boolean = false,
    val warningEventId: Int = 0,
    val hasPermission: Boolean = false,
    val permissionRequested: Boolean = false,
)

class MainViewModel : ViewModel() {

    private val meter = NoiseMeter()
    private val _warningThresholdDb = MutableStateFlow(WARNING_THRESHOLD_DB)
    private val _smartDetectionEnabled = MutableStateFlow(true)
    private val analyzer = NoiseAnalyzer(absoluteThresholdDb = WARNING_THRESHOLD_DB)

    private val _hasPermission = MutableStateFlow(false)
    private val _permissionRequested = MutableStateFlow(false)
    private val _showWarning = MutableStateFlow(false)
    private val _warningEventId = MutableStateFlow(0)
    private val _voicePlaybackActive = MutableStateFlow(false)
    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()
    private val _audioPulseEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val audioPulseEvents: SharedFlow<Unit> = _audioPulseEvents

    private var lastWarningAtMs: Long = 0L
    private var suppressTriggersUntilMs: Long = 0L
    private var audioLevelEma: Float = 0f
    private var lastAudioPulseAtMs: Long = 0L

    private val baseState: StateFlow<UiState> = combine(
        meter.samples,
        meter.isRecording,
        _hasPermission,
        _permissionRequested,
        _showWarning,
    ) { sample, recording, perm, requested, warning ->
        UiState(
            sample = sample,
            isRecording = recording,
            hasPermission = perm,
            permissionRequested = requested,
            showWarning = warning,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    val state: StateFlow<UiState> = combine(baseState, _warningEventId) { uiState, warningEventId ->
        uiState.copy(warningEventId = warningEventId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    init {
        meter.samples
            .onEach { sample ->
                val nowMs = System.currentTimeMillis()
                val dtMs = if (lastWarningAtMs == 0L) 0L else nowMs - lastWarningAtMs
                lastWarningAtMs = nowMs

                updateAudioReactivity(sample, nowMs)

                if (_voicePlaybackActive.value) {
                    _showWarning.value = true
                    return@onEach
                }

                if (nowMs < suppressTriggersUntilMs) {
                    return@onEach
                }

                if (_smartDetectionEnabled.value) {
                    analyzer.absoluteThresholdDb = _warningThresholdDb.value
                    when (analyzer.update(sample.db, sample.speechScore, nowMs, dtMs)) {
                        NoiseAnalyzer.Result.Idle -> {
                            _showWarning.value = false
                        }
                        NoiseAnalyzer.Result.Watching -> {
                            _showWarning.value = false
                        }
                        NoiseAnalyzer.Result.Trigger -> {
                            _showWarning.value = true
                            _warningEventId.value += 1
                        }
                    }
                } else {
                    val shouldShow = sample.db >= _warningThresholdDb.value
                    if (!_showWarning.value && shouldShow) {
                        _warningEventId.value += 1
                    }
                    _showWarning.value = shouldShow
                }
            }
            .launchIn(viewModelScope)
    }

    fun onPermissionResult(granted: Boolean) {
        _permissionRequested.value = true
        _hasPermission.value = granted
        if (granted && !meter.isRecording.value) {
            startInternal()
        }
    }

    fun syncPermission(granted: Boolean) {
        _hasPermission.value = granted
    }

    fun onPermissionRequestLaunched() {
        _permissionRequested.value = true
    }

    fun onStartStopClicked() {
        if (meter.isRecording.value) {
            meter.stop()
        } else if (_hasPermission.value) {
            startInternal()
        }
    }

    fun onAppPaused() {
        meter.stop()
    }

    fun onAppResumed() {
        if (_hasPermission.value && !meter.isRecording.value) {
            startInternal()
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
            _showWarning.value = true
        } else {
            suppressTriggersUntilMs = System.currentTimeMillis() + 1_200L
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

    override fun onCleared() {
        meter.stop()
        super.onCleared()
    }
}
