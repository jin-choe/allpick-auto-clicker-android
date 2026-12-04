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
import androidx.core.view.WindowInsetsCompat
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
    private lateinit var adBannerContainer: FrameLayout

    private val perButtonRows = mutableListOf<PerButtonRow>()
    private var bannerAdView: AdView? = null
    private var selectedTargetCount = 1
    private var testClickCount = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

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
        adBannerContainer = findViewById(R.id.adBannerContainer)

        applySystemBarInsets()
        loadInitialState()
        bindListeners()
        setupBannerAd()
        AdManager.preloadInterstitial(this)
        AllpickCrossPromo.attach(this, findViewById(R.id.crossPromoContainer))
    }

    private fun applySystemBarInsets() {
        val header = findViewById<LinearLayout>(R.id.headerContainer)
        val headerBaseTop = header.paddingTop
        val bannerBaseBottom = adBannerContainer.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(window.decorView.rootView) { _, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            header.setPadding(
                header.paddingLeft,
                headerBaseTop + sysBars.top,
                header.paddingRight,
                header.paddingBottom
            )
            adBannerContainer.setPadding(
                adBannerContainer.paddingLeft,
                adBannerContainer.paddingTop,
                adBannerContainer.paddingRight,
                bannerBaseBottom + sysBars.bottom
            )
            insets
        }
    }

    override fun onResume() {
        super.onResume()
        bannerAdView?.resume()
        AutoClickAccessibilityService.stateListener = {
            refreshUiState()
            rebuildPerButtonRows()
        }
        refreshUiState()
        rebuildPerButtonRows()
    }

    override fun onPause() {
        bannerAdView?.pause()
        AutoClickAccessibilityService.stateListener = null
        super.onPause()
    }

    override fun onDestroy() {
        bannerAdView?.destroy()
        bannerAdView = null
        super.onDestroy()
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
                    "우측 상단 ⋮ (점 3개) → [제한된 설정 허용]을 누른 뒤 접근성을 켜주세요.",
                    Toast.LENGTH_LONG
                ).show()
            } catch (_: Exception) {
                Toast.makeText(
                    this,
                    "설정 → 애플리케이션 → Allpick 오토 클릭커 → 우측 상단 ⋮ → 제한된 설정 허용",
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
                        "Allpick 오토 클릭커 허용 후 플로팅 바를 다시 켜면 화면 녹화에 정상 표시됩니다.",
                        Toast.LENGTH_LONG
                    ).show()
                } catch (_: Exception) {
                    Toast.makeText(
                        this,
                        "설정 → 앱 → 다른 앱 위에 표시 → Allpick 오토 클릭커 허용",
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
                }
            }
        }

        btnSavePerButtons.setOnClickListener {
            savePerButtonRows(silent = false)
        }

        btnToggleOverlay.setOnClickListener {
            if (!isAccessibilityServiceActive()) {
                showAccessibilityProminentDisclosure()
                return@setOnClickListener
            }
            saveCurrentSettings(silent = true, overwriteAllTargets = false)
            savePerButtonRows(silent = true)
            if (AutoClickAccessibilityService.isOverlayVisibleNow) {
                sendServiceAction(AutoClickAccessibilityService.ACTION_HIDE_OVERLAY)
            } else {
                sendServiceAction(AutoClickAccessibilityService.ACTION_SHOW_OVERLAY, selectedTargetCount)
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
            btnTestTarget.text = "여기에 타겟을 올려 테스트\n누적 ${testClickCount}회 (길게 누르면 초기화)"
        }
        btnTestTarget.setOnLongClickListener {
            testClickCount = 0
            btnTestTarget.text = "여기에 타겟을 올려 테스트\n누적 0회 (길게 누르면 초기화)"
            true
        }

        tvWebsiteLink.setOnClickListener { openUrlSafe(WEBSITE_URL) }
        tvPrivacyLink.setOnClickListener { openUrlSafe(PRIVACY_POLICY_URL) }
    }

    /**
     * Google Play Policy Prominent Disclosure Dialog required BEFORE routing users
     * to Android AccessibilityService settings.
     */
    fun showAccessibilityProminentDisclosure() {
        val message = """
            Allpick 오토 클릭커는 사용자가 직접 화면에 배치한 최대 5개 위치(①~⑤)에 자동 터치 제스처를 수행하고, 화면 위 플로팅 제어 바를 표시하기 위해 Android 접근성 서비스(AccessibilityService API)를 사용합니다.

            • 화면 텍스트, 비밀번호, 금융 정보, 개인정보를 절대 읽거나 저장·수집·외부 전송하지 않습니다.
            • 사용자가 시작(▶) 버튼을 눌렀을 때만 지정된 위치를 클릭하며, 언제든 접근성 설정에서 권한을 해제할 수 있습니다.

            위 내용에 동의하고 접근성 권한 설정 화면으로 이동하시겠습니까?
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("접근성 서비스(AccessibilityService) 권한 안내 및 동의")
            .setMessage(message)
            .setPositiveButton("동의하고 설정 열기") { _, _ ->
                openAccessibilitySettingsSafe()
            }
            .setNeutralButton("개인정보처리방침") { _, _ ->
                openUrlSafe(PRIVACY_POLICY_URL)
            }
            .setNegativeButton("거부", null)
            .show()
    }

    private fun openAccessibilitySettingsSafe() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: Exception) {
            Toast.makeText(this, "설정 → 접근성 메뉴에서 Allpick 오토 클릭커를 켜주세요.", Toast.LENGTH_LONG).show()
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
                text = "오토 버튼 #${pt.id} 사용"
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

            val (colRepeat, edtRepeat) = makeLabeledNumberInput("연타(회)", pt.repeatCount.toString(), dp(6))
            val (colDelay, edtDelay) = makeLabeledNumberInput("대기(ms)", pt.delayMs.toString(), dp(6))
            val (colHold, edtHold) = makeLabeledNumberInput("유지(ms)", pt.holdMs.toString(), 0)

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
            Toast.makeText(this, "버튼 ${selectedTargetCount}개의 개별 설정이 저장되었습니다.", Toast.LENGTH_SHORT).show()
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
                "모든 버튼에 일괄 적용됨 (간격 ${interval}ms / 유지 ${hold}ms)"
            } else {
                "기본 설정 저장됨 (기존 버튼별 개별 설정 유지)"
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
            tvPermissionStatus.text = "● 활성화됨"
            tvPermissionStatus.setTextColor(Color.parseColor("#059669"))
            btnOpenAccessibility.text = "접근성 설정 다시 확인"
            btnOpenAccessibility.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#475569"))
            layoutRestrictedGuide.visibility = View.GONE
        } else {
            tvPermissionStatus.text = "● 권한 필요"
            tvPermissionStatus.setTextColor(Color.parseColor("#E11D48"))
            btnOpenAccessibility.text = "접근성 권한 설정 열기"
            btnOpenAccessibility.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#D97706"))
            layoutRestrictedGuide.visibility = View.VISIBLE
        }

        val overlayCompatOn = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
        if (overlayCompatOn) {
            btnOverlayCompat.text = "✓ 화면 녹화 오버레이 호환 켜짐 (녹화 시 ①~⑤ 표시)"
            btnOverlayCompat.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#059669"))
        } else {
            btnOverlayCompat.text = "화면 녹화 시 버튼 표시 켜기 (다른 앱 위에 표시 · 선택)"
            btnOverlayCompat.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#475569"))
        }

        if (AutoClickAccessibilityService.isOverlayVisibleNow) {
            btnToggleOverlay.text = "■ 플로팅 오토 클릭 바 닫기"
            btnToggleOverlay.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#E11D48"))
        } else {
            btnToggleOverlay.text = "▶ 플로팅 오토 클릭 바 켜기 (${selectedTargetCount}개)"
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
            "접근성 서비스가 연결되지 않았습니다. 접근성 설정에서 Allpick 오토 클릭커를 껐다가 다시 켜주세요.",
            Toast.LENGTH_LONG
        ).show()
        openAccessibilitySettingsSafe()
    }

    private fun setupBannerAd() {
        if (BuildConfig.ADMOB_BANNER_ID.isBlank()) return
        try {
            val adView = AdView(this).apply {
                adUnitId = BuildConfig.ADMOB_BANNER_ID
                setAdSize(AdSize.BANNER)
            }
            adBannerContainer.removeAllViews()
            adBannerContainer.addView(adView)
            adView.loadAd(AdRequest.Builder().build())
            bannerAdView = adView
        } catch (_: Throwable) {
            // Keep UI usable even if AdMob/WebView fails on a restricted device
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()
}
