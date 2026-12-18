package com.airplay.streamer.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

/** The little X in the corner of the floating meter. */
class FloatingCloseButton(context: Context, label: String) : View(context) {
    private val dp = resources.displayMetrics.density
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = DISC }
    private val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = CROSS; strokeWidth = 2 * dp; strokeCap = Paint.Cap.ROUND
    }

    init {
        contentDescription = label
        isClickable = true
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        canvas.drawCircle(cx, cy, 9 * dp, disc)
        val a = 3.5f * dp
        canvas.drawLine(cx - a, cy - a, cx + a, cy + a, cross)
        canvas.drawLine(cx - a, cy + a, cx + a, cy - a, cross)
    }

    private companion object {
        const val DISC = 0x99000000.toInt()
        const val CROSS = 0xFFFFFFFF.toInt()
    }
}
