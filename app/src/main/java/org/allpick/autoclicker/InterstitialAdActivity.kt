package org.allpick.autoclicker

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * Lightweight translucent host Activity that displays the preloaded AdMob Interstitial
 * strictly after auto-clicking has stopped, then immediately returns to the user's app.
 */
class InterstitialAdActivity : AppCompatActivity() {

    private var showed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (AutoClickAccessibilityService.isRunningNow || AdFreeBillingManager.isAdFree(this)) {
            finish()
            return
        }
    }

    override fun onResume() {
        super.onResume()
        if (showed) return
        showed = true

        AdManager.showInActivity(this) {
            if (!isFinishing && !isDestroyed) {
                finish()
                @Suppress("DEPRECATION")
                overridePendingTransition(0, 0)
            }
        }
    }
}
