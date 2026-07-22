package com.kuzma.metr.domain

class NoiseAnalyzer(
    var absoluteThresholdDb: Float,
    val deltaOverBaselineDb: Float = 6f,
    val sustainSeconds: Float = 0.9f,
    val minSpeechScore: Float = 0.26f,
    val baselineWindowSec: Float = 30f,
    val foregroundWindowSec: Float = 0.5f,
    val warmupSeconds: Float = 3f,
    val cooldownSeconds: Float = 6f,
) {
    private var baselineDb = 40f
    private var foregroundDb = 40f
    private var elevatedSinceMs = 0L
    private var lastTriggerMs = 0L
    private var startedAtMs = 0L

    enum class Result {
        Idle,
        Watching,
        Trigger,
    }

    fun reset() {
        baselineDb = 40f
        foregroundDb = 40f
        elevatedSinceMs = 0L
        startedAtMs = 0L
    }

    fun update(instantDb: Float, speechScore: Float, nowMs: Long, dtMs: Long): Result {
        if (startedAtMs == 0L) startedAtMs = nowMs

        val baseAlpha = (dtMs / 1000f / baselineWindowSec).coerceIn(0f, 1f)
        val fgAlpha = (dtMs / 1000f / foregroundWindowSec).coerceIn(0f, 1f)

        if (foregroundDb < baselineDb + deltaOverBaselineDb) {
            baselineDb += baseAlpha * (instantDb - baselineDb)
        }
        foregroundDb += fgAlpha * (instantDb - foregroundDb)

        if (nowMs - startedAtMs < warmupSeconds * 1000) return Result.Idle
        if (nowMs - lastTriggerMs < cooldownSeconds * 1000) return Result.Idle

        val elevated = foregroundDb >= absoluteThresholdDb &&
            foregroundDb >= baselineDb + deltaOverBaselineDb &&
            speechScore >= minSpeechScore

        return if (elevated) {
            if (elevatedSinceMs == 0L) elevatedSinceMs = nowMs
            if (nowMs - elevatedSinceMs >= sustainSeconds * 1000) {
                lastTriggerMs = nowMs
                elevatedSinceMs = 0L
                Result.Trigger
            } else {
                Result.Watching
            }
        } else {
            elevatedSinceMs = 0L
            Result.Idle
        }
    }
}
