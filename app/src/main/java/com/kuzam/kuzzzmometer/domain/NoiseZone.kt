package com.kuzam.kuzzzmometer.domain

/**
 * Зоны уровня шума в соответствии с рекомендациями ВОЗ/OSHA.
 *
 * Пороги:
 *  - SAFE      < 60 dB  — комфортный/тихий шум
 *  - MODERATE  60–80 dB — обычная городская/офисная среда
 *  - LOUD      80–100 dB — громко, длительное воздействие может вредить слуху
 *  - DANGER    >= 100 dB — опасно, риск повреждения слуха
 */
enum class NoiseZone {
    SAFE,
    MODERATE,
    LOUD,
    DANGER;

    val isWarning: Boolean
        get() = this == LOUD || this == DANGER

    companion object {
        fun fromDb(db: Float): NoiseZone = when {
            db < 60f -> SAFE
            db < 80f -> MODERATE
            db < 100f -> LOUD
            else -> DANGER
        }
    }
}

/** Порог, после которого приложение поднимает предупреждение. */
const val WARNING_THRESHOLD_DB: Float = 80f

/** Минимальное и максимальное значения шкалы dB для отображения. */
const val MIN_DB: Float = 0f
const val MAX_DB: Float = 120f
