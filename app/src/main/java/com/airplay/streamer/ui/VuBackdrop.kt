package com.airplay.streamer.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/** The lit panel behind a themed [VuMeterView]; its gradient is rebuilt only when the size or face changes. */
class VuBackdrop(private val dp: Float) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var shaderFor: Triple<Float, Float, VuTheme>? = null

    /** Room the panel takes on each side, so the drawing stays clear of the rounded corners. */
    val padding get() = PAD_DP * dp

    /** [square] drops the rounded corners, for a panel that fills the screen. */
    fun draw(canvas: Canvas, w: Float, h: Float, theme: VuTheme, square: Boolean) {
        if (shaderFor != Triple(w, h, theme)) {
            // Circular glow sized to the long side, so a wide panel stays lit to its ends.
            paint.shader = RadialGradient(w / 2, h / 2, maxOf(w, h) * 0.7f, theme.glow, theme.edge, Shader.TileMode.CLAMP)
            shaderFor = Triple(w, h, theme)
        }
        rect.set(0f, 0f, w, h)
        val r = if (square) 0f else RADIUS_DP * dp
        canvas.drawRoundRect(rect, r, r, paint)
    }

    private companion object {
        const val PAD_DP = 8f
        const val RADIUS_DP = 12f
    }
}
