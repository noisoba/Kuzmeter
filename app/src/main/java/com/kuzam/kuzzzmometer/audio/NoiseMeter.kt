package com.kuzam.kuzzzmometer.audio

import android.Manifest
import android.annotation.SuppressLint
import android.os.Build
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.annotation.RequiresPermission
import com.kuzam.kuzzzmometer.domain.MAX_DB
import com.kuzam.kuzzzmometer.domain.MIN_DB
import com.kuzam.kuzzzmometer.domain.NoiseSample
import com.kuzam.kuzzzmometer.domain.NoiseZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
 *  4. Применяем экспоненциальное сглаживание (alpha = 0.25).
 *  5. Поддерживаем min/max/avg за сессию.
 *  6. Эмитим [NoiseSample] в [samples] StateFlow.
 *
 * ВАЖНО: микрофоны Android-устройств не калиброваны. Значения — ориентировочные.
 * Параметр [calibrationOffsetDb] позволяет пользователю сместить шкалу.
 */
class NoiseMeter(
    private val sampleRate: Int = SAMPLE_RATE,
    private val smoothingAlpha: Float = SMOOTHING_ALPHA,
    private var calibrationOffsetDb: Float = DEFAULT_CALIBRATION_DB,
) {
    private val _samples = MutableStateFlow(NoiseSample.Empty)
    val samples: StateFlow<NoiseSample> = _samples.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private var job: Job? = null
    private var record: AudioRecord? = null

    // session stats
    private var smoothedDb: Float = MIN_DB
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
    fun start(scope: CoroutineScope) {
        if (_isRecording.value) return
        resetStats()

        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) return

        // Берём буфер с запасом, чтобы не было overrun.
        val bufferSize = max(minBuffer * 2, sampleRate / 5 * 2) // ~200 ms
        val readChunk = sampleRate / 10 // ~100 ms (10 обновлений в секунду)

        val rec = createAudioRecord(bufferSize) ?: return
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return
        }
        record = rec

        rec.startRecording()
        _isRecording.value = true

        job = scope.launch(Dispatchers.IO) {
            val buffer = ShortArray(readChunk)
            try {
                while (isActive) {
                    val read = rec.read(buffer, 0, buffer.size)
                    if (read <= 0) continue
                    val rms = computeRms(buffer, read)
                    val speechScore = computeSpeechScore(buffer, read)
                    val rawDb = (rmsToDb(rms) + calibrationOffsetDb).coerceAtLeast(0f)
                    val gatedDb = applyNoiseGate(rawDb)
                    val spectrum = computeSpectrum(buffer, read, gatedDb)
                    val clamped = gatedDb.coerceIn(MIN_DB, MAX_DB)
                    smoothedDb = smoothingAlpha * clamped + (1f - smoothingAlpha) * smoothedDb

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
                runCatching { rec.stop() }
                rec.release()
                record = null
                _isRecording.value = false
            }
        }
    }

    /** Остановить измерение и освободить микрофон. */
    fun stop() {
        job?.cancel()
        job = null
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
                val boosted = (normalized * 1.65f).coerceIn(0f, 1f)
                if (boosted < 0.018f) 0f else boosted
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
            val record = AudioRecord(
                source,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
            if (record.state == AudioRecord.STATE_INITIALIZED) {
                return record
            }
            record.release()
        }

        return null
    }

    companion object {
        const val SAMPLE_RATE = 44100
        const val SMOOTHING_ALPHA = 0.25f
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
        private const val DISPLAY_NOISE_GATE_DB = 4f
        private const val SPECTRUM_SILENCE_GATE_DB = 2.0f
        private const val NOISE_FLOOR_LEARNING_DB = 10f
        private const val NOISE_FLOOR_ALPHA = 0.08f
        private const val SPECTRUM_FLOOR_OFFSET_DB = 2.5f
        private const val SPECTRUM_DYNAMIC_RANGE_DB = 20f

        const val PCM_16_BIT_FULL_SCALE = 32768.0
        const val REFERENCE_DBSPL_FOR_FULL_SCALE = 94f
        const val DEFAULT_CALIBRATION_DB: Float = 0f
    }
}
