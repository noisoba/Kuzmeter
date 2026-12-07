package com.kuzma.metr.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.adapty.Adapty
import com.adapty.models.AdaptyPaywallProduct
import com.adapty.ui.AdaptyUI
import com.adapty.utils.AdaptyResult
import com.adapty.utils.seconds
import com.kuzma.metr.BuildConfig
import com.kuzma.metr.R
import com.kuzma.metr.data.SettingsRepository
import com.kuzma.metr.ui.components.AdaptyPaywallOverlay
import com.kuzma.metr.ui.components.GearGlyph
import com.kuzma.metr.ui.components.NoiseGauge
import com.kuzma.metr.ui.components.PermissionPrompt
import com.kuzma.metr.ui.components.SpectrumLandscape
import com.kuzma.metr.ui.components.StartStopButton
import com.kuzma.metr.ui.components.StatRow
import com.kuzma.metr.ui.components.WarningBanner
import com.kuzma.metr.ui.components.PhraseChoice
import com.kuzma.metr.ui.components.WarningVisualStyle
import com.kuzma.metr.ui.components.WarningVoiceEffect
import com.kuzma.metr.ui.settings.SettingsScreen
import com.kuzma.metr.ui.theme.BgDeep
import com.kuzma.metr.ui.theme.BgElevated
import com.kuzma.metr.ui.theme.BorderSubtle
import com.kuzma.metr.ui.theme.NeonCyan
import com.kuzma.metr.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import kotlin.math.abs

private val WarningOverlayHorizontalPadding = 16.dp
private val WarningOverlayTopPadding = 12.dp
private val WarningOverlayMaxWidth = 460.dp

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    windowSizeClass: WindowSizeClass,
    viewModel: MainViewModel = viewModel(),
    onManualRateRequest: () -> Unit = {},
    onAutoReviewRequest: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val settingsRepository = remember(context) { SettingsRepository(context.applicationContext) }
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(
        initialValue = com.kuzma.metr.data.SettingsState()
    )
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var warningVisualStyle by rememberSaveable { mutableStateOf(WarningVisualStyle.Default) }
    var warningTextOverride by rememberSaveable { mutableStateOf<String?>(null) }
    var previewVoiceEventId by rememberSaveable { mutableStateOf(0) }
    var paywallConfig by remember { mutableStateOf<AdaptyUI.LocalizedViewConfiguration?>(null) }
    var paywallProducts by remember { mutableStateOf<List<AdaptyPaywallProduct>?>(null) }
    var paywallLoading by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val paywallVisible = paywallConfig != null
    val premiumLocked = settings.launchCount >= 5 && !settings.premiumUnlocked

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
        }
    }

    LaunchedEffect(settings.thresholdDb) {
        viewModel.setWarningThresholdDb(settings.thresholdDb.toFloat())
    }

    LaunchedEffect(settings.smartDetectionEnabled) {
        viewModel.setSmartDetectionEnabled(settings.smartDetectionEnabled)
    }

    LaunchedEffect(Unit) {
        if (BuildConfig.ADAPTY_SDK_KEY.isBlank()) return@LaunchedEffect
        Adapty.getProfile { result ->
            if (result is AdaptyResult.Success && result.value.accessLevels.values.any { it.isActive }) {
                scope.launch { settingsRepository.setPremiumUnlocked(true) }
            } else {
                Adapty.restorePurchases { restored ->
                    if (restored is AdaptyResult.Success) {
                        val premiumActive = restored.value.accessLevels.values.any { it.isActive }
                        scope.launch { settingsRepository.setPremiumUnlocked(premiumActive) }
                    }
                }
            }
        }
    }

    LaunchedEffect(premiumLocked) {
        if (premiumLocked) {
            if (settings.smartDetectionEnabled) {
                settingsRepository.setSmartDetectionEnabled(false)
                viewModel.setSmartDetectionEnabled(false)
            }
            if (settings.keepScreenOn) {
                settingsRepository.setKeepScreenOn(false)
            }
            if (!settings.censoredMode) {
                settingsRepository.setCensoredMode(true)
            }
        }
    }

    LaunchedEffect(showSettings) {
        viewModel.onSettingsVisibilityChanged(showSettings)
        if (!showSettings &&
            settings.launchCount >= 4 &&
            settings.lastReviewPromptVersion < BuildConfig.VERSION_CODE
        ) {
            onAutoReviewRequest()
        }
    }

    LaunchedEffect(state.showWarning) {
        if (!state.showWarning) {
            warningVisualStyle = WarningVisualStyle.Default
            warningTextOverride = null
        }
    }

    LaunchedEffect(state.warningEventId) {
        if (state.warningEventId > 0) {
            warningTextOverride = null
        }
    }

    DisposableEffect(lifecycleOwner, paywallVisible) {
        val observer = LifecycleEventObserver { _, event ->
            if (paywallVisible && event == Lifecycle.Event.ON_STOP) {
                paywallConfig = null
                paywallProducts = null
                paywallLoading = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    fun openPaywall() {
        if (!BuildConfig.PREMIUM_PURCHASES_ENABLED) {
            Toast.makeText(context, R.string.premium_purchases_paused, Toast.LENGTH_SHORT).show()
            return
        }
        if (BuildConfig.ADAPTY_SDK_KEY.isBlank()) {
            Toast.makeText(context, context.getString(R.string.paywall_missing_sdk_key), Toast.LENGTH_SHORT).show()
            return
        }
        if (BuildConfig.ADAPTY_PAYWALL_PLACEMENT_ID.isBlank()) {
            Toast.makeText(context, context.getString(R.string.paywall_missing_placement), Toast.LENGTH_SHORT).show()
            return
        }
        if (paywallLoading) return
        paywallLoading = true
        val localeTag = settings.appLanguageTag ?: "en"
        Adapty.getPaywall(
            BuildConfig.ADAPTY_PAYWALL_PLACEMENT_ID,
            locale = localeTag,
            loadTimeout = 10.seconds,
        ) { result ->
            when (result) {
                is AdaptyResult.Success -> {
                    val paywall = result.value
                    if (!paywall.hasViewConfiguration) {
                        paywallLoading = false
                        Toast.makeText(context, context.getString(R.string.paywall_loading_error), Toast.LENGTH_SHORT).show()
                        return@getPaywall
                    }
                    Adapty.getPaywallProducts(paywall) { productsResult ->
                        when (productsResult) {
                            is AdaptyResult.Success -> {
                                AdaptyUI.getViewConfiguration(paywall) { configResult ->
                                    when (configResult) {
                                        is AdaptyResult.Success -> {
                                            paywallConfig = configResult.value
                                            paywallProducts = productsResult.value
                                            paywallLoading = false
                                        }
                                        is AdaptyResult.Error -> {
                                            paywallLoading = false
                                            Toast.makeText(context, context.getString(R.string.paywall_loading_error), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                            is AdaptyResult.Error -> {
                                paywallLoading = false
                                Toast.makeText(context, context.getString(R.string.paywall_loading_error), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                is AdaptyResult.Error -> {
                    paywallLoading = false
                    Toast.makeText(context, context.getString(R.string.paywall_loading_error), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
    ) {
        if (!state.hasPermission && !paywallVisible) {
            PermissionPrompt(
                modifier = Modifier.padding(contentPadding),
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
                    contentPadding = contentPadding,
                    viewModel = viewModel,
                    showBeerButton = BuildConfig.PREMIUM_PURCHASES_ENABLED && !settings.premiumUnlocked,
                    isCompact = isCompact,
                    isLandscape = isLandscape,
                    onBeerClick = ::openPaywall,
                    onSettingsClick = { showSettings = true },
                )
            }

            WarningBanner(
                visible = !showSettings && settings.warningsEnabled && state.showWarning,
                visualStyle = warningVisualStyle,
                textOverride = warningTextOverride,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(
                        start = contentPadding.calculateStartPadding(LocalLayoutDirection.current) + WarningOverlayHorizontalPadding,
                        top = contentPadding.calculateTopPadding() + WarningOverlayTopPadding,
                        end = contentPadding.calculateEndPadding(LocalLayoutDirection.current) + WarningOverlayHorizontalPadding,
                        bottom = WarningOverlayTopPadding,
                    )
                    .widthIn(max = WarningOverlayMaxWidth),
            )
            WarningVoiceEffect(
                warningEventId = if (showSettings) 0 else state.warningEventId,
                previewEventId = previewVoiceEventId,
                enabled = settings.voiceEnabled,
                volume = settings.voiceVolume,
                languageTag = settings.appLanguageTag,
                voiceName = settings.voiceName,
                censoredMode = settings.censoredMode,
                onSpeakingChanged = viewModel::onVoicePlaybackChanged,
                onPresentationSelected = { phrase: PhraseChoice ->
                    warningVisualStyle = phrase.visualStyle
                    warningTextOverride = null
                },
            )

            SettingsSheetOverlay(
                visible = showSettings,
                onDismiss = { showSettings = false },
            ) {
                SettingsScreen(
                    modifier = it,
                    state = settings,
                    premiumLocked = premiumLocked,
                    onPremiumFeatureRequested = ::openPaywall,
                    onThresholdSelected = { value ->
                        scope.launch { settingsRepository.setThresholdDb(value) }
                    },
                    onRateAppRequested = onManualRateRequest,
                    onAppLanguageTagChanged = { value ->
                        scope.launch { settingsRepository.setAppLanguageTag(value) }
                    },
                    onKeepScreenOnChanged = { enabled ->
                        if (premiumLocked) {
                            openPaywall()
                        } else {
                            scope.launch { settingsRepository.setKeepScreenOn(enabled) }
                        }
                    },
                    onWarningsEnabledChanged = { enabled ->
                        scope.launch { settingsRepository.setWarningsEnabled(enabled) }
                    },
                    onVoiceVolumeChanged = { value ->
                        scope.launch { settingsRepository.setVoiceVolume(value) }
                    },
                    onVoiceNameChanged = { value ->
                        if (premiumLocked) {
                            openPaywall()
                        } else {
                            scope.launch { settingsRepository.setVoiceName(value) }
                        }
                    },
                    onVoicePreviewRequested = {
                        previewVoiceEventId += 1
                    },
                    onVoiceEnabledChanged = { enabled ->
                        scope.launch { settingsRepository.setVoiceEnabled(enabled) }
                    },
                    onCensoredModeChanged = { enabled ->
                        if (premiumLocked) {
                            openPaywall()
                        } else {
                            scope.launch { settingsRepository.setCensoredMode(enabled) }
                        }
                    },
                    onSmartDetectionChanged = { enabled ->
                        if (premiumLocked && enabled) {
                            openPaywall()
                        } else {
                            scope.launch { settingsRepository.setSmartDetectionEnabled(enabled) }
                            viewModel.setSmartDetectionEnabled(enabled)
                        }
                    },
                )
            }

            if (paywallConfig != null) {
                AdaptyPaywallOverlay(
                    viewConfiguration = paywallConfig!!,
                    products = paywallProducts,
                    onPremiumActivated = {
                        scope.launch { settingsRepository.setPremiumUnlocked(true) }
                    },
                    onDismiss = {
                        paywallConfig = null
                        paywallProducts = null
                        paywallLoading = false
                    },
                    modifier = Modifier.fillMaxSize(),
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
    contentPadding: PaddingValues,
    viewModel: MainViewModel,
    showBeerButton: Boolean,
    isCompact: Boolean,
    isLandscape: Boolean,
    onBeerClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val aspectRatio = configuration.screenWidthDp.toFloat() / configuration.screenHeightDp.toFloat()
    val isSquareish = abs(aspectRatio - 1f) <= 0.18f
    val isFoldLike = configuration.smallestScreenWidthDp >= 600 && aspectRatio <= 1.45f

    if (isSquareish || isFoldLike) {
        SquareContent(
            state = state,
            peakLevel = peakLevel,
            contentPadding = contentPadding,
            viewModel = viewModel,
            showBeerButton = showBeerButton,
            onBeerClick = onBeerClick,
            onSettingsClick = onSettingsClick,
        )
    } else if (isCompact && !isLandscape) {
        PortraitContent(
            state = state,
            peakLevel = peakLevel,
            contentPadding = contentPadding,
            viewModel = viewModel,
            showBeerButton = showBeerButton,
            onBeerClick = onBeerClick,
            onSettingsClick = onSettingsClick,
        )
    } else {
        LandscapeContent(
            state = state,
            peakLevel = peakLevel,
            contentPadding = contentPadding,
            viewModel = viewModel,
            showBeerButton = showBeerButton,
            onBeerClick = onBeerClick,
            onSettingsClick = onSettingsClick,
        )
    }
}

@Composable
private fun PortraitContent(
    state: UiState,
    peakLevel: Float,
    contentPadding: PaddingValues,
    viewModel: MainViewModel,
    showBeerButton: Boolean,
    onBeerClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val layoutDirection = LocalLayoutDirection.current
    val isShortScreen = screenHeightDp < 820
    val topSpacerWeight = if (isShortScreen) 0.06f else 0.16f
    val analyzerHeight = if (isShortScreen) 132.dp else 184.dp
    val analyzerGap = if (isShortScreen) 0.dp else 2.dp
    val lowerSpacerWeight = if (isShortScreen) 0.02f else 0.08f
    val controlsTopGap = if (isShortScreen) 8.dp else 16.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = contentPadding.calculateStartPadding(layoutDirection) + 12.dp,
                top = contentPadding.calculateTopPadding() + 32.dp,
                end = contentPadding.calculateEndPadding(layoutDirection) + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
            ),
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
            showBeerButton = showBeerButton,
            onStartStopClick = viewModel::onStartStopClicked,
            onBeerClick = onBeerClick,
            onSettingsClick = onSettingsClick,
        )
    }
}

@Composable
private fun SquareContent(
    state: UiState,
    peakLevel: Float,
    contentPadding: PaddingValues,
    viewModel: MainViewModel,
    showBeerButton: Boolean,
    onBeerClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val layoutDirection = LocalLayoutDirection.current
    val shortestSide = minOf(configuration.screenWidthDp, configuration.screenHeightDp)
    val gaugeMaxSize = (shortestSide * 0.56f).coerceIn(280f, 420f).dp
    val analyzerWidth = (shortestSide * 0.74f).coerceIn(260f, 480f).dp
    val analyzerHeight = (shortestSide * 0.18f).coerceIn(96f, 132f).dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = contentPadding.calculateStartPadding(layoutDirection) + 18.dp,
                top = contentPadding.calculateTopPadding() + 18.dp,
                end = contentPadding.calculateEndPadding(layoutDirection) + 18.dp,
                bottom = contentPadding.calculateBottomPadding() + 18.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppHeader()
        Spacer(Modifier.weight(0.10f))
        NoiseGauge(
            db = state.sample.db,
            zone = state.sample.zone,
            modifier = Modifier
                .size(gaugeMaxSize),
        )
        Spacer(Modifier.height(6.dp))
        SpectrumLandscape(
            spectrum = state.sample.spectrum.toFloatArray(),
            peakLevel = peakLevel,
            modifier = Modifier
                .width(analyzerWidth)
                .height(analyzerHeight),
        )
        Spacer(Modifier.height(12.dp))
        StatRow(
            min = state.sample.min,
            avg = state.sample.avg,
            max = state.sample.max,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = analyzerWidth),
        )
        Spacer(Modifier.weight(0.08f))
        ControlsRow(
            isRecording = state.isRecording,
            showBeerButton = showBeerButton,
            onStartStopClick = viewModel::onStartStopClicked,
            onBeerClick = onBeerClick,
            onSettingsClick = onSettingsClick,
        )
    }
}

@Composable
private fun LandscapeContent(
    state: UiState,
    peakLevel: Float,
    contentPadding: PaddingValues,
    viewModel: MainViewModel,
    showBeerButton: Boolean,
    onBeerClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = contentPadding.calculateStartPadding(layoutDirection) + 18.dp,
                top = contentPadding.calculateTopPadding() + 14.dp,
                end = contentPadding.calculateEndPadding(layoutDirection) + 18.dp,
                bottom = contentPadding.calculateBottomPadding() + 14.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .widthIn(max = 1180.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .widthIn(max = 640.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                NoiseGauge(
                    db = state.sample.db,
                    zone = state.sample.zone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                )
                Spacer(Modifier.height(8.dp))
                SpectrumLandscape(
                    spectrum = state.sample.spectrum.toFloatArray(),
                    peakLevel = peakLevel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(128.dp),
                )
            }
            Spacer(Modifier.width(20.dp))
            Column(
                modifier = Modifier
                    .weight(0.86f)
                    .fillMaxHeight()
                    .padding(vertical = 18.dp)
                    .widthIn(max = 360.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppHeader()
                Spacer(Modifier.height(28.dp))
                StatRow(
                    min = state.sample.min,
                    avg = state.sample.avg,
                    max = state.sample.max,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(28.dp))
                ControlsRow(
                    isRecording = state.isRecording,
                    showBeerButton = showBeerButton,
                    onStartStopClick = viewModel::onStartStopClicked,
                    onBeerClick = onBeerClick,
                    onSettingsClick = onSettingsClick,
                )
            }
        }
    }
}

@Composable
private fun ControlsRow(
    isRecording: Boolean,
    showBeerButton: Boolean,
    onStartStopClick: () -> Unit,
    onBeerClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 312.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (showBeerButton) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(42.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(BgElevated.copy(alpha = 0.98f))
                    .clickable(onClick = onBeerClick)
                    .padding(horizontal = 0.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "\uD83C\uDF7A",
                    color = NeonCyan,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Normal,
                    fontSize = 18.sp,
                )
            }
        }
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
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = stringResource(R.string.app_subtitle),
            color = TextSecondary,
            fontFamily = FontFamily.SansSerif,
            fontSize = 11.sp,
            letterSpacing = 1.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
