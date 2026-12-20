package org.allpick.autoclicker

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
 * current subscription status badge, and Restore Purchases action.
 */
object AdFreeDialog {

    fun show(activity: Activity): AlertDialog? {
        if (activity.isFinishing || activity.isDestroyed) return null

        val density = activity.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density + 0.5f).toInt()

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

        val initiallyAdFree = AdFreeBillingManager.isAdFree(activity)

        val activeBadge = TextView(activity).apply {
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
            visibility = if (initiallyAdFree) View.VISIBLE else View.GONE
        }
        root.addView(activeBadge)

        val monthlyCard = buildPlanCard(
            activity = activity,
            dp = ::dp,
            title = activity.getString(R.string.adfree_plan_monthly_title),
            price = AdFreeBillingManager.getMonthlyPrice(activity),
            description = activity.getString(R.string.adfree_plan_monthly_desc),
            badgeText = null,
            highlighted = false,
            enabled = !initiallyAdFree
        ) {
            if (AdFreeBillingManager.isAdFree(activity)) return@buildPlanCard
            AdFreeBillingManager.launchSubscription(
                activity,
                AdFreeBillingManager.BASE_PLAN_MONTHLY
            ) { msg ->
                Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(monthlyCard)

        val yearlyCard = buildPlanCard(
            activity = activity,
            dp = ::dp,
            title = activity.getString(R.string.adfree_plan_yearly_title),
            price = AdFreeBillingManager.getYearlyPrice(activity),
            description = activity.getString(R.string.adfree_plan_yearly_desc),
            badgeText = activity.getString(R.string.adfree_badge_50_off),
            highlighted = true,
            enabled = !initiallyAdFree
        ) {
            if (AdFreeBillingManager.isAdFree(activity)) return@buildPlanCard
            AdFreeBillingManager.launchSubscription(
                activity,
                AdFreeBillingManager.BASE_PLAN_YEARLY
            ) { msg ->
                Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(yearlyCard)

        val note = TextView(activity).apply {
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

        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.adfree_dialog_title)
            .setView(scrollView)
            .setNeutralButton(R.string.adfree_btn_restore) { _, _ ->
                AdFreeBillingManager.refreshPurchases(activity) { isAdFree ->
                    val msg = if (isAdFree) {
                        activity.getString(R.string.billing_restore_found)
                    } else {
                        activity.getString(R.string.billing_restore_none)
                    }
                    Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.adfree_btn_close, null)
            .create()

        val statusListener: (Boolean) -> Unit = { isAdFree ->
            if (!activity.isFinishing && !activity.isDestroyed) {
                activeBadge.visibility = if (isAdFree) View.VISIBLE else View.GONE
                val canSubscribe = !isAdFree
                monthlyCard.isEnabled = canSubscribe
                monthlyCard.isClickable = canSubscribe
                monthlyCard.alpha = if (canSubscribe) 1f else 0.55f
                yearlyCard.isEnabled = canSubscribe
                yearlyCard.isClickable = canSubscribe
                yearlyCard.alpha = if (canSubscribe) 1f else 0.55f
                if (isAdFree && !initiallyAdFree && dialog.isShowing) {
                    dialog.dismiss()
                }
            }
        }
        AdFreeBillingManager.addListener(statusListener)
        dialog.setOnDismissListener {
            AdFreeBillingManager.removeListener(statusListener)
        }

        AdFreeBillingManager.refreshPurchases(activity)
        dialog.show()
        return dialog
    }

    private fun buildPlanCard(
        activity: Activity,
        dp: (Int) -> Int,
        title: String,
        price: String,
        description: String,
        badgeText: String?,
        highlighted: Boolean,
        enabled: Boolean,
        onClick: () -> Unit
    ): LinearLayout {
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
            orientation = LinearLayout.VERTICAL
            background = cardBg
            setPadding(dp(14), dp(12), dp(14), dp(12))
            isEnabled = enabled
            isClickable = enabled
            isFocusable = enabled
            alpha = if (enabled) 1f else 0.55f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
            if (enabled) {
                setOnClickListener { onClick() }
            }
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

        return card
    }
}
