package com.kuzma.metr.audio

import android.Manifest
import androidx.annotation.RequiresPermission
import com.kuzma.metr.domain.NoiseSample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

interface NoiseMeterController {
    val samples: StateFlow<NoiseSample>
    val isRecording: StateFlow<Boolean>

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun start(scope: CoroutineScope)

    fun stop()

    suspend fun stopAndJoin()
}
