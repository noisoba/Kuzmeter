package com.kuzam.kuzzzmometer.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuzam.kuzzzmometer.R
import com.kuzam.kuzzzmometer.data.SettingsState
import com.kuzam.kuzzzmometer.domain.NoiseZone
import com.kuzam.kuzzzmometer.ui.theme.BgElevated
import com.kuzam.kuzzzmometer.ui.theme.BgSurface
import com.kuzam.kuzzzmometer.ui.theme.BorderSubtle
import com.kuzam.kuzzzmometer.ui.theme.NeonCyan
import com.kuzam.kuzzzmometer.ui.theme.TextDim
import com.kuzam.kuzzzmometer.ui.theme.TextPrimary
import com.kuzam.kuzzzmometer.ui.theme.TextSecondary
import com.kuzam.kuzzzmometer.ui.theme.ZoneDanger
import com.kuzam.kuzzzmometer.ui.theme.ZoneLoud
import com.kuzam.kuzzzmometer.ui.theme.ZoneModerate
import com.kuzam.kuzzzmometer.ui.theme.ZoneSafe
import kotlinx.coroutines.flow.drop

private val ThresholdValues = (50..120 step 5).toList()

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(
    state: SettingsState,
    onThresholdSelected: (Int) -> Unit,
    onWarningsEnabledChanged: (Boolean) -> Unit,
    onVoiceVolumeChanged: (Float) -> Unit,
    onVoicePreviewRequested: () -> Unit,
    onVoiceEnabledChanged: (Boolean) -> Unit,
    onCensoredModeChanged: (Boolean) -> Unit,
    onSmartDetectionChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val initialPage = ThresholdValues.indexOf(state.thresholdDb).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage) { ThresholdValues.size }

    LaunchedEffect(state.thresholdDb) {
        val page = ThresholdValues.indexOf(state.thresholdDb).coerceAtLeast(0)
        if (pagerState.currentPage != page) {
            pagerState.animateScrollToPage(page)
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .drop(1)
            .collect { page ->
                onThresholdSelected(ThresholdValues[page])
                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .background(BgSurface)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                color = TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                fontSize = 20.sp,
            )
        }
        item {
            Panel {
                Text(
                    text = stringResource(R.string.settings_threshold_title),
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                ) { page ->
                    val selectedPage = pagerState.currentPage
                    val distance = kotlin.math.abs(page - selectedPage)
                    val isSelected = distance == 0
                    val isAdjacent = distance == 1
                    val thresholdColor = colorForThreshold(ThresholdValues[page])
                    val animatedColor by animateColorAsState(
                        targetValue = when {
                            isSelected -> thresholdColor
                            isAdjacent -> thresholdColor.copy(alpha = 0.62f)
                            else -> TextDim
                        },
                        animationSpec = tween(180),
                        label = "thresholdColor",
                    )
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = ThresholdValues[page].toString(),
                            color = animatedColor,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            fontSize = when {
                                isSelected -> 64.sp
                                isAdjacent -> 42.sp
                                else -> 28.sp
                            },
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.settings_threshold_hint),
                    color = TextDim,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        item {
            Panel {
                Text(
                    text = stringResource(R.string.settings_detection_title),
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DetectionModeChip(
                        title = stringResource(R.string.settings_detection_smart),
                        selected = state.smartDetectionEnabled,
                        onClick = { onSmartDetectionChanged(true) },
                        modifier = Modifier.weight(1f),
                    )
                    DetectionModeChip(
                        title = stringResource(R.string.settings_detection_simple),
                        selected = !state.smartDetectionEnabled,
                        onClick = { onSmartDetectionChanged(false) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text = stringResource(
                        if (state.smartDetectionEnabled) {
                            R.string.settings_detection_smart_hint
                        } else {
                            R.string.settings_detection_simple_hint
                        }
                    ),
                    color = TextDim,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        item {
            Panel {
                Text(
                    text = stringResource(R.string.settings_voice_volume_title),
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Slider(
                    value = state.voiceVolume,
                    onValueChange = { value ->
                        val snapped = (kotlin.math.round(value * 4f) / 4f)
                        onVoiceVolumeChanged(snapped)
                    },
                    valueRange = 0f..2f,
                    steps = 7,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_voice_volume_min),
                        color = TextDim,
                        fontSize = 12.sp,
                    )
                    Text(
                        text = stringResource(R.string.settings_voice_volume_value, state.voiceVolume),
                        color = TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                    )
                    Text(
                        text = stringResource(R.string.settings_voice_volume_max),
                        color = if (state.voiceVolume > 1f) ZoneDanger else if (state.voiceVolume == 1f) NeonCyan else TextDim,
                        fontSize = 12.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(18.dp))
                        .background(BgSurface, RoundedCornerShape(18.dp))
                        .clickable(onClick = onVoicePreviewRequested)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.settings_voice_preview),
                        color = TextPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                    )
                }
            }
        }
        item {
            Panel {
                ToggleRow(
                    title = stringResource(R.string.settings_warnings_enabled),
                    checked = state.warningsEnabled,
                    onCheckedChange = onWarningsEnabledChanged,
                )
                ToggleRow(
                    title = stringResource(R.string.settings_voice_enabled),
                    checked = state.voiceEnabled,
                    onCheckedChange = onVoiceEnabledChanged,
                )
                ToggleRow(
                    title = stringResource(R.string.settings_censored_mode),
                    checked = state.censoredMode,
                    onCheckedChange = onCensoredModeChanged,
                )
            }
        }
    }
}

@Composable
private fun DetectionModeChip(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .border(
                width = 1.dp,
                color = if (selected) ZoneModerate else BorderSubtle,
                shape = RoundedCornerShape(18.dp),
            )
            .background(
                color = if (selected) ZoneModerate.copy(alpha = 0.14f) else BgSurface,
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            color = if (selected) TextPrimary else TextSecondary,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
        )
    }
}

private fun colorForThreshold(thresholdDb: Int) = when (NoiseZone.fromDb(thresholdDb.toFloat())) {
    NoiseZone.SAFE -> ZoneSafe
    NoiseZone.MODERATE -> ZoneModerate
    NoiseZone.LOUD -> ZoneLoud
    NoiseZone.DANGER -> ZoneDanger
}

@Composable
private fun Panel(
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderSubtle, RoundedCornerShape(24.dp))
            .background(BgElevated, RoundedCornerShape(24.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 15.sp,
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
