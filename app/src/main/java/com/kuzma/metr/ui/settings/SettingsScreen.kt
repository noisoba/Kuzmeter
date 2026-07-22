package com.kuzma.metr.ui.settings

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuzma.metr.BuildConfig
import com.kuzma.metr.R
import com.kuzma.metr.audio.TtsVoiceOption
import com.kuzma.metr.audio.queryTtsVoices
import com.kuzma.metr.data.AppLanguage
import com.kuzma.metr.data.SettingsState
import com.kuzma.metr.domain.NoiseZone
import com.kuzma.metr.ui.theme.BgElevated
import com.kuzma.metr.ui.theme.BgSurface
import com.kuzma.metr.ui.theme.BorderSubtle
import com.kuzma.metr.ui.theme.NeonCyan
import com.kuzma.metr.ui.theme.NeonMagenta
import com.kuzma.metr.ui.theme.TextDim
import com.kuzma.metr.ui.theme.TextPrimary
import com.kuzma.metr.ui.theme.TextSecondary
import com.kuzma.metr.ui.theme.ZoneDanger
import com.kuzma.metr.ui.theme.ZoneLoud
import com.kuzma.metr.ui.theme.ZoneModerate
import com.kuzma.metr.ui.theme.ZoneSafe
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.drop

private val ThresholdValues = (50..120 step 5).toList()

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(
    state: SettingsState,
    premiumLocked: Boolean,
    onPremiumFeatureRequested: () -> Unit,
    onThresholdSelected: (Int) -> Unit,
    onRateAppRequested: () -> Unit,
    onAppLanguageTagChanged: (String?) -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    onWarningsEnabledChanged: (Boolean) -> Unit,
    onVoiceVolumeChanged: (Float) -> Unit,
    onVoiceNameChanged: (String?) -> Unit,
    onVoicePreviewRequested: () -> Unit,
    onVoiceEnabledChanged: (Boolean) -> Unit,
    onCensoredModeChanged: (Boolean) -> Unit,
    onSmartDetectionChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val initialPage = ThresholdValues.indexOf(state.thresholdDb).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage) { ThresholdValues.size }
    val voiceOptions by produceState<List<TtsVoiceOption>>(initialValue = emptyList(), context) {
        value = queryTtsVoices(context, state.appLanguageTag)
    }
    val selectedLanguageLabel = AppLanguage.fromTag(state.appLanguageTag)?.nativeLabel
        ?: stringResource(R.string.settings_language_system)
    val selectedVoiceLabel = voiceOptions.firstOrNull { it.name == state.voiceName }?.label
        ?: stringResource(R.string.settings_voice_type_default)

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = "v.${BuildConfig.VERSION_NAME} b.${BuildConfig.VERSION_CODE}",
                    color = TextSecondary.copy(alpha = 0.56f),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(BgElevated)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(20.dp))
                    .clickable(onClick = onRateAppRequested)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Color(0x33FFC94A)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "★",
                        color = Color(0xFFFFC94A),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_rate_app_action),
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "›",
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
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
                        enabled = !premiumLocked,
                        onClick = {
                            if (premiumLocked) onPremiumFeatureRequested() else onSmartDetectionChanged(true)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    DetectionModeChip(
                        title = stringResource(R.string.settings_detection_simple),
                        selected = !state.smartDetectionEnabled,
                        enabled = true,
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
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_voice_type_title),
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 10.dp),
                )
                VoiceDropdown(
                    selectedLabel = selectedVoiceLabel,
                    options = voiceOptions,
                    selectedVoiceName = state.voiceName,
                    enabled = !premiumLocked,
                    onSelected = onVoiceNameChanged,
                    onLockedClick = onPremiumFeatureRequested,
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (voiceOptions.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_voice_type_unavailable),
                        color = TextDim,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        item {
            Panel {
                Text(
                    text = stringResource(R.string.settings_language_title),
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                LanguageDropdown(
                    selectedLabel = selectedLanguageLabel,
                    selectedLanguageTag = state.appLanguageTag,
                    onSelected = onAppLanguageTagChanged,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    text = stringResource(R.string.settings_language_hint),
                    color = TextDim,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        item {
            Panel {
                ToggleRow(
                    title = stringResource(R.string.settings_keep_screen_on),
                    checked = state.keepScreenOn,
                    enabled = !premiumLocked,
                    onLockedClick = onPremiumFeatureRequested,
                    onCheckedChange = onKeepScreenOnChanged,
                )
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
                    enabled = !premiumLocked,
                    onLockedClick = onPremiumFeatureRequested,
                    onCheckedChange = onCensoredModeChanged,
                )
            }
        }
    }
}

@Composable
private fun LanguageDropdown(
    selectedLabel: String,
    selectedLanguageTag: String?,
    onSelected: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    var anchorWidthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { anchorWidthPx = it.size.width }
                .border(
                    width = 1.dp,
                    color = if (expanded) NeonCyan else BorderSubtle,
                    shape = RoundedCornerShape(16.dp),
                )
                .background(BgSurface, RoundedCornerShape(16.dp))
                .clickable { expanded = true }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = selectedLabel,
                color = TextPrimary,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (expanded) "▲" else "▼",
                color = if (expanded) NeonCyan else TextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(
                with(density) { anchorWidthPx.toDp() }
            ),
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.settings_language_system),
                        color = if (selectedLanguageTag == null) TextPrimary else TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (selectedLanguageTag == null) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                onClick = {
                    expanded = false
                    onSelected(null)
                },
            )
            AppLanguage.entries.forEach { language ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = language.nativeLabel,
                            color = if (selectedLanguageTag == language.tag) TextPrimary else TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (selectedLanguageTag == language.tag) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelected(language.tag)
                    },
                )
            }
        }
    }
}

@Composable
private fun VoiceDropdown(
    selectedLabel: String,
    options: List<TtsVoiceOption>,
    selectedVoiceName: String?,
    enabled: Boolean,
    onSelected: (String?) -> Unit,
    onLockedClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    var anchorWidthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    Box(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { anchorWidthPx = it.size.width }
                .border(
                    width = 1.dp,
                    color = if (!enabled) BorderSubtle.copy(alpha = 0.54f) else if (expanded) NeonCyan else BorderSubtle,
                    shape = RoundedCornerShape(16.dp),
                )
                .background(BgSurface, RoundedCornerShape(16.dp))
                .clickable {
                    if (enabled) expanded = true else onLockedClick()
                }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = selectedLabel,
                color = if (enabled) TextPrimary else TextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (expanded) "▲" else "▼",
                color = if (!enabled) TextDim else if (expanded) NeonCyan else TextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(
                with(density) { anchorWidthPx.toDp() }
            ),
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.settings_voice_type_default),
                        color = if (selectedVoiceName == null) TextPrimary else TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (selectedVoiceName == null) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                onClick = {
                    expanded = false
                    onSelected(null)
                },
            )
            options.forEach { voice ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = voice.label,
                            color = if (selectedVoiceName == voice.name) TextPrimary else TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (selectedVoiceName == voice.name) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelected(voice.name)
                    },
                )
            }
        }
    }
}

@Composable
private fun DetectionModeChip(
    title: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .border(
                width = 1.dp,
                color = if (!enabled) BorderSubtle.copy(alpha = 0.54f) else if (selected) ZoneModerate else BorderSubtle,
                shape = RoundedCornerShape(18.dp),
            )
            .background(
                color = if (!enabled) BgSurface.copy(alpha = 0.72f) else if (selected) ZoneModerate.copy(alpha = 0.14f) else BgSurface,
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            color = if (!enabled) TextDim else if (selected) TextPrimary else TextSecondary,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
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
    enabled: Boolean = true,
    onLockedClick: (() -> Unit)? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !enabled && onLockedClick != null) {
                onLockedClick?.invoke()
            },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = if (enabled) TextPrimary else TextSecondary,
            fontSize = 15.sp,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = {
                if (enabled) onCheckedChange(it) else onLockedClick?.invoke()
            },
        )
    }
}
