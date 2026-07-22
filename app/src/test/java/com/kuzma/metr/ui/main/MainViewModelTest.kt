package com.kuzma.metr.ui.main

import com.kuzma.metr.audio.NoiseMeterController
import com.kuzma.metr.domain.NoiseSample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private val dispatcher: TestDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun restartsMeterWhenMeasurementShouldRunButRecordingStaysFalse() = runTest(dispatcher) {
        val meter = FakeNoiseMeter(autoRecord = false)
        val viewModel = MainViewModel(meter)

        viewModel.onPermissionResult(true)
        runCurrent()
        assertEquals(1, meter.startCalls)

        advanceTimeBy(650)
        runCurrent()

        assertTrue(meter.startCalls >= 2)
        viewModel.disposeForTest()
    }

    @Test
    fun doesNotLoopRecoveryWhenMeterSuccessfullyStartsRecording() = runTest(dispatcher) {
        val meter = FakeNoiseMeter(autoRecord = true)
        val viewModel = MainViewModel(meter)

        viewModel.onPermissionResult(true)
        runCurrent()
        assertEquals(1, meter.startCalls)

        advanceTimeBy(800)
        runCurrent()

        assertEquals(1, meter.startCalls)
        viewModel.disposeForTest()
    }

    @Test
    fun forcesStopAndRestartAfterClosingSettings() = runTest(dispatcher) {
        val meter = FakeNoiseMeter(autoRecord = true)
        val viewModel = MainViewModel(meter)

        viewModel.onPermissionResult(true)
        runCurrent()
        assertEquals(1, meter.startCalls)

        viewModel.onSettingsVisibilityChanged(true)
        runCurrent()
        assertEquals(1, meter.stopAndJoinCalls)

        viewModel.onSettingsVisibilityChanged(false)
        runCurrent()
        advanceTimeBy(200)
        runCurrent()

        assertTrue(meter.stopAndJoinCalls >= 2)
        assertTrue(meter.startCalls >= 2)
        viewModel.disposeForTest()
    }

    private class FakeNoiseMeter(
        private val autoRecord: Boolean,
    ) : NoiseMeterController {
        private val _samples = MutableStateFlow(NoiseSample.Empty)
        override val samples: StateFlow<NoiseSample> = _samples

        private val _isRecording = MutableStateFlow(false)
        override val isRecording: StateFlow<Boolean> = _isRecording

        var startCalls = 0
        var stopCalls = 0
        var stopAndJoinCalls = 0

        override fun start(scope: CoroutineScope) {
            startCalls += 1
            if (autoRecord) {
                _isRecording.value = true
            }
        }

        override fun stop() {
            stopCalls += 1
            _isRecording.value = false
        }

        override suspend fun stopAndJoin() {
            stopAndJoinCalls += 1
            _isRecording.value = false
        }
    }
}
