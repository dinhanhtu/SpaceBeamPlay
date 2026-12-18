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
    private val left = Vu.Channel(FALL_DB_S)
    private val right = Vu.Channel(FALL_DB_S)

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
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rowH = (HEIGHT - 3 * MARGIN) / 2f
        val segW = (WIDTH - 2 * MARGIN - (SEGMENTS - 1) * GAP) / SEGMENTS
        for ((row, level) in listOf(levelL, levelR).withIndex()) {
            val y = MARGIN + row * (rowH + MARGIN)
            val lit = litSegments(level)
            for (i in 0 until SEGMENTS) {
                val x = MARGIN + i * (segW + GAP)
                paint.color = if (i < lit) segmentColor(i) else UNLIT
                c.drawRoundRect(RectF(x, y, x + segW, y + rowH), 1.5f, 1.5f, paint)
            }
        }
        return bmp
    }

    internal companion object {
        const val PERIOD_MS = 250L
        // Fine steps and a slow fall: a post is the only frame the island gets, so this keeps
        // the jumps between frames small.
        const val SEGMENTS = 16
        private const val FALL_DB_S = 14f
        // Bars lie flat (left over right). The island scales a picture to fit its icon slot, so a
        // square one gets the tallest bars; a wide one would just shrink.
        private const val WIDTH = 96
        private const val HEIGHT = 96
        private const val MARGIN = 4f
        private const val GAP = 1.5f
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
