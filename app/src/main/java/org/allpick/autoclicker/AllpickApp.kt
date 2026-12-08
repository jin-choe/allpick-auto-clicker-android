package org.allpick.autoclicker

import android.app.Application
import com.google.android.gms.ads.MobileAds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AllpickApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        AdFreeBillingManager.init(this)
        appScope.launch {
            try {
                MobileAds.initialize(this@AllpickApp) {
                    AdManager.preloadInterstitial(this@AllpickApp)
                }
            } catch (_: Throwable) {
                // Never crash app startup if Play Services / WebView is temporarily unavailable
            }
        }
    }
}
