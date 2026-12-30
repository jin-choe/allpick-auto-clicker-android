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
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.Insets
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.Purchase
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
            assertTrue(activity.getString(R.string.adfree_price_monthly_fmt, "$4.99").contains("$4.99"))
            assertTrue(activity.getString(R.string.adfree_price_yearly_fallback).isNotBlank())
            assertTrue(activity.getString(R.string.adfree_price_yearly_fmt, "$29.99").contains("$29.99"))
            assertTrue(activity.getString(R.string.btn_manage_subscription).isNotBlank())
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

        // Verify IME bottom inset overrides system bar bottom inset so keyboard never overlaps bottom fields
        val imeInsets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(12, 48, 16, 84))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 320))
            .build()
        ViewCompat.dispatchApplyWindowInsets(root, imeInsets)
        assertEquals(320, root.paddingBottom)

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

    @Test
    fun billing8_endToEndPurchasePendingErrorsRevokeOfflinePriceFormatAndDialogFlow() {
        val ctx = ApplicationProvider.getApplicationContext<AllpickApp>()
        AdFreeBillingManager.resetForTest(ctx)

        val samplePromoJson = """
            {
              "apps": [
                {"packageId": "org.allpick.pdfconverter", "name": "PDF Converter", "subtitle": "Offline PDF", "badge": "PDF", "accent": "#EA580C", "live": true}
              ]
            }
        """.trimIndent()
        ctx.getSharedPreferences("allpick_cross_promo", Context.MODE_PRIVATE)
            .edit()
            .putString("catalog_json_v1", samplePromoJson)
            .commit()

        val controller = Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .start()
            .resume()
            .visible()
        try {
            val activity = controller.get()
            val banner = activity.findViewById<FrameLayout>(R.id.adBannerContainer)
            val crossPromo = activity.findViewById<LinearLayout>(R.id.crossPromoContainer)
            assertEquals(View.VISIBLE, banner.visibility)
            assertEquals(View.VISIBLE, crossPromo.visibility)

            // 1. Real Purchase JSON (purchaseState = 4 -> PENDING) must keep isAdFree false
            val pendingJson = """
                {
                  "orderId": "GPA.2222-2222-2222-00001",
                  "packageName": "${ctx.packageName}",
                  "productIds": ["${AdFreeBillingManager.PRODUCT_ID_AD_FREE}"],
                  "purchaseTime": 1700000000000,
                  "purchaseState": 4,
                  "purchaseToken": "tok_ac_pending",
                  "acknowledged": false
                }
            """.trimIndent()
            val pendingPurchase = Purchase(pendingJson, "sig_pending")
            assertEquals(Purchase.PurchaseState.PENDING, pendingPurchase.purchaseState)

            var pendingMsg: String? = null
            AdFreeBillingManager.handlePurchasesUpdatedForTest(
                ctx,
                BillingClient.BillingResponseCode.OK,
                listOf(pendingPurchase)
            ) { pendingMsg = it }
            assertFalse("PENDING purchase must keep isAdFree false", AdFreeBillingManager.isAdFree(ctx))
            assertEquals(ctx.getString(R.string.billing_purchase_pending), pendingMsg)
            assertEquals(View.VISIBLE, banner.visibility)

            // 2. ITEM_ALREADY_OWNED & ERROR deliver messages; USER_CANCELED stays silent
            var alreadyMsg: String? = null
            AdFreeBillingManager.handlePurchasesUpdatedForTest(
                ctx,
                BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED,
                null
            ) { alreadyMsg = it }
            assertEquals(ctx.getString(R.string.billing_already_subscribed), alreadyMsg)

            var errMsg: String? = null
            AdFreeBillingManager.handlePurchasesUpdatedForTest(
                ctx,
                BillingClient.BillingResponseCode.ERROR,
                null
            ) { errMsg = it }
            assertEquals(ctx.getString(R.string.billing_purchase_failed), errMsg)

            var cancelCalled = false
            AdFreeBillingManager.handlePurchasesUpdatedForTest(
                ctx,
                BillingClient.BillingResponseCode.USER_CANCELED,
                null
            ) { cancelCalled = true }
            assertFalse("USER_CANCELED must stay silent", cancelCalled)

            // 3. Offer selection prefers base plan (offerId == null) over promotional offer
            val selectedOffer = AdFreeBillingManager.selectOfferForBasePlanForTest(
                listOf(
                    AdFreeBillingManager.OfferCandidate("monthly", "trial_7d", "tok_trial"),
                    AdFreeBillingManager.OfferCandidate("monthly", null, "tok_base_monthly")
                ),
                AdFreeBillingManager.BASE_PLAN_MONTHLY
            )
            assertEquals("tok_base_monthly", selectedOffer?.offerToken)

            // 4. Open AdFreeDialog in unpaid state, verify live Play price formatting includes "/ month" & "/ year"
            val unpaidDialog = AdFreeDialog.show(activity)
            assertNotNull(unpaidDialog)
            assertTrue(unpaidDialog!!.isShowing)
            val unpaidDecor = unpaidDialog.window!!.decorView
            val cardMonthly = unpaidDecor.findViewWithTag<View>("card_monthly")
            val cardYearly = unpaidDecor.findViewWithTag<View>("card_yearly")
            val priceMonthly = unpaidDecor.findViewWithTag<TextView>("price_monthly")
            val priceYearly = unpaidDecor.findViewWithTag<TextView>("price_yearly")
            val manageBtnUnpaid = unpaidDecor.findViewWithTag<View>("btn_manage_subscription")
            assertTrue(cardMonthly.isEnabled)
            assertTrue(cardYearly.isEnabled)
            assertEquals(View.GONE, manageBtnUnpaid.visibility)

            AdFreeBillingManager.setCachedPricesForTest("$4.99", "$29.99")
            assertEquals("$4.99 / month", priceMonthly.text.toString())
            assertEquals("$29.99 / year", priceYearly.text.toString())

            // 5. Real Purchase JSON (purchaseState = 0 -> PURCHASED) unlocks Ad-Free, hides banner + cross-promo, dismisses dialog
            val purchasedJson = """
                {
                  "orderId": "GPA.2222-2222-2222-00002",
                  "packageName": "${ctx.packageName}",
                  "productIds": ["${AdFreeBillingManager.PRODUCT_ID_AD_FREE}"],
                  "purchaseTime": 1700000001000,
                  "purchaseState": 0,
                  "purchaseToken": "tok_ac_purchased",
                  "acknowledged": true
                }
            """.trimIndent()
            val purchased = Purchase(purchasedJson, "sig_purchased")
            assertEquals(Purchase.PurchaseState.PURCHASED, purchased.purchaseState)

            var successMsg: String? = null
            AdFreeBillingManager.handlePurchasesUpdatedForTest(
                ctx,
                BillingClient.BillingResponseCode.OK,
                listOf(purchased)
            ) { successMsg = it }
            assertTrue(AdFreeBillingManager.isAdFree(ctx))
            assertEquals(ctx.getString(R.string.billing_purchase_success), successMsg)
            assertEquals(View.GONE, banner.visibility)
            assertEquals(View.GONE, crossPromo.visibility)
            assertFalse("Dialog must auto-dismiss on mid-session purchase", unpaidDialog.isShowing)

            // Pre-use and post-session interstitial callbacks execute immediately when Ad-Free
            var preRan = false
            var postRan = false
            AdManager.showBeforeAction(activity) { preRan = true }
            AdManager.triggerAfterSessionUse(activity)
            AdManager.showPendingPostSessionIfInApp(activity) { postRan = true }
            assertTrue(preRan)
            assertTrue(postRan)

            // PENDING while already subscribed must NOT revoke existing true state
            AdFreeBillingManager.handlePurchasesUpdatedForTest(
                ctx,
                BillingClient.BillingResponseCode.OK,
                listOf(pendingPurchase)
            )
            assertTrue(AdFreeBillingManager.isAdFree(ctx))

            // 6. Subscribed AdFreeDialog disables cards and shows Manage Subscription button
            val subDialog = AdFreeDialog.show(activity)
            assertNotNull(subDialog)
            val subDecor = subDialog!!.window!!.decorView
            val subMonthly = subDecor.findViewWithTag<View>("card_monthly")
            val subYearly = subDecor.findViewWithTag<View>("card_yearly")
            val subActiveBadge = subDecor.findViewWithTag<View>("active_badge")
            val subManageBtn = subDecor.findViewWithTag<View>("btn_manage_subscription")
            assertFalse(subMonthly.isEnabled)
            assertFalse(subYearly.isEnabled)
            assertEquals(View.VISIBLE, subActiveBadge.visibility)
            assertEquals(View.VISIBLE, subManageBtn.visibility)

            // 7. SERVICE_UNAVAILABLE preserves cached true state (offline safe)
            AdFreeBillingManager.applyQueriedPurchasesForTest(
                ctx,
                BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
                emptyList()
            )
            assertTrue(AdFreeBillingManager.isAdFree(ctx))
            assertEquals(View.GONE, banner.visibility)

            // 8. OK with empty list revokes true -> false, restores banner, and re-enables cards in open dialog (expired-sub bug fix)
            AdFreeBillingManager.applyQueriedPurchasesForTest(
                ctx,
                BillingClient.BillingResponseCode.OK,
                emptyList()
            )
            assertFalse(AdFreeBillingManager.isAdFree(ctx))
            assertEquals(View.VISIBLE, banner.visibility)
            assertTrue("Expired sub while dialog open must re-enable card clicks", subMonthly.isEnabled && subMonthly.isClickable)
            assertTrue("Monthly card must retain click listener even when initially subscribed", subMonthly.hasOnClickListeners())
            assertEquals(View.GONE, subManageBtn.visibility)
            subDialog.dismiss()
        } finally {
            AdFreeBillingManager.resetForTest(ctx)
            ctx.getSharedPreferences("allpick_cross_promo", Context.MODE_PRIVATE).edit().clear().commit()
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
