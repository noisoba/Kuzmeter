package com.kuzam.kuzzzmometer.ui.components

import android.graphics.BlurMaskFilter
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.kuzam.kuzzzmometer.ui.theme.BorderSubtle
import com.kuzam.kuzzzmometer.ui.theme.NeonCyan
import com.kuzam.kuzzzmometer.ui.theme.NeonMagenta
import com.kuzam.kuzzzmometer.ui.theme.NeonViolet
import kotlin.math.max

private val SpectrumGradient = listOf(
    NeonCyan,
    Color(0xFF2DBEFF),
    NeonViolet,
    Color(0xFFB14EFF),
    NeonMagenta,
)

private const val DisplayBarCount = 16

@Composable
fun NoiseWaveformRibbon(
    spectrum: List<Float>,
    modifier: Modifier = Modifier,
) {
    val smoothedBars = remember { mutableStateListOf<Float>() }

    LaunchedEffect(spectrum) {
        if (smoothedBars.isEmpty()) {
            smoothedBars.addAll(List(spectrum.size) { 0f })
        }
        val targetSize = spectrum.size
        while (smoothedBars.size < targetSize) smoothedBars.add(0f)
        while (smoothedBars.size > targetSize) smoothedBars.removeLast()

        spectrum.forEachIndexed { index, target ->
            val previous = smoothedBars[index]
            val rise = 0.22f
            val fall = 0.18f
            val alpha = if (target > previous) rise else fall
            val next = previous + (target - previous) * alpha
            smoothedBars[index] = if (next < 0.018f) 0f else next
        }
    }

    Canvas(modifier = modifier.height(176.dp)) {
        val sourceBars = if (smoothedBars.isNotEmpty()) smoothedBars else List(32) { 0f }
        val bars = groupBarsAverage(sourceBars, DisplayBarCount)
        val barCount = bars.size
        val gap = 7.dp.toPx()
        val barWidth = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(9.dp.toPx())
        val baselineY = size.height * 0.88f
        val maxBarHeight = size.height * 0.60f
        val minBarHeight = 5.dp.toPx()
        val trackTop = baselineY - maxBarHeight
        val capHeight = 3.dp.toPx()

        bars.forEachIndexed { index, value ->
            val x = index * (barWidth + gap)
            val normalized = value.coerceIn(0f, 1f)
            val activeHeight = if (normalized <= 0.01f) 0f else max(minBarHeight, normalized * maxBarHeight)
            val topY = baselineY - activeHeight
            val trackColor = BorderSubtle.copy(alpha = 0.22f)
            val accentColor = gradientColor(index / (barCount - 1f).coerceAtLeast(1f))

            drawRoundRect(
                color = trackColor,
                topLeft = Offset(x, trackTop),
                size = Size(barWidth, maxBarHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )

            if (activeHeight <= 0f) return@forEachIndexed

            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = accentColor.copy(alpha = 0.18f + normalized * 0.18f).toArgb()
                    maskFilter = BlurMaskFilter(16f + normalized * 10f, BlurMaskFilter.Blur.NORMAL)
                    style = android.graphics.Paint.Style.FILL
                }
                canvas.nativeCanvas.drawRoundRect(
                    RectF(
                        x - 2.dp.toPx(),
                        topY - 2.dp.toPx(),
                        x + barWidth + 2.dp.toPx(),
                        baselineY + 2.dp.toPx(),
                    ),
                    barWidth / 2f,
                    barWidth / 2f,
                    paint,
                )
            }

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = SpectrumGradient,
                    startY = topY,
                    endY = baselineY,
                ),
                topLeft = Offset(x, topY),
                size = Size(barWidth, activeHeight),
                cornerRadius = CornerRadius(barWidth / 3f, barWidth / 3f),
            )

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.38f),
                        accentColor.copy(alpha = 0.10f),
                    ),
                    startY = topY,
                    endY = topY + capHeight,
                ),
                topLeft = Offset(x, topY),
                size = Size(barWidth, capHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

private fun groupBarsAverage(source: List<Float>, targetCount: Int): List<Float> {
    if (source.size <= targetCount) return source
    return List(targetCount) { index ->
        val start = index * source.size / targetCount
        val end = ((index + 1) * source.size / targetCount).coerceAtMost(source.size)
        val slice = source.subList(start, end)
        if (slice.isEmpty()) 0f else slice.sum() / slice.size
    }
}

private fun gradientColor(progress: Float): Color {
    val clamped = progress.coerceIn(0f, 1f)
    val scaled = clamped * (SpectrumGradient.size - 1)
    val index = scaled.toInt()
    val nextIndex = (index + 1).coerceAtMost(SpectrumGradient.lastIndex)
    val fraction = scaled - index
    return androidx.compose.ui.graphics.lerp(SpectrumGradient[index], SpectrumGradient[nextIndex], fraction)
}
