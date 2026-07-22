package com.kuzma.metr

import android.app.Application
import com.adapty.Adapty
import com.adapty.models.AdaptyConfig
import com.adapty.utils.AdaptyLogLevel

class KuzmetrApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val sdkKey = BuildConfig.ADAPTY_SDK_KEY
        if (sdkKey.isBlank()) return

        Adapty.logLevel = AdaptyLogLevel.VERBOSE
        Adapty.activate(
            applicationContext,
            AdaptyConfig.Builder(sdkKey)
                .withAdIdCollectionDisabled(true)
                .withIpAddressCollectionDisabled(true)
                .build()
        )
    }
}
