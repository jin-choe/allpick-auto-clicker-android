package org.allpick.autoclicker

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.util.DisplayMetrics
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.StringRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.random.Random

/**
 * Core Android AccessibilityService providing:
 * - Up to 5 draggable multi-touch targets (① ~ ⑤) with individual delay & hold settings
 * - Trusted TYPE_ACCESSIBILITY_OVERLAY floating bar (zero SYSTEM_ALERT_WINDOW / FGS crashes)
 * - Automatic FLAG_NOT_TOUCHABLE pass-through while clicking
 * - Exact physical screen coordinates via getLocationOnScreen()
 * - Safe post-use AdMob Interstitial trigger strictly after clicking stops
 */
class AutoClickAccessibilityService : AccessibilityService() {

    companion object {
        const val ACTION_SHOW_OVERLAY = "org.allpick.autoclicker.ACTION_SHOW_OVERLAY"
        const val ACTION_HIDE_OVERLAY = "org.allpick.autoclicker.ACTION_HIDE_OVERLAY"
        const val ACTION_SYNC_SETTINGS = "org.allpick.autoclicker.ACTION_SYNC_SETTINGS"
        const val EXTRA_INITIAL_COUNT = "initial_count"

        @Volatile
        var instance: AutoClickAccessibilityService? = null
            private set

        @Volatile
        var isRunningNow: Boolean = false
            private set

        @Volatile
        var isOverlayVisibleNow: Boolean = false
            private set

        @Volatile
        var stateListener: (() -> Unit)? = null
    }

    private data class TargetHolder(
        val point: TargetPoint,
        val view: TargetBubbleView,
        val params: WindowManager.LayoutParams
    )

    private lateinit var windowManager: WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controlBarView: LinearLayout? = null
    private var controlBarParams: WindowManager.LayoutParams? = null
    private var btnPlayPause: TextView? = null
    private var lblCountBadge: TextView? = null
    private var btnToggleEye: TextView? = null

    private val targetHolders = mutableListOf<TargetHolder>()
    private var clickJob: Job? = null
    private var targetsHidden = false
    private var sessionClickCount = 0L
    private var totalCycleCount = 0L

    private var screenOffReceiverRegistered = false
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF && isRunningNow) {
                stopClicking(triggerAd = false)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        if (!screenOffReceiverRegistered) {
            val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenOffReceiver, filter, RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenOffReceiver, filter)
            }
            screenOffReceiverRegistered = true
        }
        AdManager.preloadInterstitial(this)
        notifyStateChanged()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SHOW_OVERLAY -> {
                val count = intent.getIntExtra(EXTRA_INITIAL_COUNT, -1)
                mainHandler.post { showOverlay(count) }
            }
            ACTION_HIDE_OVERLAY -> {
                mainHandler.post { hideOverlay(triggerAdIfUsed = true) }
            }
            ACTION_SYNC_SETTINGS -> {
                // Settings are read fresh from ClickPrefs on each start
            }
        }
        return START_NOT_STICKY
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not inspecting screen content for privacy & minimal battery usage.
    }

    override fun onInterrupt() {
        stopClicking(triggerAd = false)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cleanupAll()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanupAll()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun cleanupAll() {
        stopClicking(triggerAd = false)
        hideOverlay(triggerAdIfUsed = false)
        if (screenOffReceiverRegistered) {
            try {
                unregisterReceiver(screenOffReceiver)
            } catch (_: Exception) {
            }
            screenOffReceiverRegistered = false
        }
        instance = null
        notifyStateChanged()
    }

    fun showOverlay(requestedCount: Int = -1) {
        if (instance == null) return
        if (!::windowManager.isInitialized) {
            windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        }
        if (controlBarView != null) {
            if (requestedCount in 1..ClickPrefs.MAX_TARGETS) {
                adjustTargetCountTo(requestedCount)
            }
            return
        }

        if (!buildControlBar()) {
            Toast.makeText(
                this,
                str(R.string.toast_overlay_failed),
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val savedTargets = ClickPrefs.loadTargets(this)
        val settings = ClickPrefs.loadSettings(this)
        val (screenW, screenH) = getScreenSize()
        val centerX = screenW / 2 - dp(27)
        val startY = (screenH * 0.30f).toInt()

        if (savedTargets.isNotEmpty()) {
            savedTargets.take(ClickPrefs.MAX_TARGETS).forEach { pt ->
                addTargetInternal(pt, persist = false)
            }
        } else {
            val initial = if (requestedCount in 1..ClickPrefs.MAX_TARGETS) requestedCount else 1
            for (i in 0 until initial) {
                addTargetInternal(
                    TargetPoint(
                        id = i + 1,
                        x = centerX,
                        y = (startY + i * dp(74)).coerceAtMost(screenH - dp(120)),
                        delayMs = settings.defaultIntervalMs,
                        holdMs = settings.defaultHoldMs,
                        enabled = true
                    ),
                    persist = false
                )
            }
        }

        if (requestedCount in 1..ClickPrefs.MAX_TARGETS) {
            adjustTargetCountTo(requestedCount)
        } else {
            persistTargets()
        }

        isOverlayVisibleNow = true
        updateControlBarUi()
        notifyStateChanged()
    }

    fun hideOverlay(triggerAdIfUsed: Boolean) {
        val hadSessionClicks = sessionClickCount > 0L
        stopClicking(triggerAd = false)

        for (holder in targetHolders) {
            safeRemoveView(holder.view)
        }
        targetHolders.clear()

        controlBarView?.let { safeRemoveView(it) }
        controlBarView = null
        controlBarParams = null
        btnPlayPause = null
        lblCountBadge = null
        btnToggleEye = null

        isOverlayVisibleNow = false
        targetsHidden = false
        sessionClickCount = 0L
        notifyStateChanged()

        if (triggerAdIfUsed && hadSessionClicks) {
            AppFeedbackHelper.markPendingSuccess(this)
            mainHandler.postDelayed({
                AdManager.triggerAfterSessionUse(this)
            }, 250L)
        }
    }

    private fun adjustTargetCountTo(targetCount: Int) {
        val clamped = targetCount.coerceIn(1, ClickPrefs.MAX_TARGETS)
        while (targetHolders.size < clamped) {
            addNewTarget(showToastOnMax = false)
        }
        while (targetHolders.size > clamped) {
            removeLastTarget(showToastOnMin = false)
        }
        persistTargets()
        updateControlBarUi()
    }

    /**
     * Uses TYPE_APPLICATION_OVERLAY when 'Display over other apps' is granted so screen recorders
     * (including Samsung One UI MediaProjection) capture the floating bar & ①~⑤ targets cleanly.
     * Falls back seamlessly to TYPE_ACCESSIBILITY_OVERLAY with zero extra permission required.
     */
    private fun resolveOverlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && Settings.canDrawOverlays(this)) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        }
    }

    private fun buildControlBar(): Boolean {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(6), dp(8), dp(6), dp(8))
            setBackgroundResource(R.drawable.bg_floating_panel)
            elevation = dp(8).toFloat()
        }

        // Drag handle
        val handle = TextView(this).apply {
            text = "≡"
            textSize = 16f
            setTextColor(Color.parseColor("#94A3B8"))
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(4))
        }
        panel.addView(handle, LinearLayout.LayoutParams(dp(44), dp(24)))

        // Play / Pause button
        val playBtn = makeCircleButton("▶", "#2563EB") {
            if (isRunningNow) {
                stopClicking(triggerAd = true)
            } else {
                startClicking()
            }
        }
        btnPlayPause = playBtn
        panel.addView(playBtn, buttonLp())

        // Count badge (N/5)
        val badge = TextView(this).apply {
            text = "1/5"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E2E8F0"))
            gravity = Gravity.CENTER
        }
        lblCountBadge = badge
        panel.addView(badge, LinearLayout.LayoutParams(dp(44), dp(20)).apply {
            topMargin = dp(4)
            bottomMargin = dp(2)
        })

        // Add target (+)
        val addBtn = makeCircleButton("+", "#059669") {
            if (isRunningNow) {
                Toast.makeText(this, str(R.string.toast_stop_before_add), Toast.LENGTH_SHORT).show()
            } else {
                addNewTarget(showToastOnMax = true)
            }
        }
        panel.addView(addBtn, buttonLp())

        // Remove target (-)
        val subBtn = makeCircleButton("−", "#475569") {
            if (isRunningNow) {
                Toast.makeText(this, str(R.string.toast_stop_before_remove), Toast.LENGTH_SHORT).show()
            } else {
                removeLastTarget(showToastOnMin = true)
            }
        }
        panel.addView(subBtn, buttonLp())

        // Hide/Show targets
        val eyeBtn = makeCircleButton("👁", "#334155") {
            if (isRunningNow) return@makeCircleButton
            targetsHidden = !targetsHidden
            for (h in targetHolders) {
                h.view.visibility = if (targetsHidden) View.GONE else View.VISIBLE
            }
            btnToggleEye?.alpha = if (targetsHidden) 0.5f else 1.0f
        }
        btnToggleEye = eyeBtn
        panel.addView(eyeBtn, buttonLp())

        // Close panel
        val closeBtn = makeCircleButton("✕", "#BE123C") {
            hideOverlay(triggerAdIfUsed = true)
        }
        panel.addView(closeBtn, buttonLp())

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            resolveOverlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(180)
        }

        // Enable dragging the whole control bar via the top handle
        attachDragListener(handle, panel, params, onTap = null, onDragEnd = null)

        return try {
            windowManager.addView(panel, params)
            controlBarView = panel
            controlBarParams = params
            true
        } catch (_: Exception) {
            try {
                params.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                windowManager.addView(panel, params)
                controlBarView = panel
                controlBarParams = params
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun makeCircleButton(label: String, hexColor: String, onClick: () -> Unit): TextView {
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(hexColor))
        }
        return TextView(this).apply {
            text = label
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = bg
            setOnClickListener { onClick() }
        }
    }

    private fun buttonLp(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(dp(40), dp(40)).apply {
            topMargin = dp(6)
        }
    }

    private fun addNewTarget(showToastOnMax: Boolean) {
        if (targetHolders.size >= ClickPrefs.MAX_TARGETS) {
            if (showToastOnMax) {
                Toast.makeText(
                    this,
                    str(R.string.toast_max_targets, ClickPrefs.MAX_TARGETS),
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }

        val settings = ClickPrefs.loadSettings(this)
        val (screenW, screenH) = getScreenSize()
        val idx = targetHolders.size
        val baseX = (screenW / 2 - dp(27) + (idx - 2) * dp(18))
            .coerceIn(dp(64), (screenW - dp(64)).coerceAtLeast(dp(64)))
        val baseY = ((screenH * 0.28f).toInt() + idx * dp(74))
            .coerceIn(dp(80), (screenH - dp(120)).coerceAtLeast(dp(80)))

        val pt = TargetPoint(
            id = idx + 1,
            x = baseX,
            y = baseY,
            delayMs = settings.defaultIntervalMs,
            holdMs = settings.defaultHoldMs,
            enabled = true
        )
        addTargetInternal(pt, persist = true)
        updateControlBarUi()
    }

    private fun addTargetInternal(point: TargetPoint, persist: Boolean) {
        val sizePx = dp(54)
        val view = TargetBubbleView(this, point.id)
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            resolveOverlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = point.x
            y = point.y
        }

        val holder = TargetHolder(point, view, params)
        attachDragListener(
            touchView = view,
            windowView = view,
            params = params,
            onTap = {
                if (!isRunningNow) {
                    showTargetConfigDialog(holder)
                }
            },
            onDragEnd = {
                point.x = params.x
                point.y = params.y
                persistTargets()
            }
        )

        try {
            windowManager.addView(view, params)
            if (targetsHidden) view.visibility = View.GONE
            view.alpha = if (point.enabled) 0.96f else 0.30f
            targetHolders.add(holder)
            if (persist) persistTargets()
        } catch (_: Exception) {
        }
    }

    private fun removeLastTarget(showToastOnMin: Boolean) {
        if (targetHolders.size <= 1) {
            if (showToastOnMin) {
                Toast.makeText(this, str(R.string.toast_min_targets), Toast.LENGTH_SHORT).show()
            }
            return
        }
        val last = targetHolders.removeAt(targetHolders.lastIndex)
        safeRemoveView(last.view)
        persistTargets()
        updateControlBarUi()
    }

    fun syncTargetsFromPrefs() {
        val saved = ClickPrefs.loadTargets(this)
        if (saved.isEmpty() || targetHolders.isEmpty()) return
        for (i in 0 until minOf(saved.size, targetHolders.size)) {
            val src = saved[i]
            val dst = targetHolders[i]
            dst.point.delayMs = src.delayMs
            dst.point.holdMs = src.holdMs
            dst.point.repeatCount = src.repeatCount
            dst.point.enabled = src.enabled
            if (!isRunningNow) {
                dst.view.alpha = if (src.enabled) 0.96f else 0.30f
            }
        }
    }

    private fun showTargetConfigDialog(holder: TargetHolder) {
        val localized = LocaleHelper.localizedContext(this)
        val themedCtx = ContextThemeWrapper(localized, R.style.Theme_AllpickAutoClicker)
        val container = LinearLayout(themedCtx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(8))
        }

        val chkEnabled = CheckBox(themedCtx).apply {
            text = localized.getString(R.string.dialog_target_enable, holder.point.id)
            isChecked = holder.point.enabled
            setTextColor(Color.parseColor("#0F172A"))
            textSize = 13.5f
        }

        val lblRepeat = TextView(themedCtx).apply {
            text = localized.getString(R.string.dialog_target_repeat_label, ClickPrefs.MAX_REPEAT)
            textSize = 13f
            setTextColor(Color.parseColor("#334155"))
            setPadding(0, dp(10), 0, 0)
        }
        val edtRepeat = EditText(themedCtx).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(holder.point.repeatCount.toString())
        }

        val lblDelay = TextView(themedCtx).apply {
            text = localized.getString(R.string.dialog_target_delay_label, ClickPrefs.MIN_INTERVAL_MS)
            textSize = 13f
            setTextColor(Color.parseColor("#334155"))
            setPadding(0, dp(10), 0, 0)
        }
        val edtDelay = EditText(themedCtx).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(holder.point.delayMs.toString())
        }

        val lblHold = TextView(themedCtx).apply {
            text = localized.getString(R.string.dialog_target_hold_label)
            textSize = 13f
            setTextColor(Color.parseColor("#334155"))
            setPadding(0, dp(10), 0, 0)
        }
        val edtHold = EditText(themedCtx).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(holder.point.holdMs.toString())
        }

        container.addView(chkEnabled)
        container.addView(lblRepeat)
        container.addView(edtRepeat)
        container.addView(lblDelay)
        container.addView(edtDelay)
        container.addView(lblHold)
        container.addView(edtHold)

        val dialog = AlertDialog.Builder(themedCtx)
            .setTitle(localized.getString(R.string.dialog_target_title, holder.point.id))
            .setView(container)
            .setPositiveButton(localized.getString(R.string.action_save)) { _, _ ->
                val r = edtRepeat.text.toString().toIntOrNull() ?: holder.point.repeatCount
                val d = edtDelay.text.toString().toLongOrNull() ?: holder.point.delayMs
                val h = edtHold.text.toString().toLongOrNull() ?: holder.point.holdMs
                holder.point.enabled = chkEnabled.isChecked
                holder.point.repeatCount = r.coerceIn(ClickPrefs.MIN_REPEAT, ClickPrefs.MAX_REPEAT)
                holder.point.delayMs = d.coerceIn(ClickPrefs.MIN_INTERVAL_MS, 600_000L)
                holder.point.holdMs = h.coerceIn(ClickPrefs.MIN_HOLD_MS, 2_000L)
                holder.view.alpha = if (holder.point.enabled) 0.96f else 0.30f
                persistTargets()
                notifyStateChanged()
                val stateLabel = if (holder.point.enabled) {
                    localized.getString(R.string.state_on)
                } else {
                    localized.getString(R.string.state_off)
                }
                Toast.makeText(
                    this,
                    localized.getString(
                        R.string.toast_target_saved,
                        holder.point.id,
                        stateLabel,
                        holder.point.repeatCount,
                        holder.point.delayMs
                    ),
                    Toast.LENGTH_SHORT
                ).show()
            }
            .setNegativeButton(localized.getString(R.string.action_cancel), null)
            .create()

        try {
            dialog.window?.setType(resolveOverlayWindowType())
            dialog.show()
        } catch (_: Exception) {
            Toast.makeText(this, localized.getString(R.string.toast_target_dialog_failed), Toast.LENGTH_SHORT).show()
        }
    }

    private fun startClicking() {
        if (isRunningNow) return
        val enabledCount = targetHolders.count { it.point.enabled }
        if (targetHolders.isEmpty() || enabledCount == 0) {
            Toast.makeText(this, str(R.string.toast_no_enabled_targets), Toast.LENGTH_SHORT).show()
            return
        }

        // Ensure targets are visible and set to pass-through so gestures NEVER hit the bubbles
        targetsHidden = false
        btnToggleEye?.alpha = 1.0f
        setTargetsPassThrough(true)

        isRunningNow = true
        sessionClickCount = 0L
        totalCycleCount = 0L
        updateControlBarUi()
        notifyStateChanged()

        val settings = ClickPrefs.loadSettings(this)
        val (screenW, screenH) = getScreenSize()
        val maxX = (screenW - 2).coerceAtLeast(1).toFloat()
        val maxY = (screenH - 2).coerceAtLeast(1).toFloat()

        clickJob = serviceScope.launch {
            val loc = IntArray(2)
            while (isActive && isRunningNow) {
                val snapshot = targetHolders.filter { it.point.enabled }
                if (snapshot.isEmpty()) {
                    stopClicking(triggerAd = false)
                    break
                }
                for (holder in snapshot) {
                    if (!isActive || !isRunningNow) break

                    val repeats = holder.point.repeatCount.coerceIn(ClickPrefs.MIN_REPEAT, ClickPrefs.MAX_REPEAT)
                    for (r in 0 until repeats) {
                        if (!isActive || !isRunningNow) break

                        // Measure exact physical screen coordinate of bubble center!
                        holder.view.getLocationOnScreen(loc)
                        var tapX = loc[0] + holder.view.width / 2f
                        var tapY = loc[1] + holder.view.height / 2f

                        if (settings.jitterPx > 0) {
                            tapX += Random.nextInt(-settings.jitterPx, settings.jitterPx + 1)
                            tapY += Random.nextInt(-settings.jitterPx, settings.jitterPx + 1)
                        }
                        tapX = tapX.coerceIn(1f, maxX)
                        tapY = tapY.coerceIn(1f, maxY)

                        holder.view.isFiring = true
                        dispatchTapSuspend(tapX, tapY, holder.point.holdMs)
                        holder.view.isFiring = false

                        sessionClickCount++

                        if (!isActive || !isRunningNow) break

                        var waitMs = holder.point.delayMs.coerceAtLeast(ClickPrefs.MIN_INTERVAL_MS)
                        if (settings.jitterMs > 0L) {
                            val delta = Random.nextLong(-settings.jitterMs, settings.jitterMs + 1L)
                            waitMs = (waitMs + delta).coerceAtLeast(ClickPrefs.MIN_INTERVAL_MS)
                        }
                        delay(waitMs)
                    }
                }

                totalCycleCount++
                lblCountBadge?.text = str(R.string.badge_cycle_count, totalCycleCount)

                if (!settings.infiniteLoop && totalCycleCount >= settings.maxCycles) {
                    stopClicking(triggerAd = true)
                    break
                }
            }
        }
    }

    private fun stopClicking(triggerAd: Boolean) {
        val wasRunning = isRunningNow
        val didClick = sessionClickCount > 0L

        isRunningNow = false
        clickJob?.cancel()
        clickJob = null

        for (h in targetHolders) {
            h.view.isFiring = false
        }
        setTargetsPassThrough(false)
        updateControlBarUi()
        notifyStateChanged()

        // Show interstitial ad cleanly AFTER clicking has 100% stopped!
        if (triggerAd && wasRunning && didClick) {
            sessionClickCount = 0L
            AppFeedbackHelper.markPendingSuccess(this)
            mainHandler.postDelayed({
                if (!isRunningNow) {
                    AdManager.triggerAfterSessionUse(this)
                }
            }, 260L)
        }
    }

    private fun setTargetsPassThrough(passThrough: Boolean) {
        for (h in targetHolders) {
            h.view.visibility = View.VISIBLE
            h.view.isPassThrough = passThrough
            if (!passThrough && !h.point.enabled) {
                h.view.alpha = 0.30f
            }
            h.params.flags = if (passThrough) {
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            } else {
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            }
            try {
                windowManager.updateViewLayout(h.view, h.params)
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun dispatchTapSuspend(x: Float, y: Float, holdMs: Long): Boolean {
        val duration = holdMs.coerceIn(ClickPrefs.MIN_HOLD_MS, 2_000L)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, duration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        return withTimeoutOrNull(3_000L) {
            suspendCancellableCoroutine { cont ->
                val dispatched = dispatchGesture(
                    gesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onCancelled(gestureDescription: GestureDescription?) {
                            if (cont.isActive) cont.resume(false)
                        }
                    },
                    mainHandler
                )
                if (!dispatched && cont.isActive) {
                    cont.resume(false)
                }
            }
        } ?: false
    }

    private fun updateControlBarUi() {
        val playBtn = btnPlayPause ?: return
        val bg = playBtn.background as? GradientDrawable
        if (isRunningNow) {
            playBtn.text = "⏸"
            bg?.setColor(Color.parseColor("#E11D48"))
            lblCountBadge?.text = str(R.string.badge_cycle_count, totalCycleCount)
        } else {
            playBtn.text = "▶"
            bg?.setColor(Color.parseColor("#2563EB"))
            lblCountBadge?.text = "${targetHolders.size}/${ClickPrefs.MAX_TARGETS}"
        }
    }

    private fun persistTargets() {
        ClickPrefs.saveTargets(this, targetHolders.map { it.point })
    }

    private fun attachDragListener(
        touchView: View,
        windowView: View,
        params: WindowManager.LayoutParams,
        onTap: (() -> Unit)?,
        onDragEnd: (() -> Unit)?
    ) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var initX = 0
        var initY = 0
        var downRawX = 0f
        var downRawY = 0f
        var moved = false

        touchView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    downRawX = event.rawX
                    downRawY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (!moved && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        moved = true
                    }
                    if (moved) {
                        params.x = initX + dx
                        params.y = initY + dy
                        try {
                            windowManager.updateViewLayout(windowView, params)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        onTap?.invoke()
                    } else {
                        onDragEnd?.invoke()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun safeRemoveView(view: View) {
        try {
            windowManager.removeViewImmediate(view)
        } catch (_: Exception) {
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
            }
        }
    }

    private fun getScreenSize(): Pair<Int, Int> {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = windowManager.currentWindowMetrics.bounds
                Pair(bounds.width().coerceAtLeast(320), bounds.height().coerceAtLeast(480))
            } else {
                val dm = DisplayMetrics()
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay.getRealMetrics(dm)
                Pair(dm.widthPixels.coerceAtLeast(320), dm.heightPixels.coerceAtLeast(480))
            }
        } catch (_: Exception) {
            val dm = resources.displayMetrics
            Pair(dm.widthPixels.coerceAtLeast(320), dm.heightPixels.coerceAtLeast(480))
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun str(@StringRes resId: Int, vararg args: Any): String {
        val ctx = LocaleHelper.localizedContext(this)
        return if (args.isEmpty()) ctx.getString(resId) else ctx.getString(resId, *args)
    }

    private fun notifyStateChanged() {
        mainHandler.post { stateListener?.invoke() }
    }
}
