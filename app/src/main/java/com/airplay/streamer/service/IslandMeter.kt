package com.airplay.streamer.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import com.airplay.streamer.engine.VuReading
import com.airplay.streamer.ui.Vu

/**
 * The level meter as a tiny picture for the Super Island. The island only changes when the
 * notification is re-posted, and the system drops posts above ~5 a second, so this ticks slowly.
 */
class IslandMeter(
    private val handler: Handler,
    private val read: () -> VuReading?,
    private val active: () -> Boolean,
    private val repost: () -> Unit,
) {
    private val left = Vu.Channel()
    private val right = Vu.Channel()

    /** The latest picture; null until the first tick, so the island starts with its plain icon. */
    @Volatile var bars: Bitmap? = null
        private set

    private val tick = object : Runnable {
        override fun run() {
            if (active()) {
                val r = read() ?: VuReading.SILENT
                left.step(Vu.db(r.rmsL), Vu.db(r.peakL), PERIOD_MS)
                right.step(Vu.db(r.rmsR), Vu.db(r.peakR), PERIOD_MS)
                bars = draw(left.level, right.level)
                repost()
            }
            handler.postDelayed(this, PERIOD_MS)
        }
    }

    fun start() {
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    fun stop() {
        handler.removeCallbacks(tick)
        bars = null
    }

    private fun draw(levelL: Float, levelR: Float): Bitmap {
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val colW = (SIZE - 3 * MARGIN) / 2f
        val segH = (SIZE - 2 * MARGIN - (SEGMENTS - 1) * GAP) / SEGMENTS
        for ((col, level) in listOf(levelL, levelR).withIndex()) {
            val x = MARGIN + col * (colW + MARGIN)
            val lit = litSegments(level)
            for (i in 0 until SEGMENTS) {
                val bottom = SIZE - MARGIN - i * (segH + GAP)
                paint.color = if (i < lit) segmentColor(i) else UNLIT
                c.drawRoundRect(RectF(x, bottom - segH, x + colW, bottom), 2f, 2f, paint)
            }
        }
        return bmp
    }

    internal companion object {
        const val PERIOD_MS = 250L
        const val SEGMENTS = 8
        private const val SIZE = 72
        private const val MARGIN = 6f
        private const val GAP = 3f
        private const val UNLIT = 0x33FFFFFF
        private const val GREEN = 0xFF3DDC84.toInt()
        private const val AMBER = 0xFFFFB300.toInt()
        private const val RED = 0xFFFF3B30.toInt()

        /** How many of the [SEGMENTS] light up for a level in dB; a bar above the floor always shows one. */
        fun litSegments(db: Float): Int {
            val f = Vu.fraction(db)
            return if (f <= 0f) 0 else (f * SEGMENTS).toInt().coerceIn(1, SEGMENTS)
        }

        /** Same colour bands as the app's meter, by the top of each segment. */
        fun segmentColor(index: Int): Int {
            val topDb = Vu.FLOOR_DB + (index + 1) * (-Vu.FLOOR_DB / SEGMENTS)
            return when {
                topDb <= Vu.AMBER_DB -> GREEN
                topDb <= Vu.RED_DB -> AMBER
                else -> RED
            }
        }
    }
}
