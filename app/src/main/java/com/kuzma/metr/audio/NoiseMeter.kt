package com.kuzma.metr.audio

import android.Manifest
import android.annotation.SuppressLint
import android.os.Build
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import androidx.annotation.RequiresPermission
import com.kuzma.metr.domain.MAX_DB
import com.kuzma.metr.domain.MIN_DB
import com.kuzma.metr.domain.NoiseSample
import com.kuzma.metr.domain.NoiseZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Захват звука с микрофона и расчёт уровня шума в децибелах.
 *
 * Алгоритм:
 *  1. Открываем [AudioRecord] (PCM 16-bit, моно, 44100 Гц).
 *  2. Пакетами читаем сэмплы.
 *  3. Считаем RMS, переводим в dBFS, затем в dB SPL через референс full scale.
 *  4. Применяем быстрое сглаживание на росте и более мягкое на спаде,
 *     чтобы пики не терялись, а шкала не дёргалась.
 *  5. Поддерживаем min/max/avg за сессию.
 *  6. Эмитим [NoiseSample] в [samples] StateFlow.
 *
 * ВАЖНО: микрофоны Android-устройств не калиброваны. Значения — ориентировочные.
 * Параметр [calibrationOffsetDb] позволяет пользователю сместить шкалу.
 */
class NoiseMeter(
    private val sampleRate: Int = SAMPLE_RATE,
    private val smoothingAlpha: Float = SMOOTHING_ALPHA,
    private val peakAttackAlpha: Float = PEAK_ATTACK_ALPHA,
    private var calibrationOffsetDb: Float = DEFAULT_CALIBRATION_DB,
) : NoiseMeterController {
    private val _samples = MutableStateFlow(NoiseSample.Empty)
    override val samples: StateFlow<NoiseSample> = _samples.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    override val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private var job: Job? = null
    private var record: AudioRecord? = null

    // session stats
    private var smoothedDb: Float = MIN_DB
    private var lastProcessedDb: Float = MIN_DB
    private var minDb: Float = Float.POSITIVE_INFINITY
    private var maxDb: Float = Float.NEGATIVE_INFINITY
    private var sumDb: Double = 0.0
    private var count: Long = 0
    private val spectrumNoiseFloorDb = FloatArray(SPECTRUM_BAND_COUNT) { -90f }

    fun setCalibrationOffset(db: Float) {
        calibrationOffsetDb = db
    }

    /**
     * Запустить измерение. Требует разрешения [Manifest.permission.RECORD_AUDIO].
     * Если уже идёт — повторный вызов игнорируется.
     */
    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    override fun start(scope: CoroutineScope) {
        val activeJob = job
        if (activeJob?.isActive == true) {
            debugLog("start skipped: active job is already recording")
            return
        }
        if (_isRecording.value) {
            warnLog("start recovering stale recording flag")
            runCatching { record?.stop() }
            record?.release()
            record = null
            _isRecording.value = false
        }
        resetStats()

        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) {
            warnLog("start aborted: invalid minBuffer=$minBuffer")
            return
        }

        // Берём буфер с запасом, чтобы не было overrun.
        val bufferSize = max(minBuffer * 2, sampleRate / 5 * 2) // ~200 ms
        val readChunk = sampleRate / 20 // ~50 ms (20 обновлений в секунду)

        val rec = createAudioRecord(bufferSize) ?: run {
            warnLog("start aborted: createAudioRecord returned null")
            return
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            warnLog("start aborted: record.state=${rec.state}")
            rec.release()
            return
        }
        record = rec

        debugLog("startRecording: bufferSize=$bufferSize readChunk=$readChunk sourceActive")
        rec.startRecording()
        _isRecording.value = true

        job = scope.launch(Dispatchers.IO) {
            val buffer = ShortArray(readChunk)
            try {
                while (isActive) {
                    val read = rec.read(buffer, 0, buffer.size)
                    if (read <= 0) {
                        if (read < 0) {
                            warnLog("AudioRecord.read returned error=$read")
                        }
                        continue
                    }
                    val rms = computeRms(buffer, read)
                    val speechScore = computeSpeechScore(buffer, read)
                    val rawDb = (rmsToDb(rms) + calibrationOffsetDb).coerceAtLeast(0f)
                    val compensatedDb = applyDeviceCompensation(rawDb)
                    val handledDb = suppressHandlingNoise(
                        candidateDb = compensatedDb,
                        speechScore = speechScore,
                    )
                    val gatedDb = applyNoiseGate(handledDb)
                    val spectrum = computeSpectrum(buffer, read, gatedDb)
                    val clamped = gatedDb.coerceIn(MIN_DB, MAX_DB)
                    val alpha = if (clamped >= smoothedDb) peakAttackAlpha else smoothingAlpha
                    smoothedDb = alpha * clamped + (1f - alpha) * smoothedDb
                    lastProcessedDb = smoothedDb

                    minDb = min(minDb, smoothedDb)
                    maxDb = max(maxDb, smoothedDb)
                    sumDb += smoothedDb
                    count += 1

                    _samples.value = NoiseSample(
                        db = smoothedDb,
                        zone = NoiseZone.fromDb(smoothedDb),
                        min = if (minDb.isFinite()) minDb else smoothedDb,
                        max = if (maxDb.isFinite()) maxDb else smoothedDb,
                        avg = if (count > 0) (sumDb / count).toFloat() else smoothedDb,
                        speechScore = speechScore,
                        spectrum = spectrum,
                        timestampMs = System.currentTimeMillis(),
                    )
                }
            } finally {
                debugLog("recording loop finished")
                runCatching { rec.stop() }
                rec.release()
                record = null
                _isRecording.value = false
            }
        }
    }

    /** Остановить измерение и освободить микрофон. */
    override fun stop() {
        debugLog("stop requested")
        job?.cancel()
        job = null
        _isRecording.value = false
    }

    override suspend fun stopAndJoin() {
        debugLog("stopAndJoin requested")
        val activeJob = job
        job = null
        activeJob?.cancelAndJoin()
        _isRecording.value = false
    }

    private fun resetStats() {
        smoothedDb = MIN_DB
        minDb = Float.POSITIVE_INFINITY
        maxDb = Float.NEGATIVE_INFINITY
        sumDb = 0.0
        count = 0
        spectrumNoiseFloorDb.fill(-90f)
        _samples.value = NoiseSample.Empty
    }

    private fun computeRms(buffer: ShortArray, length: Int): Double {
        var sumSquares = 0.0
        for (i in 0 until length) {
            val v = buffer[i].toDouble()
            sumSquares += v * v
        }
        return sqrt(sumSquares / length)
    }

    /**
     * Грубая оценка "похоже ли на речь" через энергию в речевой полосе.
     * 1. Суммируем энергию нескольких частот в диапазоне 300..3400 Гц.
     * 2. Сравниваем её с низкочастотным/высокочастотным шумом.
     * Возвращаем коэффициент 0..1.
     */
    private fun computeSpeechScore(buffer: ShortArray, length: Int): Float {
        val speechEnergy = SPEECH_FREQUENCIES.sumOf { freq ->
            goertzelEnergy(buffer, length, freq)
        }
        val noiseEnergy = NOISE_FREQUENCIES.sumOf { freq ->
            goertzelEnergy(buffer, length, freq)
        } + 1e-9

        return (speechEnergy / (speechEnergy + noiseEnergy)).toFloat().coerceIn(0f, 1f)
    }

    private fun goertzelEnergy(buffer: ShortArray, length: Int, targetFreq: Double): Double {
        val normalizedFrequency = targetFreq / sampleRate
        val coefficient = 2.0 * kotlin.math.cos(2.0 * Math.PI * normalizedFrequency)
        var q0: Double
        var q1 = 0.0
        var q2 = 0.0

        for (i in 0 until length) {
            q0 = coefficient * q1 - q2 + buffer[i].toDouble()
            q2 = q1
            q1 = q0
        }

        return q1.pow(2.0) + q2.pow(2.0) - coefficient * q1 * q2
    }

    private fun applyNoiseGate(rawDb: Float): Float {
        return if (rawDb < DISPLAY_NOISE_GATE_DB) 0f else rawDb
    }

    /**
     * Подавляет короткие механические всплески от касания корпуса, пальцев и перекладывания
     * телефона. Они дают большой скачок амплитуды, но почти не похожи на реальный воздушный шум.
     */
    private fun suppressHandlingNoise(candidateDb: Float, speechScore: Float): Float {
        val delta = candidateDb - lastProcessedDb
        val looksLikeHandlingNoise = speechScore < HANDLING_MAX_SPEECH_SCORE &&
            candidateDb >= HANDLING_MIN_DB &&
            delta >= HANDLING_DELTA_DB
        if (!looksLikeHandlingNoise) return candidateDb
        return min(candidateDb, lastProcessedDb + HANDLING_RELEASE_DB)
    }

    /**
     * Компенсационная кривая под типичную телефонную микрофонную обработку:
     * тихие уровни почти не трогаем, а средние/громкие поднимаем сильнее.
     * Это даёт более правдоподобную комнатную тишину и при этом не занижает улицу.
     */
    private fun applyDeviceCompensation(rawDb: Float): Float {
        return when {
            rawDb <= 35f -> rawDb
            rawDb <= 55f -> rawDb + (rawDb - 35f) * 1.0f
            rawDb <= 80f -> 75f + (rawDb - 55f) * 0.72f
            else -> 93f + (rawDb - 80f) * 0.60f
        }
    }

    private fun computeSpectrum(buffer: ShortArray, length: Int, displayDb: Float): List<Float> {
        val quietFrame = displayDb <= SPECTRUM_SILENCE_GATE_DB
        return SPECTRUM_FREQUENCIES.mapIndexed { index, frequency ->
            val magnitude = sqrt(goertzelEnergy(buffer, length, frequency)) /
                (length.coerceAtLeast(1) * PCM_16_BIT_FULL_SCALE)
            val bandDbfs = (20.0 * log10(magnitude.coerceAtLeast(1e-9))).toFloat()

            if (quietFrame || displayDb <= NOISE_FLOOR_LEARNING_DB) {
                spectrumNoiseFloorDb[index] += NOISE_FLOOR_ALPHA * (bandDbfs - spectrumNoiseFloorDb[index])
            }

            if (quietFrame) {
                0f
            } else {
                val floor = spectrumNoiseFloorDb[index] + SPECTRUM_FLOOR_OFFSET_DB
                val normalized = ((bandDbfs - floor) / SPECTRUM_DYNAMIC_RANGE_DB).coerceIn(0f, 1f)
                val boosted = (normalized * 0.92f).coerceIn(0f, 1f)
                if (boosted < 0.015f) 0f else boosted
            }
        }
    }

    /**
     * Перевод RMS амплитуды (для PCM 16-bit, диапазон [-32768..32767])
     * в dBFS, затем в ориентировочный dB SPL через референс full scale.
     */
    private fun rmsToDb(rms: Double): Float {
        if (rms <= 0.0) return MIN_DB
        val dbfs = 20.0 * log10(rms / PCM_16_BIT_FULL_SCALE)
        return (dbfs + REFERENCE_DBSPL_FOR_FULL_SCALE).toFloat()
    }

    @SuppressLint("MissingPermission")
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private fun createAudioRecord(bufferSize: Int): AudioRecord? {
        val sources = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                add(MediaRecorder.AudioSource.UNPROCESSED)
            }
            add(MediaRecorder.AudioSource.MIC)
        }

        for (source in sources) {
            debugLog("trying audio source=$source")
            val record = AudioRecord(
                source,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
            if (record.state == AudioRecord.STATE_INITIALIZED) {
                debugLog("audio source initialized=$source")
                return record
            }
            record.release()
        }

        return null
    }

    companion object {
        private const val TAG = "KuzmetrNoiseMeter"
        const val SAMPLE_RATE = 44100
        const val SMOOTHING_ALPHA = 0.22f
        const val PEAK_ATTACK_ALPHA = 0.68f
        private val SPEECH_FREQUENCIES = doubleArrayOf(350.0, 700.0, 1200.0, 2000.0, 2800.0, 3400.0)
        private val NOISE_FREQUENCIES = doubleArrayOf(80.0, 160.0, 240.0, 5000.0, 7000.0)
        private const val SPECTRUM_BAND_COUNT = 32
        private val SPECTRUM_FREQUENCIES = buildList {
            val minFrequency = 60.0
            val maxFrequency = 12_000.0
            val bands = SPECTRUM_BAND_COUNT
            for (index in 0 until bands) {
                val t = index / (bands - 1.0)
                add(minFrequency * (maxFrequency / minFrequency).pow(t))
            }
        }.toDoubleArray()
        private const val DISPLAY_NOISE_GATE_DB = 8f
        private const val HANDLING_MAX_SPEECH_SCORE = 0.16f
        private const val HANDLING_MIN_DB = 68f
        private const val HANDLING_DELTA_DB = 16f
        private const val HANDLING_RELEASE_DB = 4f
        private const val SPECTRUM_SILENCE_GATE_DB = 2.0f
        private const val NOISE_FLOOR_LEARNING_DB = 32f
        private const val NOISE_FLOOR_ALPHA = 0.08f
        private const val SPECTRUM_FLOOR_OFFSET_DB = 3.5f
        private const val SPECTRUM_DYNAMIC_RANGE_DB = 42f

        const val PCM_16_BIT_FULL_SCALE = 32768.0
        const val REFERENCE_DBSPL_FOR_FULL_SCALE = 94f
        const val DEFAULT_CALIBRATION_DB: Float = 0f
    }

    private fun debugLog(message: String) {
        runCatching { Log.d(TAG, message) }
    }

    private fun warnLog(message: String) {
        runCatching { Log.w(TAG, message) }
    }
}
