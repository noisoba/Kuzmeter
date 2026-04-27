package com.kuzam.kuzzzmometer.ui.main

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kuzam.kuzzzmometer.R
import com.kuzam.kuzzzmometer.data.SettingsRepository
import com.kuzam.kuzzzmometer.ui.components.GearGlyph
import com.kuzam.kuzzzmometer.ui.components.NoiseGauge
import com.kuzam.kuzzzmometer.ui.components.PermissionPrompt
import com.kuzam.kuzzzmometer.ui.components.SpectrumLandscape
import com.kuzam.kuzzzmometer.ui.components.StartStopButton
import com.kuzam.kuzzzmometer.ui.components.StatRow
import com.kuzam.kuzzzmometer.ui.components.WarningBanner
import com.kuzam.kuzzzmometer.ui.components.PhraseChoice
import com.kuzam.kuzzzmometer.ui.components.WarningVisualStyle
import com.kuzam.kuzzzmometer.ui.components.WarningVoiceEffect
import com.kuzam.kuzzzmometer.ui.settings.SettingsScreen
import com.kuzam.kuzzzmometer.ui.theme.BgDeep
import com.kuzam.kuzzzmometer.ui.theme.BgElevated
import com.kuzam.kuzzzmometer.ui.theme.BorderSubtle
import com.kuzam.kuzzzmometer.ui.theme.NeonCyan
import com.kuzam.kuzzzmometer.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import kotlin.math.abs

private val WarningOverlayHorizontalPadding = 16.dp
private val WarningOverlayTopPadding = 12.dp
private val WarningOverlayMaxWidth = 460.dp

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    windowSizeClass: WindowSizeClass,
    viewModel: MainViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val spyBannerText = stringResource(R.string.warning_overlay_text_spy)
    val settingsRepository = remember(context) { SettingsRepository(context.applicationContext) }
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = com.kuzam.kuzzzmometer.data.SettingsState()
    )
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var warningVisualStyle by rememberSaveable { mutableStateOf(WarningVisualStyle.Default) }
    var warningTextOverride by rememberSaveable { mutableStateOf<String?>(null) }
    var warningVisualResolvedEventId by rememberSaveable { mutableIntStateOf(0) }
    var previewVoiceEventId by rememberSaveable { mutableStateOf(0) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> viewModel.onPermissionResult(granted) }

    LaunchedEffect(state.permissionRequested) {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.syncPermission(granted)
        if (granted) {
            viewModel.onPermissionResult(true)
        } else if (!state.permissionRequested) {
            viewModel.onPermissionRequestLaunched()
            permLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(settings.thresholdDb) {
        viewModel.setWarningThresholdDb(settings.thresholdDb.toFloat())
    }

    LaunchedEffect(settings.smartDetectionEnabled) {
        viewModel.setSmartDetectionEnabled(settings.smartDetectionEnabled)
    }

    LaunchedEffect(state.showWarning) {
        if (!state.showWarning) {
            warningVisualStyle = WarningVisualStyle.Default
            warningTextOverride = null
            warningVisualResolvedEventId = 0
        }
    }

    LaunchedEffect(state.warningEventId) {
        if (state.warningEventId > 0) {
            warningTextOverride = null
            warningVisualResolvedEventId = 0
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
    ) {
        if (!state.hasPermission) {
            PermissionPrompt(
                onRequest = {
                    viewModel.onPermissionRequestLaunched()
                    permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
            )
        } else {
            val isCompact = windowSizeClass.widthSizeClass == WindowWidthSizeClass.Compact
            val isLandscape = LocalConfiguration.current.screenWidthDp >
                LocalConfiguration.current.screenHeightDp
            Box(modifier = Modifier.matchParentSize()) {
                MainContent(
                    state = state,
                    peakLevel = audioLevel,
                    viewModel = viewModel,
                    isCompact = isCompact,
                    isLandscape = isLandscape,
                    onSettingsClick = { showSettings = true },
                )
            }

            WarningBanner(
                visible = settings.warningsEnabled && state.showWarning && (
                    !settings.voiceEnabled || warningVisualResolvedEventId == state.warningEventId
                ),
                visualStyle = warningVisualStyle,
                textOverride = warningTextOverride,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(
                        horizontal = WarningOverlayHorizontalPadding,
                        vertical = WarningOverlayTopPadding,
                    )
                    .widthIn(max = WarningOverlayMaxWidth),
            )
            WarningVoiceEffect(
                warningEventId = state.warningEventId,
                previewEventId = previewVoiceEventId,
                enabled = settings.voiceEnabled,
                volume = settings.voiceVolume,
                censoredMode = settings.censoredMode,
                onSpeakingChanged = viewModel::onVoicePlaybackChanged,
                onPresentationSelected = { phrase: PhraseChoice ->
                    warningVisualStyle = phrase.visualStyle
                    warningTextOverride = if (phrase.visualStyle == WarningVisualStyle.Spy) {
                        spyBannerText
                    } else {
                        null
                    }
                    warningVisualResolvedEventId = state.warningEventId
                },
            )

            SettingsSheetOverlay(
                visible = showSettings,
                onDismiss = { showSettings = false },
            ) {
                SettingsScreen(
                    modifier = it,
                    state = settings,
                    onThresholdSelected = { value ->
                        scope.launch { settingsRepository.setThresholdDb(value) }
                    },
                    onWarningsEnabledChanged = { enabled ->
                        scope.launch { settingsRepository.setWarningsEnabled(enabled) }
                    },
                    onVoiceVolumeChanged = { value ->
                        scope.launch { settingsRepository.setVoiceVolume(value) }
                    },
                    onVoicePreviewRequested = {
                        previewVoiceEventId += 1
                    },
                    onVoiceEnabledChanged = { enabled ->
                        scope.launch { settingsRepository.setVoiceEnabled(enabled) }
                    },
                    onCensoredModeChanged = { enabled ->
                        scope.launch { settingsRepository.setCensoredMode(enabled) }
                    },
                    onSmartDetectionChanged = { enabled ->
                        scope.launch { settingsRepository.setSmartDetectionEnabled(enabled) }
                        viewModel.setSmartDetectionEnabled(enabled)
                    },
                )
            }
        }
    }
}

@Composable
private fun SettingsSheetOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    BackHandler(enabled = visible, onBack = onDismiss)
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 28.dp.toPx() }
    var accumulatedDragPx by remember { mutableFloatStateOf(0f) }
    val dragState = rememberDraggableState { delta ->
        if (delta > 0f) {
            accumulatedDragPx += delta
            if (accumulatedDragPx >= dismissThresholdPx) {
                accumulatedDragPx = 0f
                onDismiss()
            }
        } else {
            accumulatedDragPx = 0f
        }
    }
    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y > 0f) {
                    accumulatedDragPx += available.y
                    if (accumulatedDragPx >= dismissThresholdPx) {
                        accumulatedDragPx = 0f
                        onDismiss()
                    }
                    return available
                }
                return Offset.Zero
            }
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(180)) + slideInVertically(
            animationSpec = tween(240, easing = FastOutSlowInEasing),
            initialOffsetY = { it / 5 },
        ),
        exit = fadeOut(animationSpec = tween(160)) + slideOutVertically(
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            targetOffsetY = { it },
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        val sheetProgress by animateFloatAsState(
            targetValue = if (visible) 1f else 0f,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            label = "settingsSheetProgress",
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDeep.copy(alpha = 0.72f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .graphicsLayer {
                        translationY = (1f - sheetProgress) * 220f
                        alpha = 0.82f + 0.18f * sheetProgress
                    }
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(BgElevated)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = dragState,
                        onDragStopped = {
                            accumulatedDragPx = 0f
                        },
                    )
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 8.dp)
                            .widthIn(min = 48.dp, max = 48.dp)
                            .height(4.dp)
                            .background(BorderSubtle, RoundedCornerShape(999.dp))
                    )
                    content(
                        Modifier
                            .nestedScroll(nestedScrollConnection)
                            .draggable(
                                orientation = Orientation.Vertical,
                                state = dragState,
                                onDragStopped = {
                                    accumulatedDragPx = 0f
                                },
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun MainContent(
    state: UiState,
    peakLevel: Float,
    viewModel: MainViewModel,
    isCompact: Boolean,
    isLandscape: Boolean,
    onSettingsClick: () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val aspectRatio = configuration.screenWidthDp.toFloat() / configuration.screenHeightDp.toFloat()
    val isSquareish = abs(aspectRatio - 1f) <= 0.18f

    if (isSquareish) {
        SquareContent(
            state = state,
            peakLevel = peakLevel,
            viewModel = viewModel,
            onSettingsClick = onSettingsClick,
        )
    } else if (isCompact && !isLandscape) {
        PortraitContent(
            state = state,
            peakLevel = peakLevel,
            viewModel = viewModel,
            onSettingsClick = onSettingsClick,
        )
    } else {
        LandscapeContent(
            state = state,
            peakLevel = peakLevel,
            viewModel = viewModel,
            onSettingsClick = onSettingsClick,
        )
    }
}

@Composable
private fun PortraitContent(
    state: UiState,
    peakLevel: Float,
    viewModel: MainViewModel,
    onSettingsClick: () -> Unit,
) {
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val isShortScreen = screenHeightDp < 820
    val topSpacerWeight = if (isShortScreen) 0.06f else 0.16f
    val analyzerHeight = if (isShortScreen) 132.dp else 184.dp
    val analyzerGap = if (isShortScreen) 0.dp else 2.dp
    val lowerSpacerWeight = if (isShortScreen) 0.02f else 0.08f
    val controlsTopGap = if (isShortScreen) 8.dp else 16.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
            .padding(top = 32.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppHeader()
        Spacer(Modifier.weight(topSpacerWeight))
        NoiseGauge(
            db = state.sample.db,
            zone = state.sample.zone,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp),
        )
        Spacer(Modifier.height(analyzerGap))
        SpectrumLandscape(
            spectrum = state.sample.spectrum.toFloatArray(),
            peakLevel = peakLevel,
            modifier = Modifier
                .fillMaxWidth()
                .height(analyzerHeight),
        )
        Spacer(Modifier.weight(lowerSpacerWeight))
        StatRow(
            min = state.sample.min,
            avg = state.sample.avg,
            max = state.sample.max,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp),
        )
        Spacer(Modifier.height(controlsTopGap))
        ControlsRow(
            isRecording = state.isRecording,
            onStartStopClick = viewModel::onStartStopClicked,
            onSettingsClick = onSettingsClick,
        )
    }
}

@Composable
private fun SquareContent(
    state: UiState,
    peakLevel: Float,
    viewModel: MainViewModel,
    onSettingsClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppHeader()
        Spacer(Modifier.height(18.dp))
        NoiseGauge(
            db = state.sample.db,
            zone = state.sample.zone,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .widthIn(max = 520.dp),
        )
        Spacer(Modifier.height(4.dp))
        SpectrumLandscape(
            spectrum = state.sample.spectrum.toFloatArray(),
            peakLevel = peakLevel,
            modifier = Modifier
                .fillMaxWidth()
                .height(224.dp)
                .widthIn(max = 520.dp),
        )
        Spacer(Modifier.height(12.dp))
        StatRow(
            min = state.sample.min,
            avg = state.sample.avg,
            max = state.sample.max,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
        )
        Spacer(Modifier.height(18.dp))
        ControlsRow(
            isRecording = state.isRecording,
            onStartStopClick = viewModel::onStartStopClicked,
            onSettingsClick = onSettingsClick,
        )
    }
}

@Composable
private fun LandscapeContent(
    state: UiState,
    peakLevel: Float,
    viewModel: MainViewModel,
    onSettingsClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1.08f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
            ) {
                NoiseGauge(
                    db = state.sample.db,
                    zone = state.sample.zone,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                SpectrumLandscape(
                    spectrum = state.sample.spectrum.toFloatArray(),
                    peakLevel = peakLevel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier
                    .weight(0.92f)
                    .fillMaxHeight()
                    .padding(vertical = 12.dp)
                    .widthIn(max = 320.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppHeader()
                StatRow(
                    min = state.sample.min,
                    avg = state.sample.avg,
                    max = state.sample.max,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                )
                ControlsRow(
                    isRecording = state.isRecording,
                    onStartStopClick = viewModel::onStartStopClicked,
                    onSettingsClick = onSettingsClick,
                )
            }
        }
    }
}

@Composable
private fun ControlsRow(
    isRecording: Boolean,
    onStartStopClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 312.dp),
        contentAlignment = Alignment.Center,
    ) {
        StartStopButton(
            isRecording = isRecording,
            onClick = onStartStopClick,
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(42.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(BgElevated.copy(alpha = 0.98f))
                .clickable(onClick = onSettingsClick)
                .padding(10.dp),
        ) {
            GearGlyph(
                color = NeonCyan,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun AppHeader() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(R.string.app_name).uppercase(),
            color = NeonCyan,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            letterSpacing = 6.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(R.string.app_subtitle),
            color = TextSecondary,
            fontFamily = FontFamily.SansSerif,
            fontSize = 12.sp,
            letterSpacing = 1.sp,
        )
    }
}
