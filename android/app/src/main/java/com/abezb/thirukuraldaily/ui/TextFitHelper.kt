package com.abezb.thirukuraldaily.ui

import android.text.TextPaint
import android.util.TypedValue
import android.widget.TextView

/**
 * Fits two single-line Kural [TextView]s to the exact same uniform text size
 * so line 1 (4 seers) and line 2 (3 seers) always match visually.
 */
fun fitUniformTwoLineSize(
    line1View: TextView,
    line2View: TextView,
    maxSp: Float,
    minSp: Float
) {
    val density = line1View.resources.displayMetrics.scaledDensity
    line1View.post {
        val avail = (line1View.width - line1View.paddingLeft - line1View.paddingRight).toFloat()
        if (avail <= 0f) return@post
        val paint = TextPaint(line1View.paint)
        val t1 = line1View.text.toString()
        val t2 = line2View.text.toString()
        var sp = maxSp
        while (sp > minSp) {
            paint.textSize = sp * density
            if (paint.measureText(t1) <= avail && paint.measureText(t2) <= avail) {
                break
            }
            sp -= 0.5f
        }
        line1View.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        line2View.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    }
}
