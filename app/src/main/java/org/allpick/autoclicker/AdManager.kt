package org.allpick.autoclicker

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages AdMob Interstitial Ads with strict policy, Ad-Free subscription, and invalid-click safeguards:
 * - Skips all ads immediately when AdFreeBillingManager.isAdFree(context) is true.
 * - Never shows an ad while auto-clicking is active.
 * - Pre-use interstitial before starting floating overlay (0 cooldown on 1st use, 30s thereafter).
 * - Post-use interstitial strictly after an auto-click session stops (45s cooldown).
 */
object AdManager {
    private const val COOLDOWN_MS = 45_000L
    private const val PRE_USE_COOLDOWN_MS = 30_000L
    private const val PRE_USE_WAIT_TIMEOUT_MS = 2_200L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val pendingLoadCallbacks = CopyOnWriteArrayList<(InterstitialAd?) -> Unit>()

    @Volatile
    private var interstitialAd: InterstitialAd? = null
    @Volatile
    private var isLoading = false
    @Volatile
    private var lastShownElapsedMs = 0L
    @Volatile
    private var retryCount = 0

    private fun isRobolectric(): Boolean {
        return Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
    }

    fun clearCachedAd() {
        interstitialAd = null
        notifyPendingLoadCallbacks(null)
    }

    fun preloadInterstitial(context: Context) {
        if (isRobolectric()) return
        val appCtx = context.applicationContext
        if (AdFreeBillingManager.isAdFree(appCtx)) {
            clearCachedAd()
            return
        }
        if (BuildConfig.ADMOB_INTERSTITIAL_ID.isBlank()) return

        mainHandler.post {
            if (AdFreeBillingManager.isAdFree(appCtx)) {
                clearCachedAd()
                return@post
            }
            val existing = interstitialAd
            if (existing != null) {
                notifyPendingLoadCallbacks(existing)
                return@post
            }
            if (isLoading) return@post
            isLoading = true

            try {
                val request = AdRequest.Builder().build()
                InterstitialAd.load(
                    appCtx,
                    BuildConfig.ADMOB_INTERSTITIAL_ID,
                    request,
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            isLoading = false
                            retryCount = 0
                            if (AdFreeBillingManager.isAdFree(appCtx)) {
                                interstitialAd = null
                                notifyPendingLoadCallbacks(null)
                                return
                            }
                            interstitialAd = ad
                            notifyPendingLoadCallbacks(ad)
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            isLoading = false
                            interstitialAd = null
                            notifyPendingLoadCallbacks(null)
                            if (retryCount < 3 && !AdFreeBillingManager.isAdFree(appCtx)) {
                                retryCount++
                                val delayMs = 15_000L * retryCount
                                mainHandler.postDelayed({ preloadInterstitial(appCtx) }, delayMs)
                            }
                        }
                    }
                )
            } catch (_: Throwable) {
                isLoading = false
                interstitialAd = null
                notifyPendingLoadCallbacks(null)
            }
        }
    }

    fun isReadyToShow(context: Context): Boolean {
        if (isRobolectric()) return false
        if (AdFreeBillingManager.isAdFree(context)) return false
        if (AutoClickAccessibilityService.isRunningNow) return false
        if (interstitialAd == null) return false
        val now = SystemClock.elapsedRealtime()
        if (lastShownElapsedMs != 0L && (now - lastShownElapsedMs) < COOLDOWN_MS) {
            return false
        }
        return true
    }

    /**
     * Unified Pre-Use interstitial shown cleanly BEFORE starting the floating auto-click overlay.
     * - 1st use (lastShownElapsedMs == 0L): 0 cooldown.
     * - Subsequent uses: respects PRE_USE_COOLDOWN_MS (30s).
     * - Never hangs: waits at most 2200ms if ad is still loading, and always invokes onProceed() once.
     */
    fun showBeforeAction(activity: Activity, onProceed: () -> Unit) {
        val proceeded = AtomicBoolean(false)
        val proceedOnce = {
            if (proceeded.compareAndSet(false, true)) {
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    onProceed()
                } else {
                    mainHandler.post { onProceed() }
                }
            }
        }

        if (isRobolectric() ||
            AdFreeBillingManager.isAdFree(activity) ||
            AutoClickAccessibilityService.isRunningNow ||
            activity.isFinishing ||
            activity.isDestroyed ||
            BuildConfig.ADMOB_INTERSTITIAL_ID.isBlank()
        ) {
            proceedOnce()
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (lastShownElapsedMs != 0L && (now - lastShownElapsedMs) < PRE_USE_COOLDOWN_MS) {
            preloadInterstitial(activity)
            proceedOnce()
            return
        }

        fun showAdAndProceed(ad: InterstitialAd) {
            if (AdFreeBillingManager.isAdFree(activity) ||
                AutoClickAccessibilityService.isRunningNow ||
                activity.isFinishing ||
                activity.isDestroyed
            ) {
                proceedOnce()
                return
            }
            interstitialAd = null
            lastShownElapsedMs = SystemClock.elapsedRealtime()

            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    preloadInterstitial(activity.applicationContext)
                    proceedOnce()
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    preloadInterstitial(activity.applicationContext)
                    proceedOnce()
                }
            }
            try {
                ad.show(activity)
            } catch (_: Throwable) {
                preloadInterstitial(activity.applicationContext)
                proceedOnce()
            }
        }

        val readyAd = interstitialAd
        if (readyAd != null) {
            showAdAndProceed(readyAd)
            return
        }

        var timeoutRunnable: Runnable? = null
        lateinit var loadCallback: (InterstitialAd?) -> Unit
        loadCallback = { loadedAd ->
            pendingLoadCallbacks.remove(loadCallback)
            timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
            if (proceeded.get()) {
                // Already timed out and proceeded; keep loadedAd cached for next time
            } else if (loadedAd != null && interstitialAd === loadedAd) {
                showAdAndProceed(loadedAd)
            } else {
                proceedOnce()
            }
        }
        timeoutRunnable = Runnable {
            pendingLoadCallbacks.remove(loadCallback)
            proceedOnce()
        }

        pendingLoadCallbacks.add(loadCallback)
        mainHandler.postDelayed(timeoutRunnable, PRE_USE_WAIT_TIMEOUT_MS)
        preloadInterstitial(activity)
    }

    /**
     * Safely launches InterstitialAdActivity after an auto-click session has stopped.
     */
    fun triggerAfterSessionUse(context: Context) {
        if (isRobolectric()) return
        if (AdFreeBillingManager.isAdFree(context)) return
        if (AutoClickAccessibilityService.isRunningNow) return
        if (!isReadyToShow(context)) {
            preloadInterstitial(context)
            return
        }
        try {
            val intent = Intent(context.applicationContext, InterstitialAdActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            context.applicationContext.startActivity(intent)
        } catch (_: Exception) {
            // Ignore if background activity launch is restricted on specific OEM ROMs
        }
    }

    fun showInActivity(activity: Activity, onFinished: () -> Unit) {
        val finished = AtomicBoolean(false)
        val finishOnce = {
            if (finished.compareAndSet(false, true)) {
                onFinished()
            }
        }

        if (isRobolectric() ||
            AdFreeBillingManager.isAdFree(activity) ||
            AutoClickAccessibilityService.isRunningNow ||
            activity.isFinishing ||
            activity.isDestroyed
        ) {
            finishOnce()
            return
        }
        val ad = interstitialAd
        if (ad == null) {
            preloadInterstitial(activity)
            finishOnce()
            return
        }

        interstitialAd = null
        lastShownElapsedMs = SystemClock.elapsedRealtime()

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                preloadInterstitial(activity.applicationContext)
                finishOnce()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                preloadInterstitial(activity.applicationContext)
                finishOnce()
            }
        }
        try {
            ad.show(activity)
        } catch (_: Throwable) {
            preloadInterstitial(activity.applicationContext)
            finishOnce()
        }
    }

    private fun notifyPendingLoadCallbacks(ad: InterstitialAd?) {
        if (pendingLoadCallbacks.isEmpty()) return
        val snapshot = pendingLoadCallbacks.toList()
        pendingLoadCallbacks.clear()
        for (cb in snapshot) {
            cb(ad)
        }
    }
}
