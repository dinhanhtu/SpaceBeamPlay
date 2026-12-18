package com.airplay.streamer.engine

import kotlin.math.abs
import kotlin.math.sqrt

/** Linear levels, 0..1 of full scale, per channel. */
data class VuReading(val rmsL: Float, val rmsR: Float, val peakL: Float, val peakR: Float) {
    companion object {
        val SILENT = VuReading(0f, 0f, 0f, 0f)
    }
}

/**
 * Measures the stereo PCM the engine captures. The capture thread feeds every packet; the
 * UI drains it once per frame, so a peak between two frames is never lost and the RMS
 * covers exactly the time since the last frame.
 */
class LevelMeter {
    private val peak = IntArray(2)
    private val sumSquares = DoubleArray(2)
    private var frames = 0

    /** [pcm] is 16-bit little-endian interleaved stereo. */
    @Synchronized
    fun update(pcm: ByteArray) {
        var i = 0
        while (i + 3 < pcm.size) {
            for (ch in 0..1) {
                val o = i + ch * 2
                val s = ((pcm[o + 1].toInt() shl 8) or (pcm[o].toInt() and 0xFF)).toShort().toInt()
                val a = abs(s)
                if (a > peak[ch]) peak[ch] = a
                sumSquares[ch] += s.toDouble() * s
            }
            frames++
            i += 4
        }
    }

    /** What was measured since the previous call. */
    @Synchronized
    fun take(): VuReading {
        if (frames == 0) return VuReading.SILENT
        val r = VuReading(
            rms(sumSquares[0]), rms(sumSquares[1]),
            peak[0] / FULL_SCALE, peak[1] / FULL_SCALE,
        )
        peak.fill(0)
        sumSquares.fill(0.0)
        frames = 0
        return r
    }

    private fun rms(sum: Double) = (sqrt(sum / frames) / FULL_SCALE).toFloat()

    private companion object {
        const val FULL_SCALE = 32768f
    }
}
