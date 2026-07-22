package com.kuzma.metr.ui.components

import android.graphics.BlurMaskFilter
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kuzma.metr.ui.theme.SpectrumCyan
import com.kuzma.metr.ui.theme.SpectrumDeepBlue
import com.kuzma.metr.ui.theme.SpectrumGreen
import com.kuzma.metr.ui.theme.SpectrumMagenta
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * 3D-аудиоландшафт из точек.
 *
 * Пример подключения:
 * ```kotlin
 * val uiState by viewModel.state.collectAsStateWithLifecycle()
 * val peakLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
 * SpectrumLandscape(
 *     modifier = Modifier.fillMaxWidth().height(240.dp),
 *     spectrum = uiState.sample.spectrum.toFloatArray(),
 *     peakLevel = peakLevel,
 * )
 * ```
 */
@Composable
fun SpectrumLandscape(
    modifier: Modifier = Modifier,
    spectrum: FloatArray,
    peakLevel: Float,
    depthRows: Int = 32,
    bands: Int = 32,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAnimating by remember {
        mutableIntStateOf(
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) 1 else 0
        )
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isAnimating = when (event) {
                Lifecycle.Event.ON_START,
                Lifecycle.Event.ON_RESUME -> 1
                Lifecycle.Event.ON_STOP,
                Lifecycle.Event.ON_PAUSE -> 0
                else -> isAnimating
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val normalizedSpectrum = rememberSpectrumFrame(spectrum, bands)
    val currentSpectrum by rememberUpdatedState(normalizedSpectrum)
    val currentPeak by rememberUpdatedState(peakLevel.coerceIn(0f, 1f))
    val history = rememberHistoryBuffer(depthRows, bands)
    var frameVersion by remember { mutableIntStateOf(0) }
    var pulseSaturation by remember { mutableIntStateOf(0) }

    LaunchedEffect(depthRows, bands, isAnimating) {
        if (isAnimating == 0) return@LaunchedEffect
        var lastShiftNs = 0L
        var pulse = 0f
        while (true) {
            val frameNs = withFrameNanos { it }
            if (lastShiftNs == 0L) lastShiftNs = frameNs
            val elapsedMs = (frameNs - lastShiftNs) / 1_000_000L
            if (elapsedMs < 33L) continue
            lastShiftNs = frameNs

            shiftHistory(history)
            writeFrontRow(
                target = currentSpectrum,
                into = history[0],
                timeMs = frameNs / 1_000_000L,
            )

            pulse = max(pulse * 0.86f, currentPeak * 0.35f)
            if (currentPeak > 0.62f) {
                pulse = 0.32f + currentPeak * 0.28f
            }
            pulseSaturation = (pulse * 1000f).toInt()
            frameVersion += 1
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        frameVersion

        val centerX = size.width / 2f
        val horizonY = size.height * 0.22f
        val baseY = size.height * 0.90f
        val halfWidth = size.width * 0.46f
        val heightRange = size.height * (0.25f + currentPeak * 0.10f + pulseSaturation / 9500f)

        val depthBuckets = 4
        val colorBuckets = 6
        val pointGroups = Array(depthBuckets * colorBuckets) { ArrayList<Offset>(bands * depthRows / 2) }
        val glowPoints = ArrayList<Pair<Offset, Color>>()

        for (z in 0 until depthRows) {
            val depthT = z / (depthRows - 1f).coerceAtLeast(1f)
            val perspective = 1f - depthT * 0.58f
            val rowBaseY = baseY - depthT * size.height * 0.42f

            for (x in 0 until bands) {
                val height = history[z][x].coerceIn(0f, 1f)
                val projected = project3D(
                    x = x,
                    z = z,
                    height = height,
                    bands = bands,
                    depthRows = depthRows,
                    centerX = centerX,
                    halfWidth = halfWidth * perspective,
                    horizonY = horizonY,
                    baseY = rowBaseY,
                    heightRange = heightRange,
                )
                val color = colorForCell(height = height, depth = depthT, pulse = pulseSaturation / 1000f)

                val depthBucket = min(depthBuckets - 1, (depthT * depthBuckets).toInt())
                val colorBucket = min(colorBuckets - 1, ((height * 0.7f + (1f - depthT) * 0.3f) * colorBuckets).toInt())
                pointGroups[depthBucket * colorBuckets + colorBucket].add(projected)

                if (height > 0.72f && z < depthRows / 3) {
                    glowPoints.add(projected to color.copy(alpha = 0.18f + height * 0.18f))
                }
            }
        }

        glowPoints.forEach { (point, color) ->
            drawIntoCanvas { canvas ->
                val paint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    this.color = color.toArgb()
                    style = android.graphics.Paint.Style.FILL
                    maskFilter = BlurMaskFilter(16f, BlurMaskFilter.Blur.NORMAL)
                }
                canvas.nativeCanvas.drawCircle(point.x, point.y, 6.6f, paint)
            }
        }

        for (depthBucket in 0 until depthBuckets) {
            val strokeWidth = (5.4f - depthBucket * 0.8f).coerceAtLeast(2.0f)
            val depthT = depthBucket / (depthBuckets - 1f).coerceAtLeast(1f)
            for (colorBucket in 0 until colorBuckets) {
                val points = pointGroups[depthBucket * colorBuckets + colorBucket]
                if (points.isEmpty()) continue
                val colorProgress = (colorBucket + 0.5f) / colorBuckets
                val representativeHeight = (colorProgress * 0.92f).coerceIn(0f, 1f)
                val color = colorForCell(
                    height = representativeHeight,
                    depth = depthT,
                    pulse = pulseSaturation / 1000f,
                )
                drawPoints(
                    points = points,
                    pointMode = PointMode.Points,
                    color = color,
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun rememberHistoryBuffer(depthRows: Int, bands: Int): Array<FloatArray> {
    return remember(depthRows, bands) {
        Array(depthRows) { FloatArray(bands) }
    }
}

private fun rememberSpectrumFrame(spectrum: FloatArray, bands: Int): FloatArray {
    if (spectrum.isEmpty()) return FloatArray(bands)
    if (spectrum.size == bands) return spectrum.copyOf()
    return FloatArray(bands) { band ->
        val start = band * spectrum.size / bands
        val end = max(start + 1, ((band + 1) * spectrum.size / bands).coerceAtMost(spectrum.size))
        val sliceSize = end - start
        var sum = 0f
        for (index in start until end) {
            sum += spectrum[index]
        }
        (sum / sliceSize).coerceIn(0f, 1f)
    }
}

private fun shiftHistory(history: Array<FloatArray>) {
    for (index in history.lastIndex downTo 1) {
        history[index - 1].copyInto(history[index])
    }
}

private fun writeFrontRow(
    target: FloatArray,
    into: FloatArray,
    timeMs: Long,
) {
    val time = timeMs / 1000f
    for (index in into.indices) {
        val raw = target.getOrElse(index) { 0f }
        val breathing = 0.004f + 0.003f * sin(time * 0.9f + index * 0.37f)
        val scaled = raw.coerceIn(0f, 1f).pow(1.32f) * 0.96f
        val desired = max(scaled, breathing)
        into[index] += (desired - into[index]) * 0.22f
    }
}

private fun project3D(
    x: Int,
    z: Int,
    height: Float,
    bands: Int,
    depthRows: Int,
    centerX: Float,
    halfWidth: Float,
    horizonY: Float,
    baseY: Float,
    heightRange: Float,
): Offset {
    val xNorm = if (bands <= 1) 0f else x / (bands - 1f)
    val xSigned = xNorm * 2f - 1f
    val depthT = if (depthRows <= 1) 0f else z / (depthRows - 1f)
    val yLift = heightRange * height * (1f - depthT * 0.24f)
    val xOffset = xSigned * halfWidth
    val horizonPull = horizonY * depthT * 0.10f
    return Offset(
        x = centerX + xOffset,
        y = baseY - yLift - horizonPull,
    )
}

private fun colorForCell(
    height: Float,
    depth: Float,
    pulse: Float,
): Color {
    val palette = listOf(SpectrumDeepBlue, SpectrumMagenta, SpectrumCyan, SpectrumGreen)
    val stops = listOf(
        hsvOf(palette[0]),
        hsvOf(palette[1]),
        hsvOf(palette[2]),
        hsvOf(palette[3]),
    )
    val clamped = height.coerceIn(0f, 1f)
    val scaled = clamped * (stops.lastIndex)
    val index = scaled.toInt().coerceIn(0, stops.lastIndex - 1)
    val nextIndex = (index + 1).coerceAtMost(stops.lastIndex)
    val fraction = scaled - index
    val hsv = FloatArray(3) { channel ->
        val start = stops[index][channel]
        val end = stops[nextIndex][channel]
        start + (end - start) * fraction
    }
    hsv[1] = (hsv[1] * (1f - depth * 0.34f) + pulse * 0.08f).coerceIn(0.34f, 1f)
    hsv[2] = (hsv[2] * (1f - depth * 0.46f) + pulse * 0.10f).coerceIn(0.18f, 1f)
    val alpha = ((0.18f + clamped * 0.68f) * (1f - depth * 0.30f)).coerceIn(0.12f, 0.96f)
    return Color(
        AndroidColor.HSVToColor(
            (alpha * 255).toInt(),
            hsv,
        )
    )
}

private fun hsvOf(color: Color): FloatArray {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(color.toArgb(), hsv)
    return hsv
}
