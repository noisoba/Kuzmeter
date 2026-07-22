package com.kuzma.metr.ui.components

import android.graphics.BlurMaskFilter
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuzma.metr.R
import com.kuzma.metr.domain.MAX_DB
import com.kuzma.metr.domain.MIN_DB
import com.kuzma.metr.domain.NoiseZone
import com.kuzma.metr.ui.theme.BorderSubtle
import com.kuzma.metr.ui.theme.KuzzzmometerTheme
import com.kuzma.metr.ui.theme.TextDim
import com.kuzma.metr.ui.theme.ZoneDanger
import com.kuzma.metr.ui.theme.ZoneLoud
import com.kuzma.metr.ui.theme.ZoneModerate
import com.kuzma.metr.ui.theme.ZoneSafe
import kotlin.math.cos
import kotlin.math.sin

/**
 * Полукруглый gauge с неоновой шкалой уровня шума.
 *
 * Геометрия:
 *  - Дуга 270°, начинается в позиции «7 часов» (135°), завершается в «5 часов» (45°).
 *  - Заполняется в зависимости от соотношения (db - MIN_DB) / (MAX_DB - MIN_DB).
 *  - Под активной дугой — фоновая полупрозрачная дуга и трек делений.
 *  - В центре — большое число dB и подпись зоны.
 *  - При превышении [WARNING_THRESHOLD_DB] добавляется пульсирующий glow.
 */
@Composable
fun NoiseGauge(
    db: Float,
    zone: NoiseZone,
    modifier: Modifier = Modifier,
) {
    val animatedDb by animateFloatAsState(
        targetValue = db.coerceIn(MIN_DB, MAX_DB),
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "db",
    )
    val zoneColor = colorForZone(zone)
    val animatedColor by animateColorAsState(
        targetValue = zoneColor,
        animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing),
        label = "zoneColor",
    )

    val isWarning = zone.isWarning
    val infinite = rememberInfiniteTransition(label = "warningPulse")
    val pulse by infinite.animateFloat(
        initialValue = if (isWarning) 0.55f else 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    val glowAlpha = if (isWarning) (0.85f + 0.15f * pulse) else 0.58f

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = size.minDimension * 0.045f
                val arcTopLeft = Offset(strokeWidth, strokeWidth)
                val arcSize = Size(size.width - strokeWidth * 2, size.height - strokeWidth * 2)

                drawGlowArc(
                    db = animatedDb,
                    color = animatedColor.copy(alpha = glowAlpha),
                    arcTopLeft = arcTopLeft,
                    arcSize = arcSize,
                    coreStrokeWidthPx = strokeWidth,
                )

                drawArc(
                    color = BorderSubtle,
                    startAngle = SWEEP_START,
                    sweepAngle = SWEEP_TOTAL,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )

                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            ZoneSafe.copy(alpha = 0.22f),
                            ZoneModerate.copy(alpha = 0.22f),
                            ZoneLoud.copy(alpha = 0.22f),
                            ZoneDanger.copy(alpha = 0.22f),
                            ZoneSafe.copy(alpha = 0.22f),
                        ),
                    ),
                    startAngle = SWEEP_START,
                    sweepAngle = SWEEP_TOTAL,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth * 0.55f, cap = StrokeCap.Round),
                )

                drawActiveArc(
                    db = animatedDb,
                    color = animatedColor,
                    arcTopLeft = arcTopLeft,
                    arcSize = arcSize,
                    strokeWidthPx = strokeWidth,
                )

                drawTicks(animatedColor)
            }
        }

        // Текст в центре
        GaugeCenter(db = animatedDb, zone = zone, color = animatedColor)
    }
}

private fun DrawScope.drawActiveArc(
    db: Float,
    color: Color,
    arcTopLeft: Offset,
    arcSize: Size,
    strokeWidthPx: Float,
) {
    val progress = ((db - MIN_DB) / (MAX_DB - MIN_DB)).coerceIn(0f, 1f)
    val sweep = SWEEP_TOTAL * progress
    drawArc(
        color = color,
        startAngle = SWEEP_START,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcSize,
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawGlowArc(
    db: Float,
    color: Color,
    arcTopLeft: Offset,
    arcSize: Size,
    coreStrokeWidthPx: Float,
) {
    val progress = ((db - MIN_DB) / (MAX_DB - MIN_DB)).coerceIn(0f, 1f)
    val sweep = SWEEP_TOTAL * progress
    drawIntoCanvas { canvas ->
        val frameworkPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND
        }

        val layers = listOf(
            Triple(coreStrokeWidthPx * 1.9f, color.copy(alpha = color.alpha * 0.18f), coreStrokeWidthPx * 1.8f),
            Triple(coreStrokeWidthPx * 1.45f, color.copy(alpha = color.alpha * 0.28f), coreStrokeWidthPx * 1.15f),
            Triple(coreStrokeWidthPx * 1.1f, color.copy(alpha = color.alpha * 0.38f), coreStrokeWidthPx * 0.8f),
        )

        layers.forEach { (strokeWidth, layerColor, blurRadius) ->
            frameworkPaint.strokeWidth = strokeWidth
            frameworkPaint.color = layerColor.toArgb()
            frameworkPaint.maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
            canvas.nativeCanvas.drawArc(
                arcTopLeft.x,
                arcTopLeft.y,
                arcTopLeft.x + arcSize.width,
                arcTopLeft.y + arcSize.height,
                SWEEP_START,
                sweep,
                false,
                frameworkPaint,
            )
        }
    }
}

private fun DrawScope.drawTicks(accent: Color) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val outerR = size.minDimension * 0.40f
    val innerR = outerR * 0.92f
    val majorInnerR = outerR * 0.86f

    // 11 делений: каждые 10 dB от MIN_DB до MAX_DB
    val steps = 10
    for (i in 0..steps) {
        val t = i / steps.toFloat()
        val angleDeg = SWEEP_START + SWEEP_TOTAL * t
        val angleRad = Math.toRadians(angleDeg.toDouble())
        val isMajor = i % 2 == 0
        val r1 = if (isMajor) majorInnerR else innerR
        val sx = cx + cos(angleRad).toFloat() * r1
        val sy = cy + sin(angleRad).toFloat() * r1
        val ex = cx + cos(angleRad).toFloat() * outerR
        val ey = cy + sin(angleRad).toFloat() * outerR
        drawLine(
            color = if (isMajor) accent.copy(alpha = 0.55f) else BorderSubtle,
            start = Offset(sx, sy),
            end = Offset(ex, ey),
            strokeWidth = if (isMajor) 3f else 1.5f,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun GaugeCenter(db: Float, zone: NoiseZone, color: Color) {
    val zoneLabelRes = when (zone) {
        NoiseZone.SAFE -> R.string.zone_safe
        NoiseZone.MODERATE -> R.string.zone_moderate
        NoiseZone.LOUD -> R.string.zone_loud
        NoiseZone.DANGER -> R.string.zone_danger
    }
    Box(contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "%.0f".format(db),
                color = color,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 96.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                style = TextStyle(
                    shadow = Shadow(
                        color = color.copy(alpha = 0.42f),
                        offset = Offset.Zero,
                        blurRadius = 24f,
                    ),
                )
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "dB",
                color = TextDim,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                letterSpacing = 4.sp,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(zoneLabelRes).uppercase(),
                color = color,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                letterSpacing = 4.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun colorForZone(zone: NoiseZone): Color = when (zone) {
    NoiseZone.SAFE -> ZoneSafe
    NoiseZone.MODERATE -> ZoneModerate
    NoiseZone.LOUD -> ZoneLoud
    NoiseZone.DANGER -> ZoneDanger
}

private const val SWEEP_START = 135f
private const val SWEEP_TOTAL = 270f

@Preview(showBackground = true, backgroundColor = 0xFF07070C, widthDp = 360, heightDp = 400)
@Composable
private fun NoiseGaugePreviewSafe() {
    KuzzzmometerTheme {
        Box(Modifier.size(360.dp)) {
            NoiseGauge(db = 42f, zone = NoiseZone.SAFE)
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF07070C, widthDp = 360, heightDp = 400)
@Composable
private fun NoiseGaugePreviewLoud() {
    KuzzzmometerTheme {
        Box(Modifier.size(360.dp)) {
            NoiseGauge(db = 92f, zone = NoiseZone.LOUD)
        }
    }
}
