package com.airplay.streamer.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Draws the two channels of a [VuMeterView] in each look. */
class VuPainter(private val dp: Float, textPx: Float, private val appDim: Int, private val appText: Int) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = appText; textSize = textPx }
    private val backdrop = VuBackdrop(dp)
    private var dim = appDim

    var theme = VuTheme.APP
    private val arc = RectF()
    private val names = arrayOf("L", "R")

    /** Full-screen mode: the same drawing, scaled up, with the tall columns spread over the width. */
    var expanded = false

    /** Scales the dp design up or down when the view is not [expanded] (the floating meter). */
    var zoom = 1f

    /** The height the look wants when the layout leaves it free. */
    fun heightFor(look: VuLook): Int = (if (theme.lit && look != VuLook.OFF) 2 * backdrop.padding else 0f).toInt() + (dp * when (look) {
        VuLook.BARS -> 40f
        VuLook.NEEDLE -> 120f
        VuLook.TALL -> 120f
        VuLook.OFF -> 0f
    }).toInt()

    fun draw(canvas: Canvas, look: VuLook, w: Float, h: Float, ch: Array<Vu.Channel>) {
        canvas.save()
        var iw = w
        var ih = h
        if (theme.lit) backdrop.draw(canvas, w, h, theme, square = expanded)
        if (theme.lit || expanded) {
            // Full screen keeps the drawing clear of the screen edge, lit or not.
            val pad = if (expanded) EXPANDED_PAD_DP * dp else backdrop.padding
            canvas.translate(pad, pad)
            iw -= 2 * pad
            ih -= 2 * pad
        }
        label.color = if (theme.lit) theme.ink else appText
        dim = if (theme.lit) ColorUtils.setAlphaComponent(theme.ink, LIT_DIM_ALPHA) else appDim
        if (expanded) {
            // Scaling the canvas keeps every proportion and label size tied to the dp design.
            val s = (iw / (REFERENCE_DP * dp)).coerceIn(1f, MAX_SCALE)
            canvas.scale(s, s)
            render(canvas, look, iw / s, ih / s, ch)
        } else {
            canvas.scale(zoom, zoom)
            render(canvas, look, iw / zoom, ih / zoom, ch)
        }
        canvas.restore()
    }

    private fun render(canvas: Canvas, look: VuLook, w: Float, h: Float, ch: Array<Vu.Channel>) {
        when (look) {
            VuLook.BARS -> bars(canvas, w, h, ch)
            VuLook.TALL -> tall(canvas, w, h, ch)
            VuLook.NEEDLE -> needles(canvas, w, h, ch)
            VuLook.OFF -> Unit
        }
    }

    private fun bars(canvas: Canvas, w: Float, h: Float, ch: Array<Vu.Channel>) {
        val gap = 6 * dp
        val rowH = (h - gap) / 2
        val left = 16 * dp
        val right = w - 34 * dp
        for (i in 0..1) {
            val top = i * (rowH + gap)
            label.textAlign = Paint.Align.LEFT
            canvas.drawText(names[i], 0f, top + rowH / 2 + label.textSize / 3, label)
            segments(canvas, left, top, right, top + rowH, false, ch[i])
            label.textAlign = Paint.Align.RIGHT
            canvas.drawText(readout(ch[i].peak), w, top + rowH / 2 + label.textSize / 3, label)
        }
    }

    private fun tall(canvas: Canvas, w: Float, h: Float, ch: Array<Vu.Channel>) {
        val gap = 14 * dp
        val colW = if (expanded) (w - 3 * gap) / 2 else 26 * dp
        val textH = label.textSize + 4 * dp
        label.textAlign = Paint.Align.CENTER
        for (i in 0..1) {
            val left = (if (expanded) gap else 0f) + i * (colW + gap)
            canvas.drawText(readout(ch[i].peak), left + colW / 2, label.textSize, label)
            segments(canvas, left, textH, left + colW, h - textH, true, ch[i])
            canvas.drawText(names[i], left + colW / 2, h - 2 * dp, label)
        }
    }

    /** LED segments from the floor to full scale; the segment under the held peak stays lit. */
    private fun segments(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, vertical: Boolean, c: Vu.Channel) {
        val n = if (vertical) 24 else 32
        val span = if (vertical) b - t else r - l
        val step = span / n
        val gap = 1.5f * dp
        val peakAt = if (c.peak <= Vu.FLOOR_DB) -1 else (Vu.fraction(c.peak) * n).toInt().coerceAtMost(n - 1)
        for (i in 0 until n) {
            val lower = Vu.FLOOR_DB - Vu.FLOOR_DB * i / n
            val lit = c.level > lower || i == peakAt
            fill.color = if (lit) zone(lower) else dim
            if (vertical) {
                val bottom = b - i * step
                canvas.drawRect(l, bottom - step + gap, r, bottom, fill)
            } else {
                val x = l + i * step
                canvas.drawRect(x, t, x + step - gap, b, fill)
            }
        }
    }

    private fun needles(canvas: Canvas, w: Float, h: Float, ch: Array<Vu.Channel>) {
        val cellW = w / 2
        // Both limits matter: the scale's chord must fit the cell's width, its top the height.
        val radius = minOf(h - 14 * dp - 6 * dp, cellW / 2 / sin(Math.toRadians(SWING)).toFloat() - 2 * dp)
        stroke.strokeWidth = 3 * dp
        for (i in 0..1) {
            val cx = cellW * i + cellW / 2
            val cy = h - 14 * dp
            arc.set(cx - radius, cy - radius, cx + radius, cy + radius)
            // The scale in three zones, then the needle over it.
            for ((from, to, color) in ZONES) {
                stroke.color = color
                val a = angle(from)
                canvas.drawArc(arc, a, angle(to) - a, false, stroke)
            }
            stroke.color = label.color
            stroke.strokeWidth = 2 * dp
            val a = Math.toRadians(angle(ch[i].level).toDouble())
            canvas.drawLine(cx, cy, cx + (radius * cos(a)).toFloat(), cy + (radius * sin(a)).toFloat(), stroke)
            fill.color = label.color
            canvas.drawCircle(cx, cy, 3 * dp, fill)
            label.textAlign = Paint.Align.LEFT
            canvas.drawText(names[i], cellW * i + 4 * dp, h - 2 * dp, label)
            label.textAlign = Paint.Align.RIGHT
            canvas.drawText(readout(ch[i].peak), cellW * (i + 1) - 4 * dp, h - 2 * dp, label)
            stroke.strokeWidth = 3 * dp
        }
    }

    /** Canvas degrees (0 is 3 o'clock, straight up is -90) of a level on the swing. */
    private fun angle(db: Float) = -90f - SWING.toFloat() + 2 * SWING.toFloat() * Vu.fraction(db)

    private fun readout(peak: Float) = if (peak <= Vu.FLOOR_DB + 0.5f) "–" else peak.roundToInt().toString()

    private fun zone(db: Float) = when {
        db >= Vu.RED_DB -> RED
        db >= Vu.AMBER_DB -> AMBER
        else -> GREEN
    }

    private companion object {
        const val SWING = 45.0
        const val REFERENCE_DP = 360f
        const val MAX_SCALE = 3f
        const val LIT_DIM_ALPHA = 40
        const val EXPANDED_PAD_DP = 24f
        const val GREEN = 0xFF43A047.toInt()
        const val AMBER = 0xFFFFB300.toInt()
        const val RED = 0xFFE53935.toInt()
        val ZONES = listOf(
            Triple(Vu.FLOOR_DB, Vu.AMBER_DB, GREEN),
            Triple(Vu.AMBER_DB, Vu.RED_DB, AMBER),
            Triple(Vu.RED_DB, 0f, RED),
        )
    }
}
