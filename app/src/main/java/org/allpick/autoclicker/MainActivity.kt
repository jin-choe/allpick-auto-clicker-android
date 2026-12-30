package org.allpick.autoclicker

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView

class MainActivity : AppCompatActivity() {

    companion object {
        const val PRIVACY_POLICY_URL = "https://allpick.org/allpick-auto-clicker-privacy-policy/"
        const val WEBSITE_URL = "https://tools.allpick.org/auto-clicker/"
    }

    private data class PerButtonRow(
        val index: Int,
        val chkEnabled: CheckBox,
        val edtRepeat: EditText,
        val edtDelay: EditText,
        val edtHold: EditText
    )

    private lateinit var rootContainer: LinearLayout
    private lateinit var btnLanguage: Button
    private lateinit var btnRemoveAds: Button
    private lateinit var tvPermissionStatus: TextView
    private lateinit var btnOpenAccessibility: Button
    private lateinit var layoutRestrictedGuide: LinearLayout
    private lateinit var btnOpenAppDetails: Button
    private lateinit var btnOverlayCompat: Button
    private lateinit var btnToggleOverlay: Button
    private lateinit var countButtons: List<Button>
    private lateinit var perButtonContainer: LinearLayout
    private lateinit var btnSavePerButtons: Button

    private lateinit var edtIntervalMs: EditText
    private lateinit var edtHoldMs: EditText
    private lateinit var edtJitterMs: EditText
    private lateinit var edtJitterPx: EditText
    private lateinit var chkInfinite: CheckBox
    private lateinit var edtMaxCycles: EditText
    private lateinit var btnSaveSettings: Button
    private lateinit var btnApplyAllTargets: Button
    private lateinit var btnTestTarget: Button
    private lateinit var tvWebsiteLink: TextView
    private lateinit var tvPrivacyLink: TextView
    private lateinit var crossPromoContainer: LinearLayout
    private lateinit var adBannerContainer: FrameLayout

    private val perButtonRows = mutableListOf<PerButtonRow>()
    private var bannerAdView: AdView? = null
    private var selectedTargetCount = 1
    private var testClickCount = 0
    private var isWaitingForOverlayAd = false

    private val billingStateListener: (Boolean) -> Unit = { _ ->
        if (!isFinishing && !isDestroyed) {
            refreshAdFreeUi()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemBarsHelper.enableEdgeToEdge(
            activity = this,
            lightStatusBars = false,
            lightNavigationBars = false
        )
        setContentView(R.layout.activity_main)

        rootContainer = findViewById(R.id.rootContainer)
        btnLanguage = findViewById(R.id.btnLanguage)
        btnRemoveAds = findViewById(R.id.btnRemoveAds)
        tvPermissionStatus = findViewById(R.id.tvPermissionStatus)
        btnOpenAccessibility = findViewById(R.id.btnOpenAccessibility)
        layoutRestrictedGuide = findViewById(R.id.layoutRestrictedGuide)
        btnOpenAppDetails = findViewById(R.id.btnOpenAppDetails)
        btnOverlayCompat = findViewById(R.id.btnOverlayCompat)
        btnToggleOverlay = findViewById(R.id.btnToggleOverlay)
        countButtons = listOf(
            findViewById(R.id.btnCount1),
            findViewById(R.id.btnCount2),
            findViewById(R.id.btnCount3),
            findViewById(R.id.btnCount4),
            findViewById(R.id.btnCount5)
        )
        perButtonContainer = findViewById(R.id.perButtonContainer)
        btnSavePerButtons = findViewById(R.id.btnSavePerButtons)

        edtIntervalMs = findViewById(R.id.edtIntervalMs)
        edtHoldMs = findViewById(R.id.edtHoldMs)
        edtJitterMs = findViewById(R.id.edtJitterMs)
        edtJitterPx = findViewById(R.id.edtJitterPx)
        chkInfinite = findViewById(R.id.chkInfinite)
        edtMaxCycles = findViewById(R.id.edtMaxCycles)
        btnSaveSettings = findViewById(R.id.btnSaveSettings)
        btnApplyAllTargets = findViewById(R.id.btnApplyAllTargets)
        btnTestTarget = findViewById(R.id.btnTestTarget)
        tvWebsiteLink = findViewById(R.id.tvWebsiteLink)
        tvPrivacyLink = findViewById(R.id.tvPrivacyLink)
        crossPromoContainer = findViewById(R.id.crossPromoContainer)
        adBannerContainer = findViewById(R.id.adBannerContainer)

        SystemBarsHelper.applySystemBarPadding(rootContainer)
        updateLanguageButtonLabel()
        loadInitialState()
        bindListeners()
        AdFreeBillingManager.init(this)
        AdFreeBillingManager.addListener(billingStateListener)
        refreshAdFreeUi()
        AdManager.preloadInterstitial(this)
    }

    override fun onResume() {
        super.onResume()
        AdFreeBillingManager.refreshPurchases(this)
        refreshAdFreeUi()
        if (!AdFreeBillingManager.isAdFree(this)) {
            bannerAdView?.resume()
        }
        updateLanguageButtonLabel()
        AutoClickAccessibilityService.stateListener = {
            refreshUiState()
            rebuildPerButtonRows()
        }
        refreshUiState()
        rebuildPerButtonRows()
        AdManager.showPendingPostSessionIfInApp(this) {
            AppFeedbackHelper.consumePendingSuccessAndMaybePrompt(this)
        }
    }

    override fun onPause() {
        bannerAdView?.pause()
        AutoClickAccessibilityService.stateListener = null
        super.onPause()
    }

    override fun onDestroy() {
        AdFreeBillingManager.removeListener(billingStateListener)
        bannerAdView?.destroy()
        bannerAdView = null
        super.onDestroy()
    }

    private fun updateLanguageButtonLabel() {
        btnLanguage.text = LocaleHelper.buttonLabel(this)
    }

    private fun loadInitialState() {
        val settings = ClickPrefs.loadSettings(this)
        edtIntervalMs.setText(settings.defaultIntervalMs.toString())
        edtHoldMs.setText(settings.defaultHoldMs.toString())
        edtJitterMs.setText(settings.jitterMs.toString())
        edtJitterPx.setText(settings.jitterPx.toString())
        chkInfinite.isChecked = settings.infiniteLoop
        edtMaxCycles.setText(settings.maxCycles.toString())
        edtMaxCycles.isEnabled = !settings.infiniteLoop

        val savedTargets = ClickPrefs.loadTargets(this)
        selectedTargetCount = if (savedTargets.isNotEmpty()) {
            savedTargets.size.coerceIn(1, ClickPrefs.MAX_TARGETS)
        } else {
            1
        }
        ClickPrefs.ensureTargetCount(this, selectedTargetCount)
        updateCountButtonsUi()
        rebuildPerButtonRows()
    }

    private fun bindListeners() {
        btnLanguage.setOnClickListener {
            LocaleHelper.showLanguagePicker(this)
        }

        btnRemoveAds.setOnClickListener {
            AdFreeDialog.show(this)
        }

        btnOpenAccessibility.setOnClickListener {
            if (isAccessibilityServiceActive()) {
                openAccessibilitySettingsSafe()
            } else {
                showAccessibilityProminentDisclosure()
            }
        }

        btnOpenAppDetails.setOnClickListener {
            try {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null)
                )
                startActivity(intent)
                Toast.makeText(
                    this,
                    getString(R.string.toast_app_details_hint),
                    Toast.LENGTH_LONG
                ).show()
            } catch (_: Exception) {
                Toast.makeText(
                    this,
                    getString(R.string.toast_app_details_fallback),
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        btnOverlayCompat.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                try {
                    startActivity(intent)
                    Toast.makeText(
                        this,
                        getString(R.string.toast_overlay_compat_hint),
                        Toast.LENGTH_LONG
                    ).show()
                } catch (_: Exception) {
                    Toast.makeText(
                        this,
                        getString(R.string.toast_overlay_compat_fallback),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        countButtons.forEachIndexed { idx, btn ->
            btn.setOnClickListener {
                savePerButtonRows(silent = true)
                selectedTargetCount = idx + 1
                ClickPrefs.ensureTargetCount(this, selectedTargetCount)
                updateCountButtonsUi()
                rebuildPerButtonRows()
                if (AutoClickAccessibilityService.isOverlayVisibleNow) {
                    sendServiceAction(AutoClickAccessibilityService.ACTION_SHOW_OVERLAY, selectedTargetCount)
                } else {
                    refreshUiState()
                }
            }
        }

        btnSavePerButtons.setOnClickListener {
            savePerButtonRows(silent = false)
        }

        btnToggleOverlay.setOnClickListener {
            if (isWaitingForOverlayAd) return@setOnClickListener
            if (!isAccessibilityServiceActive()) {
                showAccessibilityProminentDisclosure()
                return@setOnClickListener
            }
            saveCurrentSettings(silent = true, overwriteAllTargets = false)
            savePerButtonRows(silent = true)
            if (AutoClickAccessibilityService.isOverlayVisibleNow) {
                sendServiceAction(AutoClickAccessibilityService.ACTION_HIDE_OVERLAY)
            } else if (AutoClickAccessibilityService.instance == null) {
                sendServiceAction(AutoClickAccessibilityService.ACTION_SHOW_OVERLAY, selectedTargetCount)
            } else {
                isWaitingForOverlayAd = true
                btnToggleOverlay.isEnabled = false
                AdManager.showBeforeAction(this) {
                    isWaitingForOverlayAd = false
                    btnToggleOverlay.isEnabled = true
                    if (!isFinishing && !isDestroyed) {
                        sendServiceAction(AutoClickAccessibilityService.ACTION_SHOW_OVERLAY, selectedTargetCount)
                    }
                }
            }
        }

        chkInfinite.setOnCheckedChangeListener { _, isChecked ->
            edtMaxCycles.isEnabled = !isChecked
        }

        btnSaveSettings.setOnClickListener {
            saveCurrentSettings(silent = false, overwriteAllTargets = false)
        }

        btnApplyAllTargets.setOnClickListener {
            saveCurrentSettings(silent = false, overwriteAllTargets = true)
        }

        btnTestTarget.setOnClickListener {
            testClickCount++
            btnTestTarget.text = getString(R.string.test_target_label, testClickCount)
        }
        btnTestTarget.setOnLongClickListener {
            testClickCount = 0
            btnTestTarget.text = getString(R.string.test_target_label, 0)
            true
        }

        tvWebsiteLink.setOnClickListener { openUrlSafe(WEBSITE_URL) }
        findViewById<TextView>(R.id.tvBugReportLink).setOnClickListener {
            AppFeedbackHelper.openBugReportEmail(this)
        }
        tvPrivacyLink.setOnClickListener { openUrlSafe(PRIVACY_POLICY_URL) }
    }

    /**
     * Google Play Policy Prominent Disclosure Dialog required BEFORE routing users
     * to Android AccessibilityService settings.
     */
    fun showAccessibilityProminentDisclosure() {
        AlertDialog.Builder(this)
            .setTitle(R.string.disclosure_title)
            .setMessage(R.string.disclosure_message)
            .setPositiveButton(R.string.disclosure_agree) { _, _ ->
                openAccessibilitySettingsSafe()
            }
            .setNeutralButton(R.string.disclosure_privacy) { _, _ ->
                openUrlSafe(PRIVACY_POLICY_URL)
            }
            .setNegativeButton(R.string.disclosure_decline, null)
            .show()
    }

    private fun openAccessibilitySettingsSafe() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: Exception) {
            Toast.makeText(
                this,
                getString(R.string.toast_accessibility_settings_fallback),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun openUrlSafe(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
        }
    }

    private fun rebuildPerButtonRows() {
        val targets = ClickPrefs.ensureTargetCount(this, selectedTargetCount)
        perButtonContainer.removeAllViews()
        perButtonRows.clear()

        for (i in 0 until selectedTargetCount) {
            val pt = targets[i]
            val accent = TargetBubbleView.colorForIndex(pt.id)

            val rowCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_input)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (i > 0) topMargin = dp(6)
                }
            }

            // Top line: colored number badge + ON/OFF checkbox
            val topLine = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val badge = TextView(this).apply {
                text = pt.id.toString()
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(accent)
                }
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                    marginEnd = dp(8)
                }
            }

            val chkEnabled = CheckBox(this).apply {
                text = getString(R.string.per_button_enable_label, pt.id)
                isChecked = pt.enabled
                setTextColor(Color.parseColor("#0F172A"))
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
            }

            topLine.addView(badge)
            topLine.addView(chkEnabled)
            rowCard.addView(topLine)

            // Bottom line: 3 compact numeric fields (Repeat, Delay ms, Hold ms)
            val fieldsLine = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(4)
                }
            }

            val (colRepeat, edtRepeat) = makeLabeledNumberInput(
                getString(R.string.input_label_repeat),
                pt.repeatCount.toString(),
                dp(6)
            )
            val (colDelay, edtDelay) = makeLabeledNumberInput(
                getString(R.string.input_label_delay),
                pt.delayMs.toString(),
                dp(6)
            )
            val (colHold, edtHold) = makeLabeledNumberInput(
                getString(R.string.input_label_hold),
                pt.holdMs.toString(),
                0
            )

            fieldsLine.addView(colRepeat)
            fieldsLine.addView(colDelay)
            fieldsLine.addView(colHold)
            rowCard.addView(fieldsLine)

            perButtonContainer.addView(rowCard)
            perButtonRows.add(PerButtonRow(i, chkEnabled, edtRepeat, edtDelay, edtHold))
        }
    }

    private fun makeLabeledNumberInput(label: String, initialValue: String, marginEndPx: Int): Pair<LinearLayout, EditText> {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = marginEndPx
            }
        }
        val tv = TextView(this).apply {
            text = label
            textSize = 11f
            setTextColor(Color.parseColor("#64748B"))
        }
        val edt = EditText(this).apply {
            setText(initialValue)
            inputType = InputType.TYPE_CLASS_NUMBER
            textSize = 13f
            setTextColor(Color.parseColor("#0F172A"))
            setBackgroundColor(Color.WHITE)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(2)
            }
        }
        col.addView(tv)
        col.addView(edt)
        return Pair(col, edt)
    }

    private fun savePerButtonRows(silent: Boolean) {
        if (perButtonRows.isEmpty()) return
        val targets = ClickPrefs.ensureTargetCount(this, selectedTargetCount)
        for (row in perButtonRows) {
            if (row.index >= targets.size) continue
            val t = targets[row.index]
            t.enabled = row.chkEnabled.isChecked
            t.repeatCount = (row.edtRepeat.text.toString().toIntOrNull() ?: t.repeatCount)
                .coerceIn(ClickPrefs.MIN_REPEAT, ClickPrefs.MAX_REPEAT)
            t.delayMs = (row.edtDelay.text.toString().toLongOrNull() ?: t.delayMs)
                .coerceIn(ClickPrefs.MIN_INTERVAL_MS, 600_000L)
            t.holdMs = (row.edtHold.text.toString().toLongOrNull() ?: t.holdMs)
                .coerceIn(ClickPrefs.MIN_HOLD_MS, 2_000L)

            row.edtRepeat.setText(t.repeatCount.toString())
            row.edtDelay.setText(t.delayMs.toString())
            row.edtHold.setText(t.holdMs.toString())
        }
        ClickPrefs.saveTargets(this, targets)
        AutoClickAccessibilityService.instance?.syncTargetsFromPrefs()

        if (!silent) {
            Toast.makeText(
                this,
                getString(R.string.toast_per_buttons_saved, selectedTargetCount),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun saveCurrentSettings(silent: Boolean, overwriteAllTargets: Boolean) {
        val interval = (edtIntervalMs.text.toString().toLongOrNull() ?: 200L)
            .coerceIn(ClickPrefs.MIN_INTERVAL_MS, 600_000L)
        val hold = (edtHoldMs.text.toString().toLongOrNull() ?: 45L)
            .coerceIn(ClickPrefs.MIN_HOLD_MS, 2_000L)
        val jitterMs = (edtJitterMs.text.toString().toLongOrNull() ?: 15L)
            .coerceIn(0L, 500L)
        val jitterPx = (edtJitterPx.text.toString().toIntOrNull() ?: 3)
            .coerceIn(0, 20)
        val infinite = chkInfinite.isChecked
        val maxCycles = (edtMaxCycles.text.toString().toIntOrNull() ?: 100)
            .coerceIn(1, 100_000)

        edtIntervalMs.setText(interval.toString())
        edtHoldMs.setText(hold.toString())
        edtJitterMs.setText(jitterMs.toString())
        edtJitterPx.setText(jitterPx.toString())
        edtMaxCycles.setText(maxCycles.toString())

        val settings = ClickerSettings(
            defaultIntervalMs = interval,
            defaultHoldMs = hold,
            jitterMs = jitterMs,
            jitterPx = jitterPx,
            infiniteLoop = infinite,
            maxCycles = maxCycles
        )
        ClickPrefs.saveSettings(this, settings)

        if (overwriteAllTargets) {
            val existing = ClickPrefs.ensureTargetCount(this, selectedTargetCount)
            existing.forEach {
                it.delayMs = interval
                it.holdMs = hold
            }
            ClickPrefs.saveTargets(this, existing)
            AutoClickAccessibilityService.instance?.syncTargetsFromPrefs()
            rebuildPerButtonRows()
        }

        if (!silent) {
            val msg = if (overwriteAllTargets) {
                getString(R.string.toast_applied_all_targets, interval, hold)
            } else {
                getString(R.string.toast_default_settings_saved)
            }
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateCountButtonsUi() {
        countButtons.forEachIndexed { idx, btn ->
            val selected = (idx + 1) == selectedTargetCount
            if (selected) {
                btn.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2563EB"))
                btn.setTextColor(Color.WHITE)
            } else {
                btn.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#E2E8F0"))
                btn.setTextColor(Color.parseColor("#334155"))
            }
        }
    }

    private fun refreshUiState() {
        val active = isAccessibilityServiceActive()
        if (active) {
            tvPermissionStatus.text = getString(R.string.status_permission_active)
            tvPermissionStatus.setTextColor(Color.parseColor("#059669"))
            btnOpenAccessibility.text = getString(R.string.btn_check_accessibility)
            btnOpenAccessibility.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#475569"))
            layoutRestrictedGuide.visibility = View.GONE
        } else {
            tvPermissionStatus.text = getString(R.string.status_permission_needed)
            tvPermissionStatus.setTextColor(Color.parseColor("#E11D48"))
            btnOpenAccessibility.text = getString(R.string.btn_open_accessibility)
            btnOpenAccessibility.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#D97706"))
            layoutRestrictedGuide.visibility = View.VISIBLE
        }

        val overlayCompatOn = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
        if (overlayCompatOn) {
            btnOverlayCompat.text = getString(R.string.btn_overlay_compat_on)
            btnOverlayCompat.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#059669"))
        } else {
            btnOverlayCompat.text = getString(R.string.btn_overlay_compat_off)
            btnOverlayCompat.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#475569"))
        }

        if (AutoClickAccessibilityService.isOverlayVisibleNow) {
            btnToggleOverlay.text = getString(R.string.btn_toggle_overlay_close)
            btnToggleOverlay.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#E11D48"))
        } else {
            btnToggleOverlay.text = getString(R.string.btn_toggle_overlay_open, selectedTargetCount)
            btnToggleOverlay.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#2563EB"))
        }
    }

    private fun isAccessibilityServiceActive(): Boolean {
        if (AutoClickAccessibilityService.instance != null) return true
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.contains("${packageName}/${AutoClickAccessibilityService::class.java.name}") ||
            enabledServices.contains("${packageName}/.AutoClickAccessibilityService")
    }

    private fun sendServiceAction(action: String, initialCount: Int = -1) {
        val svc = AutoClickAccessibilityService.instance
        if (svc != null) {
            if (action == AutoClickAccessibilityService.ACTION_SHOW_OVERLAY) {
                svc.showOverlay(initialCount)
            } else if (action == AutoClickAccessibilityService.ACTION_HIDE_OVERLAY) {
                svc.hideOverlay(triggerAdIfUsed = true)
            }
            return
        }
        Toast.makeText(
            this,
            getString(R.string.toast_service_not_connected),
            Toast.LENGTH_LONG
        ).show()
        openAccessibilitySettingsSafe()
    }

    private fun refreshAdFreeUi() {
        val isAdFree = AdFreeBillingManager.isAdFree(this)
        if (isAdFree) {
            btnRemoveAds.text = getString(R.string.btn_remove_ads_active)
            btnRemoveAds.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#065F46"))
            btnRemoveAds.setTextColor(Color.parseColor("#D1FAE5"))
            bannerAdView?.destroy()
            bannerAdView = null
            adBannerContainer.removeAllViews()
            adBannerContainer.visibility = View.GONE
            crossPromoContainer.removeAllViews()
            crossPromoContainer.visibility = View.GONE
            AdManager.clearCachedAd()
        } else {
            btnRemoveAds.text = getString(R.string.btn_remove_ads)
            btnRemoveAds.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1E293B"))
            btnRemoveAds.setTextColor(Color.parseColor("#FDE68A"))
            adBannerContainer.visibility = View.VISIBLE
            if (bannerAdView == null) {
                setupBannerAd()
            }
            if (crossPromoContainer.childCount == 0) {
                AllpickCrossPromo.attach(this, crossPromoContainer)
            }
        }
        ViewCompat.requestApplyInsets(window.decorView)
    }

    private fun setupBannerAd() {
        if (AdFreeBillingManager.isAdFree(this)) {
            adBannerContainer.visibility = View.GONE
            return
        }
        if (BuildConfig.ADMOB_BANNER_ID.isBlank()) return
        if (bannerAdView != null) return
        try {
            val adView = AdView(this).apply {
                adUnitId = BuildConfig.ADMOB_BANNER_ID
                setAdSize(AdSize.BANNER)
            }
            val lp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL
            )
            adBannerContainer.removeAllViews()
            adBannerContainer.addView(adView, lp)
            adView.loadAd(AdRequest.Builder().build())
            bannerAdView = adView
        } catch (_: Throwable) {
            // Keep UI usable even if AdMob/WebView fails on a restricted device
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()
}
