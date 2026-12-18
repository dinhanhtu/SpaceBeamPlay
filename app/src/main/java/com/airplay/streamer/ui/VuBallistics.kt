package com.airplay.streamer.ui

import kotlin.math.log10
import kotlin.math.max

/** The meter's scale and motion; pure so it is tested without a screen. */
object Vu {
    const val FLOOR_DB = -48f
    /** Green up to here, amber up to [RED_DB], red above. */
    const val AMBER_DB = -18f
    const val RED_DB = -6f

    const val FALL_DB_S = 36f
    private const val PEAK_HOLD_MS = 1200L
    private const val PEAK_FALL_DB_S = 18f

    /** Linear 0..1 of full scale to dB, never below the floor. */
    fun db(linear: Float): Float = if (linear <= 0f) FLOOR_DB else max(20f * log10(linear), FLOOR_DB)

    /** 0 at the floor, 1 at full scale. */
    fun fraction(db: Float): Float = ((db - FLOOR_DB) / -FLOOR_DB).coerceIn(0f, 1f)

    /** One channel as drawn, in dB: the bar and the held peak. */
    class Channel(private val fallDbS: Float = FALL_DB_S) {
        var level = FLOOR_DB
            private set
        var peak = FLOOR_DB
            private set
        private var holdMs = 0L

        /** The bar rises at once and sinks at a fixed rate; the peak is held, then sinks slower. */
        fun step(rmsDb: Float, peakDb: Float, dtMs: Long) {
            val dt = dtMs / 1000f
            level = if (rmsDb >= level) rmsDb else max(level - fallDbS * dt, rmsDb)
            if (peakDb >= peak) {
                peak = peakDb
                holdMs = PEAK_HOLD_MS
            } else if (holdMs > 0) {
                holdMs = max(0L, holdMs - dtMs)
            } else {
                peak = max(peak - PEAK_FALL_DB_S * dt, FLOOR_DB)
            }
            peak = max(peak, level)
        }

        val atRest: Boolean get() = level <= FLOOR_DB && peak <= FLOOR_DB
    }
}
