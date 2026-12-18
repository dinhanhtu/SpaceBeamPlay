package com.airplay.streamer.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class LevelMeterTest {
    private fun stereo(vararg frames: Pair<Int, Int>): ByteArray {
        val out = ByteArray(frames.size * 4)
        frames.forEachIndexed { i, (l, r) ->
            out[i * 4] = l.toByte(); out[i * 4 + 1] = (l shr 8).toByte()
            out[i * 4 + 2] = r.toByte(); out[i * 4 + 3] = (r shr 8).toByte()
        }
        return out
    }

    @Test fun channelsAreMeasuredSeparately() {
        val m = LevelMeter()
        m.update(stereo(16384 to 0, -16384 to 0))
        val r = m.take()
        assertEquals(0.5f, r.peakL, 1e-6f)
        assertEquals(0f, r.peakR, 0f)
        assertEquals(0.5f, r.rmsL, 1e-6f)
    }

    @Test fun aSparseClickReadsLowerOnRmsThanOnPeak() {
        val m = LevelMeter()
        m.update(stereo(8192 to 8192, -8192 to -8192, 8192 to 8192, -8192 to -8192))
        assertEquals(0.25f, m.take().rmsR, 1e-6f)
        m.update(stereo(32767 to 0, 0 to 0, 0 to 0, 0 to 0))
        val click = m.take()
        assertEquals(0.5f, click.rmsL, 0.01f)
        assertEquals(1f, click.peakL, 0.001f)
    }

    @Test fun aPeakBetweenTwoTakesIsNotLostAndTakeStartsOver() {
        val m = LevelMeter()
        m.update(stereo(30000 to 30000))
        m.update(stereo(100 to 100))
        assertEquals(30000 / 32768f, m.take().peakL, 1e-6f)
        assertEquals(VuReading.SILENT, m.take())
    }

    @Test fun fullNegativeScaleReadsAsOne() {
        val m = LevelMeter()
        m.update(stereo(-32768 to -32768))
        assertEquals(1f, m.take().peakR, 0f)
    }
}
