package org.allpick.autoclicker

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View

/**
 * Crisp circular crosshair target marker (① ~ ⑤).
 * Displays a vivid numbered badge while editing and turns translucent pass-through while running.
 */
class TargetBubbleView(
    context: Context,
    var number: Int
) : View(context) {

    companion object {
        private val PALETTE = intArrayOf(
            Color.parseColor("#2563EB"), // 1: Blue
            Color.parseColor("#059669"), // 2: Emerald
            Color.parseColor("#7C3AED"), // 3: Violet
            Color.parseColor("#EA580C"), // 4: Orange
            Color.parseColor("#E11D48")  // 5: Rose
        )

        fun colorForIndex(num: Int): Int {
            val idx = ((num - 1).coerceAtLeast(0)) % PALETTE.size
            return PALETTE[idx]
        }
    }

    var isPassThrough: Boolean = false
        set(value) {
            field = value
            alpha = if (value) 0.58f else 0.96f
            invalidate()
        }

    var isFiring: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(width, height) / 2f - 4f
        val accent = colorForIndex(number)

        // Outer soft halo fill
        fillPaint.color = if (isFiring) {
            Color.argb(150, Color.red(accent), Color.green(accent), Color.blue(accent))
        } else {
            Color.argb(55, Color.red(accent), Color.green(accent), Color.blue(accent))
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)

        // Outer crisp border
        ringPaint.color = accent
        ringPaint.strokeWidth = if (isFiring) 7f else 5f
        canvas.drawCircle(cx, cy, radius, ringPaint)

        // Inner center dot (exact tap center!)
        badgePaint.color = accent
        canvas.drawCircle(cx, cy, radius * 0.44f, badgePaint)

        // Small white outline around inner badge
        crosshairPaint.strokeWidth = 2.5f
        canvas.drawCircle(cx, cy, radius * 0.44f, crosshairPaint)

        // Target index number (1..5)
        textPaint.textSize = radius * 0.52f
        val fm = textPaint.fontMetrics
        val textY = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(number.toString(), cx, textY, textPaint)
    }
}
