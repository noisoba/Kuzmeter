package com.kuzma.metr.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Стилизованный микрофон, нарисованный вручную, чтобы не тянуть material-icons-extended. */
@Composable
fun MicGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val capsuleW = w * 0.32f
        val capsuleH = h * 0.50f
        val capsuleLeft = (w - capsuleW) / 2f
        val capsuleTop = h * 0.10f
        // Капсула
        drawRoundRect(
            color = color,
            topLeft = Offset(capsuleLeft, capsuleTop),
            size = Size(capsuleW, capsuleH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(capsuleW / 2f),
        )
        // Подковообразная скоба
        val arcSize = capsuleW * 1.9f
        drawArc(
            color = color,
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset((w - arcSize) / 2f, capsuleTop + capsuleH * 0.2f),
            size = Size(arcSize, arcSize),
            style = Stroke(width = w * 0.05f, cap = StrokeCap.Round),
        )
        // Стойка
        val stemX = w / 2f
        val stemTop = capsuleTop + capsuleH + arcSize * 0.18f
        val stemBottom = h * 0.92f
        drawLine(
            color = color,
            start = Offset(stemX, stemTop),
            end = Offset(stemX, stemBottom),
            strokeWidth = w * 0.06f,
            cap = StrokeCap.Round,
        )
        // Подставка
        drawLine(
            color = color,
            start = Offset(w * 0.32f, stemBottom),
            end = Offset(w * 0.68f, stemBottom),
            strokeWidth = w * 0.06f,
            cap = StrokeCap.Round,
        )
    }
}

/** Треугольный значок предупреждения с восклицательным знаком. */
@Composable
fun WarningGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val triangle = Path().apply {
            moveTo(w / 2f, h * 0.10f)
            lineTo(w * 0.94f, h * 0.86f)
            lineTo(w * 0.06f, h * 0.86f)
            close()
        }
        drawPath(
            path = triangle,
            color = color,
            style = Stroke(width = w * 0.10f, cap = StrokeCap.Round),
        )
        // Восклицательный знак
        drawLine(
            color = color,
            start = Offset(w / 2f, h * 0.36f),
            end = Offset(w / 2f, h * 0.62f),
            strokeWidth = w * 0.10f,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = color,
            radius = w * 0.05f,
            center = Offset(w / 2f, h * 0.74f),
        )
    }
}

@Composable
fun GearGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerRadius = size.minDimension * 0.34f
        val innerRadius = size.minDimension * 0.16f
        val toothLength = size.minDimension * 0.11f
        val toothWidth = size.minDimension * 0.07f

        for (i in 0 until 8) {
            val angle = Math.toRadians((i * 45.0) - 90.0)
            val tx = cx + cos(angle).toFloat() * (outerRadius + toothLength * 0.2f)
            val ty = cy + sin(angle).toFloat() * (outerRadius + toothLength * 0.2f)
            val left = tx - toothWidth / 2f
            val top = ty - toothLength / 2f
            rotate(degrees = i * 45f, pivot = Offset(tx, ty)) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(toothWidth, toothLength),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(toothWidth / 2f),
                )
            }
        }

        drawCircle(
            color = color,
            radius = outerRadius,
            style = Stroke(width = size.minDimension * 0.10f, cap = StrokeCap.Round),
        )
        drawCircle(
            color = color,
            radius = innerRadius,
            style = Stroke(width = size.minDimension * 0.10f, cap = StrokeCap.Round),
        )
    }
}

@Composable
fun PlayGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.30f, h * 0.18f)
            lineTo(w * 0.78f, h * 0.50f)
            lineTo(w * 0.30f, h * 0.82f)
            close()
        }
        drawPath(path = path, color = color)
    }
}

@Composable
fun StopGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val side = size.minDimension * 0.54f
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f
        drawRoundRect(
            color = color,
            topLeft = Offset(left, top),
            size = Size(side, side),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(side * 0.18f),
        )
    }
}

@Composable
fun BeerGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val mugLeft = w * 0.18f
        val mugTop = h * 0.18f
        val mugWidth = w * 0.44f
        val mugHeight = h * 0.54f

        drawRoundRect(
            color = color,
            topLeft = Offset(mugLeft, mugTop),
            size = Size(mugWidth, mugHeight),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.10f),
            style = Stroke(width = w * 0.08f, cap = StrokeCap.Round),
        )

        drawArc(
            color = color,
            startAngle = -60f,
            sweepAngle = 240f,
            useCenter = false,
            topLeft = Offset(w * 0.46f, h * 0.28f),
            size = Size(w * 0.30f, h * 0.28f),
            style = Stroke(width = w * 0.08f, cap = StrokeCap.Round),
        )

        drawCircle(color = color, radius = w * 0.10f, center = Offset(w * 0.24f, h * 0.18f))
        drawCircle(color = color, radius = w * 0.09f, center = Offset(w * 0.36f, h * 0.13f))
        drawCircle(color = color, radius = w * 0.08f, center = Offset(w * 0.48f, h * 0.18f))

        drawLine(
            color = color,
            start = Offset(w * 0.28f, h * 0.28f),
            end = Offset(w * 0.28f, h * 0.62f),
            strokeWidth = w * 0.06f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(w * 0.40f, h * 0.28f),
            end = Offset(w * 0.40f, h * 0.62f),
            strokeWidth = w * 0.06f,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun StarGlyph(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerRadius = min(size.width, size.height) * 0.42f
        val innerRadius = outerRadius * 0.46f
        val path = Path()

        for (i in 0 until 10) {
            val angle = Math.toRadians((-90.0) + i * 36.0)
            val radius = if (i % 2 == 0) outerRadius else innerRadius
            val x = cx + cos(angle).toFloat() * radius
            val y = cy + sin(angle).toFloat() * radius
            if (i == 0) {
                path.moveTo(x, y)
            } else {
                path.lineTo(x, y)
            }
        }
        path.close()
        drawPath(path = path, color = color)
    }
}
