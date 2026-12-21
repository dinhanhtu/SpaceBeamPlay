package com.airplay.streamer.audio

import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToneEqTest {
    private val packetBytes = 352 * 4

    /** Gain in dB the filter gives a stereo sine, measured over the second half of one second. */
    private fun gainDb(eq: ToneEq, freq: Double): Double {
        val frames = 44100
        val pcm = ByteArray(frames * 4)
        for (n in 0 until frames) {
            val v = (8000 * sin(2 * PI * freq * n / 44100)).roundToInt()
            for (ch in 0..1) {
                pcm[n * 4 + ch * 2] = v.toByte()
                pcm[n * 4 + ch * 2 + 1] = (v shr 8).toByte()
            }
        }
        val input = pcm.copyOf()
        for (start in 0 until pcm.size step packetBytes) {
            val end = minOf(start + packetBytes, pcm.size)
            val packet = pcm.copyOfRange(start, end)
            eq.process(packet, false)
            packet.copyInto(pcm, start)
        }
        return 20 * log10(rms(pcm) / rms(input))
    }

    private fun rms(pcm: ByteArray): Double {
        var sum = 0.0
        var count = 0
        var i = pcm.size / 2
        i -= i % 4
        while (i + 1 < pcm.size) {
            val s = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xFF)).toShort().toInt()
            sum += s.toDouble() * s
            count++
            i += 2
        }
        return sqrt(sum / count)
    }

    private fun eq(bass: Int, mid: Int, treble: Int) = ToneEq().apply { set(bass, mid, treble) }

    @Test fun noTrimLeavesEveryByteAlone() {
        val pcm = ByteArray(packetBytes) { (it * 37).toByte() }
        val before = pcm.copyOf()
        ToneEq().process(pcm, false)
        assertArrayEquals(before, pcm)
    }

    @Test fun subBassBoostLiftsTheLowEndOverTheRest() {
        val f = eq(6, 0, 0)
        val low = gainDb(f, 50.0)
        val rest = gainDb(eq(6, 0, 0), 2000.0)
        assertEquals(6.0, low - rest, 0.8)
    }

    @Test fun midBoostLiftsItsSpanAndNotTheEnds() {
        val mid = gainDb(eq(0, 6, 0), 1000.0)
        assertTrue(mid - gainDb(eq(0, 6, 0), 40.0) > 5)
        assertTrue(mid - gainDb(eq(0, 6, 0), 16000.0) > 5)
        assertTrue("250 Hz is inside the span", mid - gainDb(eq(0, 6, 0), 250.0) < 2.5)
        assertTrue("4 kHz is inside the span", mid - gainDb(eq(0, 6, 0), 4000.0) < 2.5)
    }

    @Test fun superTrebleBoostLiftsOnlyTheTop() {
        val top = gainDb(eq(0, 0, 6), 16000.0)
        assertTrue(top - gainDb(eq(0, 0, 6), 1000.0) > 5)
        assertEquals(0.0, gainDb(eq(0, 0, 6), 500.0) - gainDb(eq(0, 0, 6), 100.0), 0.3)
    }

    @Test fun aCutMovesItsBandDownAndLeavesTheRest() {
        assertEquals(-6.0, gainDb(eq(-6, 0, 0), 40.0), 0.8)
        assertEquals(0.0, gainDb(eq(-6, 0, 0), 2000.0), 0.2)
    }

    @Test fun noFrequencyEverComesOutLouderThanItWent() {
        for (f in listOf(31.0, 63.0, 125.0, 250.0, 1000.0, 4000.0, 8000.0, 16000.0)) {
            val g = gainDb(eq(10, 10, 10), f)
            assertTrue("$f Hz came out $g dB", g <= 0.2)
        }
    }

    @Test fun silenceStaysDigitalSilenceAndClearsTheTail() {
        val f = eq(10, 10, 10)
        val loud = ByteArray(packetBytes) { if (it % 4 < 2) 100 else 0 }
        f.process(loud, false)
        val silent = ByteArray(packetBytes)
        f.process(silent, true)
        assertArrayEquals(ByteArray(packetBytes), silent)
        // The tail of the loud packet is gone: a silent input stays zero in the next packet too.
        val after = ByteArray(packetBytes)
        f.process(after, false)
        assertArrayEquals(ByteArray(packetBytes), after)
    }

    @Test fun turningTheTrimBackToZeroIsExactAgain() {
        val f = eq(5, -3, 7)
        f.set(0, 0, 0)
        val pcm = ByteArray(packetBytes) { (it * 11).toByte() }
        val before = pcm.copyOf()
        f.process(pcm, false)
        assertArrayEquals(before, pcm)
    }
}
