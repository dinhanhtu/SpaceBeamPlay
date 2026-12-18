package com.airplay.streamer.ui

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.graphics.ColorUtils
import com.airplay.streamer.engine.VuReading
import com.google.android.material.color.MaterialColors

/**
 * A stereo level meter in the style of the pi-dash one: LED bars, tall bars or analog
 * needles over a -48..0 dB scale, with a held peak. It pulls a reading from [source]
 * once per frame while on screen and stops its loop whenever it is not.
 */
class VuMeterView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val channels = arrayOf(Vu.Channel(), Vu.Channel())
    private val painter: VuPainter
    private var lastNanos = 0L
    private var running = false

    /** Called on the UI thread for each frame; null reads as silence. */
    var source: (() -> VuReading?)? = null

    /** Fill the available space instead of the look's own height. */
    var expanded = false
        set(value) {
            field = value
            painter.expanded = value
            requestLayout()
            invalidate()
        }

    /** Size of the drawing relative to its dp design; the caller sizes the view to match. */
    var zoom = 1f
        set(value) {
            field = value
            painter.zoom = value
            invalidate()
        }

    /** Height the current look and face want at zoom 1. */
    fun naturalHeight(): Int = painter.heightFor(look)

    var theme = VuTheme.APP
        set(value) {
            field = value
            painter.theme = value
            requestLayout()
            invalidate()
        }

    var look = VuLook.BARS
        set(value) {
            field = value
            visibility = if (value == VuLook.OFF) GONE else VISIBLE
            requestLayout()
            invalidate()
        }

    init {
        val onSurface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant)
        val textPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics)
        painter = VuPainter(resources.displayMetrics.density, textPx, ColorUtils.setAlphaComponent(onSurface, DIM_ALPHA), onSurface)
    }

    private val frame = object : Runnable {
        override fun run() {
            if (!running) return
            val now = System.nanoTime()
            val dtMs = ((now - lastNanos) / 1_000_000L).coerceIn(0L, MAX_STEP_MS)
            lastNanos = now
            val r = source?.invoke() ?: VuReading.SILENT
            val wasResting = channels.all { it.atRest }
            channels[0].step(Vu.db(r.rmsL), Vu.db(r.peakL), dtMs)
            channels[1].step(Vu.db(r.rmsR), Vu.db(r.peakR), dtMs)
            // The frame that lands on the floor still needs drawing; later silent ones do not.
            if (!wasResting || !channels.all { it.atRest }) invalidate()
            postDelayed(this, FRAME_MS)
        }
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthSpec),
            if (expanded) getDefaultSize(suggestedMinimumHeight, heightSpec)
            else resolveSize(painter.heightFor(look), heightSpec),
        )
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) start() else stop()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    private fun start() {
        if (running) return
        running = true
        lastNanos = System.nanoTime()
        post(frame)
    }

    private fun stop() {
        running = false
        removeCallbacks(frame)
    }

    override fun onDraw(canvas: Canvas) {
        painter.draw(canvas, look, width.toFloat(), height.toFloat(), channels)
    }

    private companion object {
        const val DIM_ALPHA = 46
        const val FRAME_MS = 33L
        const val MAX_STEP_MS = 100L
    }
}
