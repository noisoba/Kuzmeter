package com.kuzam.kuzzzmometer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Scaffold
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kuzam.kuzzzmometer.ui.components.CosmicBackground
import com.kuzam.kuzzzmometer.ui.main.MainScreen
import com.kuzam.kuzzzmometer.ui.main.MainViewModel
import com.kuzam.kuzzzmometer.ui.theme.KuzzzmometerTheme
import com.kuzam.kuzzzmometer.ui.theme.ZoneDanger

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KuzzzmometerTheme {
                val windowSizeClass = calculateWindowSizeClass(this)
                val audioLevel = viewModel.audioLevel.collectAsStateWithLifecycle().value
                val showWarning = viewModel.state.collectAsStateWithLifecycle().value.showWarning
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
                                modifier = Modifier.padding(innerPadding),
                                windowSizeClass = windowSizeClass,
                                viewModel = viewModel,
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
