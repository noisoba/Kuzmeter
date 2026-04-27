package com.kuzam.kuzzzmometer.domain

/**
 * Единичный замер уровня шума, готовый для отображения в UI.
 *
 * @param db текущий сглаженный уровень в децибелах
 * @param zone текущая зона по [NoiseZone.fromDb]
 * @param min минимум за сессию
 * @param max максимум за сессию
 * @param avg среднее за сессию
 * @param speechScore насколько текущий фрейм похож на речь: 0..1
 * @param timestampMs время замера в миллисекундах системного времени
 */
data class NoiseSample(
    val db: Float,
    val zone: NoiseZone,
    val min: Float,
    val max: Float,
    val avg: Float,
    val speechScore: Float,
    val spectrum: List<Float>,
    val timestampMs: Long,
) {
    companion object {
        val Empty = NoiseSample(
            db = MIN_DB,
            zone = NoiseZone.SAFE,
            min = MIN_DB,
            max = MIN_DB,
            avg = MIN_DB,
            speechScore = 0f,
            spectrum = List(32) { 0f },
            timestampMs = 0L,
        )
    }
}
