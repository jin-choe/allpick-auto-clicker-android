package org.allpick.autoclicker

import android.app.Activity
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Clean MaterialAlertDialog presenting Monthly & Yearly Ad-Free subscription plans,
 * current subscription status badge, Manage Subscription link, and Restore Purchases action.
 */
object AdFreeDialog {

    private data class PlanCardViews(
        val card: LinearLayout,
        val priceView: TextView
    )

    fun show(activity: Activity): AlertDialog? {
        if (activity.isFinishing || activity.isDestroyed) return null

        val appCtx = activity.applicationContext ?: activity
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density + 0.5f).toInt()
        val mainHandler = Handler(Looper.getMainLooper())

        val initiallyAdFree = AdFreeBillingManager.isAdFree(activity)
        var actionInFlight = false
        var restoreInFlight = false
        val unlockActionRunnable = Runnable { actionInFlight = false }

        val scrollView = ScrollView(activity)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(8))
        }
        scrollView.addView(root)

        val subtitle = TextView(activity).apply {
            text = activity.getString(R.string.adfree_dialog_subtitle)
            textSize = 13.5f
            setTextColor(Color.parseColor("#475569"))
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        root.addView(subtitle)

        val activeBadge = TextView(activity).apply {
            tag = "active_badge"
            text = activity.getString(R.string.adfree_active_badge)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#065F46"))
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#D1FAE5"))
                setStroke(dp(1), Color.parseColor("#10B981"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
        }
        root.addView(activeBadge)

        val manageBtn = TextView(activity).apply {
            tag = "btn_manage_subscription"
            text = activity.getString(R.string.btn_manage_subscription)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#F1F5F9"))
                setStroke(dp(1), Color.parseColor("#94A3B8"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
            setOnClickListener {
                openManageSubscriptions(activity)
            }
        }
        root.addView(manageBtn)

        val monthlyViews = buildPlanCard(
            activity = activity,
            cardTag = "card_monthly",
            priceTag = "price_monthly",
            dp = ::dp,
            title = activity.getString(R.string.adfree_plan_monthly_title),
            price = AdFreeBillingManager.getMonthlyPrice(activity),
            description = activity.getString(R.string.adfree_plan_monthly_desc),
            badgeText = null,
            highlighted = false
        ) {
            if (AdFreeBillingManager.isAdFree(activity) || actionInFlight) return@buildPlanCard
            actionInFlight = true
            mainHandler.removeCallbacks(unlockActionRunnable)
            mainHandler.postDelayed(unlockActionRunnable, 1_500L)
            AdFreeBillingManager.launchSubscription(
                activity,
                AdFreeBillingManager.BASE_PLAN_MONTHLY
            ) { msg ->
                mainHandler.removeCallbacks(unlockActionRunnable)
                actionInFlight = false
                if (!activity.isFinishing && !activity.isDestroyed) {
                    Toast.makeText(appCtx, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
        root.addView(monthlyViews.card)

        val yearlyViews = buildPlanCard(
            activity = activity,
            cardTag = "card_yearly",
            priceTag = "price_yearly",
            dp = ::dp,
            title = activity.getString(R.string.adfree_plan_yearly_title),
            price = AdFreeBillingManager.getYearlyPrice(activity),
            description = activity.getString(R.string.adfree_plan_yearly_desc),
            badgeText = activity.getString(R.string.adfree_badge_50_off),
            highlighted = true
        ) {
            if (AdFreeBillingManager.isAdFree(activity) || actionInFlight) return@buildPlanCard
            actionInFlight = true
            mainHandler.removeCallbacks(unlockActionRunnable)
            mainHandler.postDelayed(unlockActionRunnable, 1_500L)
            AdFreeBillingManager.launchSubscription(
                activity,
                AdFreeBillingManager.BASE_PLAN_YEARLY
            ) { msg ->
                mainHandler.removeCallbacks(unlockActionRunnable)
                actionInFlight = false
                if (!activity.isFinishing && !activity.isDestroyed) {
                    Toast.makeText(appCtx, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
        root.addView(yearlyViews.card)

        val note = TextView(activity).apply {
            tag = "auto_renew_note"
            text = activity.getString(R.string.adfree_billing_note)
            textSize = 11.5f
            setTextColor(Color.parseColor("#64748B"))
            setLineSpacing(dp(2).toFloat(), 1f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
        }
        root.addView(note)

        fun applySubscribedUi(subscribed: Boolean) {
            activeBadge.visibility = if (subscribed) View.VISIBLE else View.GONE
            manageBtn.visibility = if (subscribed) View.VISIBLE else View.GONE
            val canSubscribe = !subscribed
            monthlyViews.card.isEnabled = canSubscribe
            monthlyViews.card.isClickable = canSubscribe
            monthlyViews.card.isFocusable = canSubscribe
            monthlyViews.card.alpha = if (canSubscribe) 1f else 0.55f
            yearlyViews.card.isEnabled = canSubscribe
            yearlyViews.card.isClickable = canSubscribe
            yearlyViews.card.isFocusable = canSubscribe
            yearlyViews.card.alpha = if (canSubscribe) 1f else 0.55f
        }
        applySubscribedUi(initiallyAdFree)

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.adfree_dialog_title)
            .setView(scrollView)
            .setNeutralButton(R.string.adfree_btn_restore, null)
            .setNegativeButton(R.string.adfree_btn_close, null)
            .create()

        val statusListener: (Boolean) -> Unit = { isAdFree ->
            if (!activity.isFinishing && !activity.isDestroyed) {
                actionInFlight = false
                applySubscribedUi(isAdFree)
                if (isAdFree && !initiallyAdFree && dialog.isShowing) {
                    dialog.dismiss()
                }
            }
        }

        val priceListener: () -> Unit = {
            if (!activity.isFinishing && !activity.isDestroyed) {
                monthlyViews.priceView.text = AdFreeBillingManager.getMonthlyPrice(activity)
                yearlyViews.priceView.text = AdFreeBillingManager.getYearlyPrice(activity)
            }
        }

        AdFreeBillingManager.addListener(statusListener)
        AdFreeBillingManager.addPriceListener(priceListener)
        dialog.setOnDismissListener {
            mainHandler.removeCallbacks(unlockActionRunnable)
            AdFreeBillingManager.removeListener(statusListener)
            AdFreeBillingManager.removePriceListener(priceListener)
        }

        AdFreeBillingManager.refreshPurchases(activity)
        dialog.show()

        val restoreBtn = dialog.getButton(DialogInterface.BUTTON_NEUTRAL)
        restoreBtn?.setOnClickListener {
            if (restoreInFlight) return@setOnClickListener
            restoreInFlight = true
            restoreBtn.isEnabled = false
            AdFreeBillingManager.refreshPurchases(activity) { isAdFree ->
                restoreInFlight = false
                if (!activity.isFinishing && !activity.isDestroyed) {
                    restoreBtn.isEnabled = true
                    val msg = if (isAdFree) {
                        appCtx.getString(R.string.billing_restore_found)
                    } else {
                        appCtx.getString(R.string.billing_restore_none)
                    }
                    Toast.makeText(appCtx, msg, Toast.LENGTH_SHORT).show()
                    if (isAdFree && dialog.isShowing) {
                        dialog.dismiss()
                    }
                }
            }
        }

        return dialog
    }

    private fun openManageSubscriptions(activity: Activity) {
        try {
            val url = "https://play.google.com/store/account/subscriptions" +
                "?sku=${AdFreeBillingManager.PRODUCT_ID_AD_FREE}&package=${activity.packageName}"
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Throwable) {
        }
    }

    private fun buildPlanCard(
        activity: Activity,
        cardTag: String,
        priceTag: String,
        dp: (Int) -> Int,
        title: String,
        price: String,
        description: String,
        badgeText: String?,
        highlighted: Boolean,
        onClick: () -> Unit
    ): PlanCardViews {
        val cardBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(14).toFloat()
            setColor(if (highlighted) Color.parseColor("#EFF6FF") else Color.parseColor("#F8FAFC"))
            setStroke(
                dp(if (highlighted) 2 else 1),
                Color.parseColor(if (highlighted) "#2563EB" else "#CBD5E1")
            )
        }

        val card = LinearLayout(activity).apply {
            tag = cardTag
            orientation = LinearLayout.VERTICAL
            background = cardBg
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
            setOnClickListener { onClick() }
        }

        val headerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val tvTitle = TextView(activity).apply {
            text = title
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        headerRow.addView(tvTitle)

        if (!badgeText.isNullOrBlank()) {
            val tvBadge = TextView(activity).apply {
                text = badgeText
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(dp(8), dp(3), dp(8), dp(3))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(99).toFloat()
                    setColor(Color.parseColor("#2563EB"))
                }
            }
            headerRow.addView(tvBadge)
        }
        card.addView(headerRow)

        val tvPrice = TextView(activity).apply {
            tag = priceTag
            text = price
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(if (highlighted) "#1D4ED8" else "#0F172A"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
            }
        }
        card.addView(tvPrice)

        val tvDesc = TextView(activity).apply {
            text = description
            textSize = 12f
            setTextColor(Color.parseColor("#475569"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(3)
            }
        }
        card.addView(tvDesc)

        val cta = TextView(activity).apply {
            text = activity.getString(R.string.adfree_btn_subscribe)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor(if (highlighted) "#2563EB" else "#334155"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }
        card.addView(cta)

        return PlanCardViews(card = card, priceView = tvPrice)
    }
}
