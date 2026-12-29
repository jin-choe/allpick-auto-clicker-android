package org.allpick.autoclicker

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.Insets
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = AllpickApp::class, qualifiers = "en-w360dp-h800dp-xhdpi")
class MainActivityRuntimeTest {

    @After
    fun tearDown() {
        val ctx = ApplicationProvider.getApplicationContext<AllpickApp>()
        AdFreeBillingManager.setAdFreeState(ctx, false)
        ShadowLooper.idleMainLooper()
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }

    @Test
    fun manifestContainsValidAdMobApplicationId() {
        val ctx = ApplicationProvider.getApplicationContext<AllpickApp>()
        val appInfo = ctx.packageManager.getApplicationInfo(
            ctx.packageName,
            PackageManager.GET_META_DATA
        )
        val appId = appInfo.metaData?.getString("com.google.android.gms.ads.APPLICATION_ID")
        assertNotNull("APPLICATION_ID metadata must not be null", appId)
        assertTrue(
            "APPLICATION_ID must start with ca-app-pub-, got: '$appId'",
            appId!!.startsWith("ca-app-pub-")
        )
        assertTrue(
            "BuildConfig.ADMOB_BANNER_ID must start with ca-app-pub-",
            BuildConfig.ADMOB_BANNER_ID.startsWith("ca-app-pub-")
        )
        assertTrue(
            "BuildConfig.ADMOB_INTERSTITIAL_ID must start with ca-app-pub-",
            BuildConfig.ADMOB_INTERSTITIAL_ID.startsWith("ca-app-pub-")
        )
    }

    @Test
    fun mainActivityLaunchesPerButtonControlsAndNoButtonClipsAtLargeFontScale() {
        RuntimeEnvironment.setFontScale(1.3f)
        val controller = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()
        val activity = controller.get()

        val btnLanguage = activity.findViewById<Button>(R.id.btnLanguage)
        val btnRemoveAds = activity.findViewById<Button>(R.id.btnRemoveAds)
        val btnOpenAppDetails = activity.findViewById<Button>(R.id.btnOpenAppDetails)
        val btnCount5 = activity.findViewById<Button>(R.id.btnCount5)
        val perButtonContainer = activity.findViewById<LinearLayout>(R.id.perButtonContainer)
        val btnSavePerButtons = activity.findViewById<Button>(R.id.btnSavePerButtons)
        val btnApplyAll = activity.findViewById<Button>(R.id.btnApplyAllTargets)
        val btnTest = activity.findViewById<Button>(R.id.btnTestTarget)

        assertNotNull(btnLanguage)
        assertNotNull(btnRemoveAds)
        assertNotNull(btnOpenAppDetails)
        assertNotNull(btnCount5)
        assertNotNull(perButtonContainer)
        assertNotNull(btnSavePerButtons)
        assertNotNull(btnApplyAll)
        assertNotNull(btnTest)
        assertTrue("Language button must show globe badge", btnLanguage.text.toString().startsWith("🌐"))
        assertEquals(activity.getString(R.string.btn_remove_ads), btnRemoveAds.text.toString())

        // Switch to 5 targets and verify 5 individual config rows appear
        btnCount5.performClick()
        assertEquals("Selecting 5 targets must render 5 individual config rows", 5, perButtonContainer.childCount)
        btnSavePerButtons.performClick()

        // Measure & layout at 360dp width (720px @ xhdpi) with 1.3x font scale
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val widthSpec = View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)
        val heightSpec = View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        root.measure(widthSpec, heightSpec)
        root.layout(0, 0, 720, 2400)

        val allButtons = mutableListOf<Button>()
        collectButtons(root, allButtons)
        assertTrue("Expected at least 12 buttons in MainActivity", allButtons.size >= 12)

        for (btn in allButtons) {
            assertEquals(
                "Button '${btn.text}' must use WRAP_CONTENT height to prevent vertical text clipping",
                ViewGroup.LayoutParams.WRAP_CONTENT,
                btn.layoutParams.height
            )
            val textLayout = btn.layout
            if (textLayout != null) {
                val neededHeight = textLayout.height + btn.totalPaddingTop + btn.totalPaddingBottom
                assertTrue(
                    "Button '${btn.text}' clipped vertically! measuredHeight=${btn.measuredHeight} < neededHeight=$neededHeight",
                    btn.measuredHeight >= neededHeight
                )
            }
        }

        // Verify prominent disclosure dialog opens cleanly without crashing
        activity.showAccessibilityProminentDisclosure()

        btnTest.performClick()
        btnTest.performClick()
        btnTest.performClick()
        assertEquals(activity.getString(R.string.test_target_label, 3), btnTest.text.toString())

        controller.pause().stop().destroy()
    }

    @Test
    fun allTenLocalesLoadDistinctResourcesAndLaunchMainActivityCleanly() {
        val seenButtonLabels = mutableSetOf<String>()
        val expectedShortLabels = mapOf(
            "en" to "🌐 EN",
            "ko" to "🌐 KO",
            "zh" to "🌐 中文",
            "ja" to "🌐 日本語",
            "hi" to "🌐 हिन्दी",
            "ru" to "🌐 RU",
            "es" to "🌐 ES",
            "pt" to "🌐 PT",
            "vi" to "🌐 VI",
            "th" to "🌐 ไทย"
        )

        assertEquals(10, LocaleHelper.SUPPORTED_LANGUAGES.size)
        assertEquals("pt", LocaleHelper.normalizeTag("pt-BR"))
        assertEquals("es", LocaleHelper.normalizeTag("es_MX"))
        assertEquals("zh", LocaleHelper.normalizeTag("zh-Hans-CN"))
        assertEquals("ru", LocaleHelper.normalizeTag("RU-ru"))
        assertEquals("vi", LocaleHelper.normalizeTag("vi-VN"))
        assertEquals("th", LocaleHelper.normalizeTag("th-TH"))
        assertEquals("en", LocaleHelper.normalizeTag("fr-FR"))
        assertEquals("en", LocaleHelper.normalizeTag(null))

        for (lang in LocaleHelper.SUPPORTED_LANGUAGES) {
            RuntimeEnvironment.setQualifiers("${lang.tag}-w360dp-h800dp-xhdpi")
            val controller = Robolectric.buildActivity(MainActivity::class.java)
                .create()
                .start()
                .resume()
                .visible()
            val activity = controller.get()

            val btnLanguage = activity.findViewById<Button>(R.id.btnLanguage)
            val btnOpenAccessibility = activity.findViewById<Button>(R.id.btnOpenAccessibility)
            assertEquals(expectedShortLabels[lang.tag], btnLanguage.text.toString())
            assertTrue(btnOpenAccessibility.text.isNotBlank())
            seenButtonLabels.add(btnOpenAccessibility.text.toString())

            // Verify multi-arg formatted strings resolve cleanly in every locale
            assertTrue(activity.getString(R.string.btn_toggle_overlay_open, 3).contains("3"))
            assertTrue(activity.getString(R.string.toast_applied_all_targets, 200L, 45L).contains("200"))
            assertTrue(
                activity.getString(
                    R.string.toast_target_saved,
                    1,
                    activity.getString(R.string.state_on),
                    5,
                    150L
                ).contains("150")
            )
            assertTrue(activity.getString(R.string.cross_promo_title).isNotBlank())
            assertTrue(activity.getString(R.string.btn_remove_ads).isNotBlank())
            assertTrue(activity.getString(R.string.adfree_dialog_title).isNotBlank())
            assertTrue(activity.getString(R.string.adfree_price_monthly_fallback).isNotBlank())
            assertTrue(activity.getString(R.string.adfree_price_yearly_fallback).isNotBlank())
            assertTrue(activity.getString(R.string.billing_not_ready).isNotBlank())
            assertTrue(activity.getString(R.string.btn_bug_report).isNotBlank())
            assertTrue(
                activity.getString(R.string.bug_report_no_email_app, AppFeedbackHelper.SUPPORT_EMAIL)
                    .contains(AppFeedbackHelper.SUPPORT_EMAIL)
            )

            controller.pause().stop().destroy()
        }

        assertEquals("All 10 locales must provide distinct translated UI strings", 10, seenButtonLabels.size)
    }

    @Test
    fun windowInsetsApplyWithoutCompoundingOnRepeatedDispatches() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()
        val activity = controller.get()

        val root = activity.findViewById<View>(R.id.rootContainer)
        assertNotNull(root)

        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(12, 48, 16, 84))
            .build()

        // First dispatch
        ViewCompat.dispatchApplyWindowInsets(root, insets)
        assertEquals(12, root.paddingLeft)
        assertEquals(48, root.paddingTop)
        assertEquals(16, root.paddingRight)
        assertEquals(84, root.paddingBottom)

        // Second dispatch must NOT compound padding
        ViewCompat.dispatchApplyWindowInsets(root, insets)
        assertEquals(12, root.paddingLeft)
        assertEquals(48, root.paddingTop)
        assertEquals(16, root.paddingRight)
        assertEquals(84, root.paddingBottom)

        // Also verify base padding preservation without compounding
        val paddedView = View(activity).apply { setPadding(10, 20, 30, 40) }
        SystemBarsHelper.applySystemBarPadding(paddedView)
        ViewCompat.dispatchApplyWindowInsets(paddedView, insets)
        ViewCompat.dispatchApplyWindowInsets(paddedView, insets)
        assertEquals(22, paddedView.paddingLeft)
        assertEquals(68, paddedView.paddingTop)
        assertEquals(46, paddedView.paddingRight)
        assertEquals(124, paddedView.paddingBottom)

        controller.pause().stop().destroy()
    }

    @Test
    fun clickPrefsPersistsPerButtonRepeatDelayHoldAndEnabledState() {
        val ctx = ApplicationProvider.getApplicationContext<AllpickApp>()
        val input = (1..7).map { i ->
            TargetPoint(
                id = i,
                x = 100 * i,
                y = 200 * i,
                delayMs = if (i == 1) 5L else 100L * i,
                holdMs = if (i == 1) 5L else 40L + i * 10L,
                repeatCount = if (i == 2) 99 else i,
                enabled = (i != 3)
            )
        }
        ClickPrefs.saveTargets(ctx, input)
        val loaded = ClickPrefs.loadTargets(ctx)

        assertEquals(ClickPrefs.MAX_TARGETS, loaded.size)
        assertEquals(ClickPrefs.MIN_INTERVAL_MS, loaded[0].delayMs)
        assertEquals(ClickPrefs.MIN_HOLD_MS, loaded[0].holdMs)
        assertEquals(ClickPrefs.MAX_REPEAT, loaded[1].repeatCount)
        assertFalse(loaded[2].enabled)
        assertEquals(400L, loaded[3].delayMs)
        assertEquals(5, loaded[4].repeatCount)
    }

    @Test
    fun adFreeBillingConstantsPersistenceAndUiStateWork() {
        assertEquals("allpick_ad_free", AdFreeBillingManager.PRODUCT_ID_AD_FREE)
        assertEquals("monthly", AdFreeBillingManager.BASE_PLAN_MONTHLY)
        assertEquals("yearly", AdFreeBillingManager.BASE_PLAN_YEARLY)

        val ctx = ApplicationProvider.getApplicationContext<AllpickApp>()
        assertFalse(AdFreeBillingManager.isAdFree(ctx))

        // Persist ad-free state and verify SharedPreferences + UI update
        AdFreeBillingManager.setAdFreeState(ctx, true)
        assertTrue(AdFreeBillingManager.isAdFree(ctx))
        val prefs = ctx.getSharedPreferences("allpick_billing_prefs", Context.MODE_PRIVATE)
        assertTrue(prefs.getBoolean("is_ad_free", false))

        val controller = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()
        val activity = controller.get()

        val btnRemoveAds = activity.findViewById<Button>(R.id.btnRemoveAds)
        val adBannerContainer = activity.findViewById<FrameLayout>(R.id.adBannerContainer)
        assertNotNull(btnRemoveAds)
        assertNotNull(adBannerContainer)
        assertEquals(activity.getString(R.string.btn_remove_ads_active), btnRemoveAds.text.toString())
        assertEquals(View.GONE, adBannerContainer.visibility)

        // Verify AdFreeDialog opens cleanly
        val dialog = AdFreeDialog.show(activity)
        assertNotNull("AdFreeDialog must show cleanly", dialog)
        dialog?.dismiss()

        // Verify pre-use ad hook immediately proceeds when ad-free / Robolectric
        var proceeded = false
        AdManager.showBeforeAction(activity) { proceeded = true }
        assertTrue("showBeforeAction must invoke onProceed immediately", proceeded)

        // Toggle back to free tier and verify banner & button state update via listener
        AdFreeBillingManager.setAdFreeState(ctx, false)
        ShadowLooper.idleMainLooper()
        assertFalse(AdFreeBillingManager.isAdFree(ctx))
        assertEquals(activity.getString(R.string.btn_remove_ads), btnRemoveAds.text.toString())
        assertEquals(View.VISIBLE, adBannerContainer.visibility)

        controller.pause().stop().destroy()
    }

    @Test
    fun targetBubbleViewDrawsAllFiveIndexesCleanly() {
        val ctx = ApplicationProvider.getApplicationContext<AllpickApp>()
        val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        for (i in 1..5) {
            val view = TargetBubbleView(ctx, i)
            view.layout(0, 0, 120, 120)
            view.isFiring = (i % 2 == 0)
            view.isPassThrough = (i == 5)
            view.draw(canvas)
        }
    }

    @Test
    fun appFeedbackHelper_consumesPendingSessionReviewAndBuildsMailIntent() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()
        val activity = controller.get()
        try {
            AppFeedbackHelper.resetForTest(activity)
            val tvBug = activity.findViewById<android.widget.TextView>(R.id.tvBugReportLink)
            assertNotNull(tvBug)
            assertEquals(View.VISIBLE, tvBug.visibility)

            val t0 = 1_700_000_000_000L
            assertFalse("Nothing pending initially", AppFeedbackHelper.consumePendingSuccessAndMaybePrompt(activity, t0))
            AppFeedbackHelper.markPendingSuccess(activity)
            assertFalse("1st completed session must not nag", AppFeedbackHelper.consumePendingSuccessAndMaybePrompt(activity, t0 + 1_000L))
            AppFeedbackHelper.markPendingSuccess(activity)
            assertTrue("2nd completed session should trigger review", AppFeedbackHelper.consumePendingSuccessAndMaybePrompt(activity, t0 + 2_000L))
            AppFeedbackHelper.markPendingSuccess(activity)
            assertFalse(
                "3rd session inside 30-day cooldown must stay quiet",
                AppFeedbackHelper.consumePendingSuccessAndMaybePrompt(activity, t0 + 5L * 24L * 60L * 60L * 1000L)
            )
            AppFeedbackHelper.markPendingSuccess(activity)
            assertTrue(
                "Session after 30-day cooldown should re-enable review",
                AppFeedbackHelper.consumePendingSuccessAndMaybePrompt(activity, t0 + AppFeedbackHelper.REVIEW_COOLDOWN_MS + 10_000L)
            )

            val intent = AppFeedbackHelper.buildBugReportIntent(activity)
            assertEquals(android.content.Intent.ACTION_SENDTO, intent.action)
            assertEquals("mailto:", intent.dataString)
            assertEquals(AppFeedbackHelper.SUPPORT_EMAIL, intent.getStringArrayExtra(android.content.Intent.EXTRA_EMAIL)?.first())
            assertTrue(intent.getStringExtra(android.content.Intent.EXTRA_SUBJECT).orEmpty().contains(BuildConfig.VERSION_NAME))
            assertTrue(intent.getStringExtra(android.content.Intent.EXTRA_TEXT).orEmpty().contains(activity.packageName))
        } finally {
            AppFeedbackHelper.resetForTest(activity)
            controller.pause().stop().destroy()
        }
    }

    private fun collectButtons(parent: ViewGroup, out: MutableList<Button>) {
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (child is Button) {
                out.add(child)
            } else if (child is ViewGroup) {
                collectButtons(child, out)
            }
        }
    }
}
