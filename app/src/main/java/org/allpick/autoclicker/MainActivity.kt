package org.allpick.autoclicker

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView

class MainActivity : AppCompatActivity() {

    private lateinit var tvPermissionStatus: TextView
    private lateinit var btnOpenAccessibility: Button
    private lateinit var layoutRestrictedGuide: LinearLayout
    private lateinit var btnOpenAppDetails: Button
    private lateinit var btnToggleOverlay: Button
    private lateinit var countButtons: List<Button>

    private lateinit var edtIntervalMs: EditText
    private lateinit var edtHoldMs: EditText
    private lateinit var edtJitterMs: EditText
    private lateinit var edtJitterPx: EditText
    private lateinit var chkInfinite: CheckBox
    private lateinit var edtMaxCycles: EditText
    private lateinit var btnSaveSettings: Button
    private lateinit var btnTestTarget: Button
    private lateinit var tvWebsiteLink: TextView
    private lateinit var adBannerContainer: FrameLayout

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
        btnToggleOverlay = findViewById(R.id.btnToggleOverlay)
        countButtons = listOf(
            findViewById(R.id.btnCount1),
            findViewById(R.id.btnCount2),
            findViewById(R.id.btnCount3),
            findViewById(R.id.btnCount4),
            findViewById(R.id.btnCount5)
        )

        edtIntervalMs = findViewById(R.id.edtIntervalMs)
        edtHoldMs = findViewById(R.id.edtHoldMs)
        edtJitterMs = findViewById(R.id.edtJitterMs)
        edtJitterPx = findViewById(R.id.edtJitterPx)
        chkInfinite = findViewById(R.id.chkInfinite)
        edtMaxCycles = findViewById(R.id.edtMaxCycles)
        btnSaveSettings = findViewById(R.id.btnSaveSettings)
        btnTestTarget = findViewById(R.id.btnTestTarget)
        tvWebsiteLink = findViewById(R.id.tvWebsiteLink)
        adBannerContainer = findViewById(R.id.adBannerContainer)

        applySystemBarInsets()
        loadInitialState()
        bindListeners()
        setupBannerAd()
        AdManager.preloadInterstitial(this)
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
        AutoClickAccessibilityService.stateListener = { refreshUiState() }
        refreshUiState()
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
        updateCountButtonsUi()
    }

    private fun bindListeners() {
        btnOpenAccessibility.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(this, "설정 → 접근성 메뉴에서 Allpick 오토 클릭커를 켜주세요.", Toast.LENGTH_LONG).show()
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

        countButtons.forEachIndexed { idx, btn ->
            btn.setOnClickListener {
                selectedTargetCount = idx + 1
                updateCountButtonsUi()
                if (AutoClickAccessibilityService.isOverlayVisibleNow) {
                    sendServiceAction(AutoClickAccessibilityService.ACTION_SHOW_OVERLAY, selectedTargetCount)
                }
            }
        }

        btnToggleOverlay.setOnClickListener {
            if (!isAccessibilityServiceActive()) {
                Toast.makeText(
                    this,
                    "먼저 1번 [접근성 권한 설정 열기]에서 Allpick 오토 클릭커를 활성화해 주세요.",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                return@setOnClickListener
            }
            saveCurrentSettings(silent = true)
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
            saveCurrentSettings(silent = false)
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

        tvWebsiteLink.setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://tools.allpick.org/auto-clicker/")))
            } catch (_: Exception) {
            }
        }
    }

    private fun saveCurrentSettings(silent: Boolean) {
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

        // Apply updated default interval/hold to existing saved targets too
        val existing = ClickPrefs.loadTargets(this)
        if (existing.isNotEmpty()) {
            existing.forEach {
                it.delayMs = interval
                it.holdMs = hold
            }
            ClickPrefs.saveTargets(this, existing)
        }

        if (!silent) {
            Toast.makeText(this, "설정이 저장되었습니다. (간격 ${interval}ms / 유지 ${hold}ms)", Toast.LENGTH_SHORT).show()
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
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: Exception) {
        }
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
}
