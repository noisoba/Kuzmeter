package com.kuzma.metr.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.adapty.models.AdaptyPaywallProduct
import com.adapty.models.AdaptyProfile
import com.adapty.models.AdaptyPurchaseResult
import com.adapty.ui.AdaptyPaywallScreen
import com.adapty.ui.AdaptyUI
import com.adapty.ui.listeners.AdaptyUiDefaultEventListener

@Composable
fun AdaptyPaywallOverlay(
    viewConfiguration: AdaptyUI.LocalizedViewConfiguration,
    products: List<AdaptyPaywallProduct>? = null,
    onPremiumActivated: () -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onDismiss)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
    ) {
        AdaptyPaywallScreen(
            viewConfiguration = viewConfiguration,
            products = products,
            eventListener = object : AdaptyUiDefaultEventListener() {
                override fun onActionPerformed(action: AdaptyUI.Action, context: android.content.Context) {
                    super.onActionPerformed(action, context)
                    if (action is AdaptyUI.Action.Close) {
                        onDismiss()
                    }
                }

                override fun onPaywallClosed() {
                    super.onPaywallClosed()
                    onDismiss()
                }

                override fun onPurchaseFinished(
                    purchaseResult: AdaptyPurchaseResult,
                    product: AdaptyPaywallProduct,
                    context: android.content.Context,
                ) {
                    super.onPurchaseFinished(purchaseResult, product, context)
                    onPremiumActivated()
                    onDismiss()
                }

                override fun onRestoreSuccess(
                    profile: AdaptyProfile,
                    context: android.content.Context,
                ) {
                    super.onRestoreSuccess(profile, context)
                    onPremiumActivated()
                    onDismiss()
                }
            },
        )
    }
}
