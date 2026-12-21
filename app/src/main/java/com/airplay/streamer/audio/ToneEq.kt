package com.airplay.streamer.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/**
 * Sub-bass, mid and super-treble trim for the stream: three biquads (low shelf, wide bell,
 * high shelf) run in place on the captured PCM, so every speaker gets the same tone from the
 * one shared encode.
 *
 * Bands (same as the Pi dashboard): sub bass 31-63 Hz, mid 250 Hz-4 kHz (half way at 125 Hz
 * and 8 kHz), super treble 16 kHz. The curve is shifted down until nothing boosts above
 * 0 dB, so a boost lowers the stream a little instead of clipping.
 *
 * The filters work sample by sample and hold no audio back: the packet count, frame
 * indexes and timestamps are untouched. Their own group delay is at most ~1.5 ms, far below
 * what an audio-to-video offset can notice.
 */
class ToneEq(private val sampleRate: Int = 44100) {
    private class Chain(val sections: Array<Biquad>, val preamp: Double)

    private class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        fun gainDb(freq: Double, rate: Int): Double {
            val w = 2 * PI * freq / rate
            val c1 = cos(w); val s1 = sin(w); val c2 = cos(2 * w); val s2 = sin(2 * w)
            val numRe = b0 + b1 * c1 + b2 * c2; val numIm = -(b1 * s1 + b2 * s2)
            val denRe = 1 + a1 * c1 + a2 * c2; val denIm = -(a1 * s1 + a2 * s2)
            return 10 * log10((numRe * numRe + numIm * numIm) / (denRe * denRe + denIm * denIm))
        }
    }

    @Volatile private var chain: Chain? = null

    // Transposed direct form II state: [section][channel][z1, z2]. Capture thread only.
    private val state = Array(SECTIONS) { Array(2) { DoubleArray(2) } }

    /** Trims in dB, each clamped to +-[MAX_DB]; all zero turns the filter off (bit-exact). */
    fun set(bassDb: Int, midDb: Int, trebleDb: Int) {
        val bass = bassDb.coerceIn(-MAX_DB, MAX_DB)
        val mid = midDb.coerceIn(-MAX_DB, MAX_DB)
        val treble = trebleDb.coerceIn(-MAX_DB, MAX_DB)
        if (bass == 0 && mid == 0 && treble == 0) {
            chain = null
            return
        }
        val sections = arrayOf(
            lowShelf(BASS_HZ, bass.toDouble()),
            bell(MID_HZ, mid.toDouble(), MID_OCTAVES),
            highShelf(TREBLE_HZ, treble.toDouble()),
        )
        var peak = 0.0
        var f = 20.0
        while (f < 20000.0) {
            peak = max(peak, sections.sumOf { it.gainDb(f, sampleRate) })
            f *= 1.05
        }
        chain = Chain(sections, 10.0.pow(-peak / 20))
    }

    /**
     * Filters [pcm] (16-bit little-endian interleaved stereo) in place. [silent] input stays
     * digital silence and clears the filter, so the auto-stop on silence still sees zeros.
     */
    fun process(pcm: ByteArray, silent: Boolean) {
        val c = chain
        if (c == null || silent) {
            for (section in state) for (ch in section) ch.fill(0.0)
            return
        }
        var i = 0
        while (i + 3 < pcm.size) {
            for (ch in 0..1) {
                val o = i + ch * 2
                var x = (((pcm[o + 1].toInt() shl 8) or (pcm[o].toInt() and 0xFF)).toShort().toInt()) * c.preamp
                for (s in c.sections.indices) {
                    val q = c.sections[s]
                    val z = state[s][ch]
                    val y = q.b0 * x + z[0]
                    z[0] = q.b1 * x - q.a1 * y + z[1]
                    z[1] = q.b2 * x - q.a2 * y
                    x = y
                }
                val out = x.roundToInt().coerceIn(-32768, 32767)
                pcm[o] = out.toByte()
                pcm[o + 1] = (out shr 8).toByte()
            }
            i += 4
        }
    }

    // RBJ audio EQ cookbook.
    private fun lowShelf(freq: Double, db: Double): Biquad {
        val a = 10.0.pow(db / 40)
        val w = 2 * PI * freq / sampleRate
        val c = cos(w)
        val s = 2 * sqrt(a) * (sin(w) / 2 * sqrt(2.0))
        val a0 = (a + 1) + (a - 1) * c + s
        return Biquad(
            a * ((a + 1) - (a - 1) * c + s) / a0,
            2 * a * ((a - 1) - (a + 1) * c) / a0,
            a * ((a + 1) - (a - 1) * c - s) / a0,
            -2 * ((a - 1) + (a + 1) * c) / a0,
            ((a + 1) + (a - 1) * c - s) / a0,
        )
    }

    private fun highShelf(freq: Double, db: Double): Biquad {
        val a = 10.0.pow(db / 40)
        val w = 2 * PI * freq / sampleRate
        val c = cos(w)
        val s = 2 * sqrt(a) * (sin(w) / 2 * sqrt(2.0))
        val a0 = (a + 1) - (a - 1) * c + s
        return Biquad(
            a * ((a + 1) + (a - 1) * c + s) / a0,
            -2 * a * ((a - 1) + (a + 1) * c) / a0,
            a * ((a + 1) + (a - 1) * c - s) / a0,
            2 * ((a - 1) - (a + 1) * c) / a0,
            ((a + 1) - (a - 1) * c - s) / a0,
        )
    }

    private fun bell(freq: Double, db: Double, octaves: Double): Biquad {
        val a = 10.0.pow(db / 40)
        val w = 2 * PI * freq / sampleRate
        val c = cos(w)
        val alpha = sin(w) * sinh(ln(2.0) / 2 * octaves * w / sin(w))
        val a0 = 1 + alpha / a
        return Biquad(
            (1 + alpha * a) / a0,
            -2 * c / a0,
            (1 - alpha * a) / a0,
            -2 * c / a0,
            (1 - alpha / a) / a0,
        )
    }

    companion object {
        const val MAX_DB = 10
        private const val SECTIONS = 3
        private const val BASS_HZ = 100.0
        private const val MID_HZ = 1000.0
        /** Half-gain points at 125 Hz and 8 kHz, so 250 Hz-4 kHz is within a dB or two of full. */
        private const val MID_OCTAVES = 6.0
        private const val TREBLE_HZ = 11000.0
    }
}
