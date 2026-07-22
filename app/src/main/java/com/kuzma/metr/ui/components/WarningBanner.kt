package com.kuzma.metr.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuzma.metr.R
import com.kuzma.metr.ui.theme.BgDeep
import com.kuzma.metr.ui.theme.TextPrimary
import com.kuzma.metr.ui.theme.ZoneDanger

enum class WarningVisualStyle {
    Default,
    Spy,
}

@Composable
fun WarningBanner(
    visible: Boolean,
    visualStyle: WarningVisualStyle = WarningVisualStyle.Default,
    textOverride: String? = null,
    modifier: Modifier = Modifier,
) {
    val bannerText = stabilizeWarningText(
        textOverride ?: stringResource(
            when (visualStyle) {
                WarningVisualStyle.Default -> R.string.warning_overlay_text
                WarningVisualStyle.Spy -> R.string.warning_overlay_text_spy
            }
        )
    )
    val bannerFontSize = if (visualStyle == WarningVisualStyle.Spy) 26.sp else 29.sp
    val bannerLetterSpacing = if (visualStyle == WarningVisualStyle.Spy) 0.4.sp else 0.8.sp
    val bannerLineHeight = if (visualStyle == WarningVisualStyle.Spy) 28.sp else 34.sp
    val infinite = rememberInfiniteTransition(label = "warningBannerPulse")
    val pulse = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "warningBannerPulseValue",
    )
    val animatedBackground = androidx.compose.ui.graphics.lerp(
        Color(0xFF2A0812),
        Color(0xFF4A0D1C),
        pulse.value,
    )
    val animatedBorder = androidx.compose.ui.graphics.lerp(
        Color(0xFF8A2643),
        Color(0xFFD93D68),
        pulse.value,
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(360)) + scaleIn(
            animationSpec = tween(420, easing = FastOutSlowInEasing),
            initialScale = 0.97f,
        ),
        exit = fadeOut(animationSpec = tween(520)) + scaleOut(
            animationSpec = tween(520, easing = FastOutSlowInEasing),
            targetScale = 0.985f,
        ),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(184.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(animatedBackground)
                .border(1.5.dp, animatedBorder, RoundedCornerShape(24.dp)),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.04f),
                                Color.Transparent,
                                Color(0xFF22070F).copy(alpha = 0.18f),
                            )
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(152.dp)
                        .height(152.dp)
                        .clip(RoundedCornerShape(18.dp)),
                ) {
                    Image(
                        painter = painterResource(
                            when (visualStyle) {
                                WarningVisualStyle.Default -> R.drawable.warning_quiet
                                WarningVisualStyle.Spy -> R.drawable.warning_spy
                            }
                        ),
                        contentDescription = bannerText,
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(18.dp)),
                        contentScale = ContentScale.Crop,
                    )
                }
                Text(
                    text = bannerText,
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    fontSize = bannerFontSize,
                    letterSpacing = bannerLetterSpacing,
                    lineHeight = bannerLineHeight,
                    textAlign = TextAlign.Center,
                    maxLines = if (visualStyle == WarningVisualStyle.Default) 1 else 2,
                    softWrap = visualStyle != WarningVisualStyle.Default,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp),
                )
            }
        }
    }
}

private fun stabilizeWarningText(text: String): String =
    text
        .replace(Regex("\\s+([!?])"), "$1")
        .replace("!", "\u2060!")
        .replace("?", "\u2060?")
