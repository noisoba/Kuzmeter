package com.kuzma.metr

import android.os.Bundle
import android.view.WindowManager
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Scaffold
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.play.core.review.ReviewManagerFactory
import com.kuzma.metr.data.SettingsRepository
import com.kuzma.metr.data.AppLanguage
import com.kuzma.metr.ui.components.CosmicBackground
import com.kuzma.metr.ui.main.MainScreen
import com.kuzma.metr.ui.main.MainViewModel
import com.kuzma.metr.ui.theme.KuzzzmometerTheme
import com.kuzma.metr.ui.theme.ZoneDanger
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        val settingsRepository = SettingsRepository(applicationContext)
        val initialSettings = runBlocking { settingsRepository.settings.first() }
        val initialTag = AppLanguage.resolveTag(initialSettings.appLanguageTag)
        if (AppLanguage.currentTag() != initialTag) {
            AppLanguage.apply(initialSettings.appLanguageTag)
        }
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        observeLanguageChanges(settingsRepository)
        lifecycleScope.launch {
            settingsRepository.incrementLaunchCount()
        }
        setContent {
            KuzzzmometerTheme {
                val windowSizeClass = calculateWindowSizeClass(this)
                val audioLevel = viewModel.audioLevel.collectAsStateWithLifecycle().value
                val uiState = viewModel.state.collectAsStateWithLifecycle().value
                val settings = settingsRepository.settings.collectAsStateWithLifecycle(
                    initialValue = com.kuzma.metr.data.SettingsState()
                ).value
                val showWarning = settings.warningsEnabled && uiState.showWarning && !uiState.settingsVisible
                DisposableEffect(settings.keepScreenOn) {
                    if (settings.keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    onDispose { }
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    CosmicBackground(
                        modifier = Modifier.fillMaxSize(),
                        audioLevel = audioLevel,
                        onPulse = viewModel.audioPulseEvents,
                    )
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = Color.Transparent,
                        ) { innerPadding ->
                            MainScreen(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = innerPadding,
                                windowSizeClass = windowSizeClass,
                                viewModel = viewModel,
                                onManualRateRequest = { openStoreListing() },
                                onAutoReviewRequest = {
                                    lifecycleScope.launch {
                                        launchInAppReview()
                                        settingsRepository.setLastReviewPromptVersion(BuildConfig.VERSION_CODE)
                                    }
                                },
                            )
                        }
                    ScreenWarningEdgeGlow(
                        active = showWarning,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    private fun observeLanguageChanges(settingsRepository: SettingsRepository) {
        lifecycleScope.launch {
            settingsRepository.settings
                .map { AppLanguage.resolveTag(it.appLanguageTag) }
                .distinctUntilChanged()
                .collect { resolvedTag ->
                    if (AppLanguage.currentTag() != resolvedTag) {
                        AppLanguage.apply(resolvedTag)
                    }
                }
        }
    }

    private suspend fun launchInAppReview() {
        val manager = ReviewManagerFactory.create(this)
        val request = manager.requestReviewFlow()
        request.addOnCompleteListener { task ->
            if (!task.isSuccessful) return@addOnCompleteListener
            val reviewInfo = task.result
            manager.launchReviewFlow(this, reviewInfo)
        }
    }

    private fun openStoreListing() {
        val appPackage = packageName
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$appPackage")
        ).apply {
            setPackage("com.android.vending")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$appPackage")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(marketIntent) }
            .onFailure { startActivity(webIntent) }
    }

    override fun onPause() {
        // По требованию ТЗ: измерение работает только при открытом экране.
        viewModel.onAppPaused()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }
}

@Composable
private fun ScreenWarningEdgeGlow(
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val visibleAlpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (active) 340 else 520,
            easing = FastOutSlowInEasing,
        ),
        label = "screenWarningEdgeGlowAlpha",
    )
    if (visibleAlpha <= 0.001f) return

    val infinite = rememberInfiniteTransition(label = "screenWarningEdgeGlowPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(920, easing = LinearEasing),
        ),
        label = "screenWarningEdgeGlowPulseValue",
    )
    val alpha = visibleAlpha * pulse

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.00f to ZoneDanger.copy(alpha = 0.12f * alpha),
                            0.06f to ZoneDanger.copy(alpha = 0.07f * alpha),
                            0.15f to Color.Transparent,
                            0.85f to Color.Transparent,
                            0.94f to ZoneDanger.copy(alpha = 0.07f * alpha),
                            1.00f to ZoneDanger.copy(alpha = 0.12f * alpha),
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to ZoneDanger.copy(alpha = 0.08f * alpha),
                            0.08f to ZoneDanger.copy(alpha = 0.04f * alpha),
                            0.16f to Color.Transparent,
                            0.84f to Color.Transparent,
                            0.92f to ZoneDanger.copy(alpha = 0.03f * alpha),
                            1.00f to ZoneDanger.copy(alpha = 0.06f * alpha),
                        )
                    )
                )
        )
    }
}
