package com.kuzma.metr.ui.components

import android.graphics.BlurMaskFilter
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kuzma.metr.ui.theme.BgDeep
import com.kuzma.metr.ui.theme.CosmicBlue
import com.kuzma.metr.ui.theme.CosmicPink
import com.kuzma.metr.ui.theme.CosmicPurple
import com.kuzma.metr.ui.theme.OrbCyan
import com.kuzma.metr.ui.theme.OrbMagenta
import com.kuzma.metr.ui.theme.OrbPink
import com.kuzma.metr.ui.theme.OrbViolet
import com.kuzma.metr.ui.theme.SpectrumCyan
import com.kuzma.metr.ui.theme.SpectrumGreen
import com.kuzma.metr.ui.theme.SpectrumMagenta
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Здесь выбран путь через blurred circles, а не отдельный RuntimeShader/AGSL-pipeline:
// так фон выглядит одинаково на API 26+ и держит предсказуемый perf без двух разных реализаций.
private data class Orb(
    val color: Color,
    val radiusFactor: Float,
    val blurDp: Float,
    val xFreqA: Float,
    val xFreqB: Float,
    val yFreqA: Float,
    val yFreqB: Float,
    val xPhase: Float,
    val yPhase: Float,
    val alpha: Float,
)

private data class Star(
    val x: Float,
    val y: Float,
    val depthOffset: Float,
    val speed: Float,
    val radius: Float,
    val alpha: Float,
    val twinkleOffset: Float,
    val isFast: Boolean,
    val tint: Color,
)

private data class GrainDot(
    val x: Float,
    val y: Float,
    val radius: Float,
    val alpha: Float,
)

@Composable
fun CosmicBackground(
    modifier: Modifier = Modifier,
    audioLevel: Float,
    onPulse: Flow<Unit>? = null,
    contentDimAlpha: Float = 0.18f,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAnimating by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isAnimating = when (event) {
                Lifecycle.Event.ON_START,
                Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> false
                else -> isAnimating
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val orbs = remember {
        listOf(
            Orb(OrbCyan, 0.28f, 92f, 0.07f, 0.031f, 0.061f, 0.021f, 0.3f, 1.4f, 0.18f),
            Orb(OrbMagenta, 0.24f, 86f, 0.053f, 0.028f, 0.047f, 0.019f, 2.3f, 0.5f, 0.16f),
            Orb(OrbViolet, 0.31f, 108f, 0.041f, 0.022f, 0.038f, 0.017f, 1.1f, 2.0f, 0.15f),
            Orb(OrbPink, 0.22f, 74f, 0.089f, 0.043f, 0.055f, 0.024f, 1.7f, 2.7f, 0.13f),
            Orb(OrbCyan.copy(alpha = 0.9f), 0.18f, 66f, 0.097f, 0.052f, 0.071f, 0.031f, 2.9f, 1.2f, 0.11f),
        )
    }
    val stars = remember {
        Random(17).let { random ->
            List(132) {
                val layerRoll = random.nextFloat()
                val isFast = layerRoll > 0.82f
                val tint = when {
                    layerRoll > 0.88f -> SpectrumGreen
                    layerRoll > 0.62f -> SpectrumCyan
                    layerRoll > 0.36f -> SpectrumMagenta
                    else -> Color.White
                }
                Star(
                    x = random.nextFloat() * 2f - 1f,
                    y = random.nextFloat() * 2f - 1f,
                    depthOffset = random.nextFloat(),
                    speed = if (isFast) {
                        0.18f + random.nextFloat() * 0.26f
                    } else {
                        0.025f + random.nextFloat() * 0.08f
                    },
                    radius = if (isFast) {
                        1.0f + random.nextFloat() * 1.8f
                    } else {
                        0.55f + random.nextFloat() * 1.15f
                    },
                    alpha = if (isFast) {
                        0.16f + random.nextFloat() * 0.24f
                    } else {
                        0.06f + random.nextFloat() * 0.16f
                    },
                    twinkleOffset = random.nextFloat() * 6.28f,
                    isFast = isFast,
                    tint = tint,
                )
            }
        }
    }
    val grain = remember {
        Random(71).let { random ->
            List(180) {
                GrainDot(
                    x = random.nextFloat(),
                    y = random.nextFloat(),
                    radius = 0.45f + random.nextFloat() * 0.9f,
                    alpha = 0.006f + random.nextFloat() * 0.02f,
                )
            }
        }
    }

    var timeSeconds by remember { mutableFloatStateOf(0f) }
    val pulseBoost = remember { Animatable(0f) }
    val animatedLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "cosmicAudioLevel",
    )

    LaunchedEffect(isAnimating) {
        if (!isAnimating) return@LaunchedEffect
        var startNs = 0L
        while (true) {
            withFrameNanos { frame ->
                if (startNs == 0L) startNs = frame
                timeSeconds = (frame - startNs) / 1_000_000_000f
            }
        }
    }

    LaunchedEffect(onPulse) {
        onPulse ?: return@LaunchedEffect
        onPulse.collectLatest {
            pulseBoost.snapTo(0.72f)
            pulseBoost.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
            )
        }
    }

    val breathingLevel = (0.60f + animatedLevel * 0.50f + pulseBoost.value * 0.45f).coerceIn(0.55f, 1.35f)

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        BgDeep,
                        CosmicBlue.copy(alpha = 0.92f),
                        CosmicPurple.copy(alpha = 0.96f),
                        CosmicPink.copy(alpha = 0.88f),
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height),
                )
            )
        }
        orbs.forEachIndexed { index, orb ->
            OrbLayer(
                orb = orb,
                index = index,
                timeSeconds = timeSeconds,
                audioEnergy = breathingLevel,
                pulseBoost = pulseBoost.value,
                modifier = Modifier.fillMaxSize(),
            )
        }
        StarField(
            stars = stars,
            timeSeconds = timeSeconds,
            audioEnergy = breathingLevel,
            modifier = Modifier.fillMaxSize(),
        )
        GrainOverlay(
            dots = grain,
            modifier = Modifier.fillMaxSize(),
        )
        VignetteOverlay(
            contentDimAlpha = contentDimAlpha,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun OrbLayer(
    orb: Orb,
    index: Int,
    timeSeconds: Float,
    audioEnergy: Float,
    pulseBoost: Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val blurPx = remember(density, orb.blurDp) { with(density) { orb.blurDp.dp.toPx() } }
    val pulseRadiusBoost = 1f + pulseBoost * 0.24f
    val brightness = (orb.alpha * audioEnergy).coerceIn(0.08f, 0.34f)

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val t = timeSeconds + index * 0.73f
        val centerX = width * (
            0.50f +
                0.26f * sin(2f * PI.toFloat() * orb.xFreqA * t + orb.xPhase) +
                0.09f * cos(2f * PI.toFloat() * orb.xFreqB * t + orb.yPhase)
            )
        val centerY = height * (
            0.48f +
                0.22f * cos(2f * PI.toFloat() * orb.yFreqA * t + orb.yPhase) +
                0.10f * sin(2f * PI.toFloat() * orb.yFreqB * t + orb.xPhase)
            )
        val radius = size.minDimension * orb.radiusFactor * pulseRadiusBoost

        drawIntoCanvas { canvas ->
            val frameworkPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                color = orb.color.copy(alpha = brightness).toArgb()
                style = android.graphics.Paint.Style.FILL
                maskFilter = BlurMaskFilter(blurPx * (0.88f + pulseBoost * 0.22f), BlurMaskFilter.Blur.NORMAL)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    blendMode = android.graphics.BlendMode.SCREEN
                }
            }
            canvas.nativeCanvas.drawCircle(centerX, centerY, radius, frameworkPaint)
        }
    }
}

@Composable
private fun StarField(
    stars: List<Star>,
    timeSeconds: Float,
    audioEnergy: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val centerX = size.width / 2f
        val centerY = size.height * 0.42f
        stars.forEach { star ->
            val progress = ((star.depthOffset + timeSeconds * star.speed) % 1f).coerceIn(0f, 1f)
            val depth = 1f - progress
            val prevDepth = min(1f, depth + 0.050f)
            val distance = 0.10f + depth * depth * 1.35f
            val prevDistance = 0.10f + prevDepth * prevDepth * 1.35f
            val x = centerX + star.x * size.width * 0.46f * distance
            val y = centerY + star.y * size.height * 0.42f * distance
            val prevX = centerX + star.x * size.width * 0.46f * prevDistance
            val prevY = centerY + star.y * size.height * 0.42f * prevDistance
            val fadeIntoDistance = ((depth - 0.04f) / 0.22f).coerceIn(0f, 1f)
            val fadeNearViewer = (1f - ((depth - 0.88f).coerceAtLeast(0f) / 0.12f)).coerceIn(0f, 1f)
            val noiseBoost = 0.78f + audioEnergy * if (star.isFast) 0.78f else 0.40f
            val alpha = (
                star.alpha * (0.24f + depth * 1.05f) * noiseBoost * fadeIntoDistance * fadeNearViewer +
                    0.06f * sin(timeSeconds * 0.7f + star.twinkleOffset)
                ).coerceIn(0.03f, 0.56f)
            val radius = star.radius * (0.45f + depth * if (star.isFast) 2.2f else 1.55f)
            val starColor = star.tint.copy(alpha = alpha)
            val trailColor = star.tint.copy(alpha = alpha * if (star.isFast) 0.32f else 0.16f)

            if (depth > 0.16f) {
                drawLine(
                    color = trailColor,
                    start = Offset(prevX, prevY),
                    end = Offset(x, y),
                    strokeWidth = radius * if (star.isFast) 0.82f else 0.42f,
                )
            }
            drawCircle(
                color = starColor,
                radius = radius,
                center = Offset(x, y),
            )
        }
    }
}

@Composable
private fun GrainOverlay(
    dots: List<GrainDot>,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        dots.forEach { dot ->
            drawCircle(
                color = Color.White.copy(alpha = dot.alpha),
                radius = dot.radius,
                center = Offset(size.width * dot.x, size.height * dot.y),
            )
        }
    }
}

@Composable
private fun VignetteOverlay(
    contentDimAlpha: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        drawRect(
            color = Color.Black.copy(alpha = contentDimAlpha)
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0x80020710),
                    Color(0xD9040408),
                ),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = size.maxDimension * 0.82f,
            )
        )
    }
}
