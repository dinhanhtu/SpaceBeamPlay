package com.airplay.streamer.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import kotlin.math.ceil
import kotlin.random.Random

/**
 * A quiet animated hex dot grid behind the speaker list, so an empty or short list is not a blank card.
 * Draws nothing interactive and stops its frame loop whenever it is not on screen.
 */
class DotMatrixView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val pitchPx = PITCH_DP * resources.displayMetrics.density
    private val scale = pitchPx / DotField.PITCH
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val dimColor: Int
    private val accent: Int
    private val second: Int

    /** A fixed style index, [DotField.CYCLE] to rotate through all, or [DotField.OFF] to hide the view. */
    var mode = DotField.CYCLE
        set(value) {
            field = value
            visibility = if (value == DotField.OFF) GONE else VISIBLE
            invalidate()
        }

    private val first = Random.nextInt(DotField.STYLES)
    private val now = FloatArray(2)
    private val before = FloatArray(2)
    private var startMs = 0L
    private var lastFrameMs = 0L
    private var running = false

    // A user who turned animations off gets one still frame instead of a loop.
    private val animate = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        val onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant)
        dimColor = ColorUtils.setAlphaComponent(onSurface, DIM_ALPHA)
        accent = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary)
        second = MaterialColors.getColor(this, com.google.android.material.R.attr.colorTertiary)
    }

    private val frame = object : Runnable {
        override fun run() {
            if (!running) return
            val ms = System.currentTimeMillis()
            if (ms - lastFrameMs >= FRAME_MS) {
                lastFrameMs = ms
                invalidate()
            }
            postOnAnimation(this)
        }
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible && animate) start() else stop()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    private fun start() {
        if (running) return
        if (startMs == 0L) startMs = System.currentTimeMillis()
        running = true
        postOnAnimation(frame)
    }

    private fun stop() {
        running = false
        removeCallbacks(frame)
    }

    override fun onDraw(canvas: Canvas) {
        val cols = DotField.columnsFor(width.toFloat(), pitchPx)
        val rows = ceil(height / pitchPx).toInt()
        if (rows == 0) return
        val resx = (cols + 0.5f) * DotField.PITCH
        val resy = rows * DotField.PITCH
        val t = if (startMs == 0L) 0f else (System.currentTimeMillis() - startMs) / 1000f
        val fixed = mode >= 0
        val style = if (fixed) mode else DotField.styleAt(first, t)
        val prev = (style + DotField.STYLES - 1) % DotField.STYLES
        val blend = if (fixed) 1f else DotField.blendAt(t)
        // Centre the grid so the leftover pixels split evenly between both edges; the extra half
        // pitch is the stagger of the odd rows.
        val ox = (width - (cols + 0.5f) * pitchPx) / 2f
        val oy = (height - rows * pitchPx) / 2f

        for (gy in 0 until rows) {
            val py = (gy + 0.5f) * DotField.PITCH
            val shift = DotField.stagger(gy)
            for (gx in 0 until cols) {
                // Sampled where the dot really sits, so the staggered rows light up in step.
                val px = (gx + 0.5f + shift) * DotField.PITCH
                DotField.sample(style, t, px, py, resx, resy, now)
                var glow = now[0]
                var tint = now[1]
                if (blend < 1f) {
                    DotField.sample(prev, t, px, py, resx, resy, before)
                    glow = before[0] + (glow - before[0]) * blend
                    tint = before[1] + (tint - before[1]) * blend
                }
                val lit = ColorUtils.blendARGB(accent, second, tint)
                paint.color = ColorUtils.blendARGB(dimColor, lit, glow)
                val radius = pitchPx * (0.07f + 0.13f * glow)
                canvas.drawCircle(ox + (gx + 0.5f + shift) * pitchPx, oy + (gy + 0.5f) * pitchPx, radius, paint)
            }
        }
    }

    private companion object {
        const val PITCH_DP = 14f
        const val DIM_ALPHA = 46
        const val FRAME_MS = 33L // 30 fps is plenty for slow drifts and saves battery
    }
}
