package com.airplay.streamer.service

import com.airplay.streamer.ui.Vu
import org.junit.Assert.assertEquals
import org.junit.Test

class IslandMeterTest {
    @Test fun silenceLightsNothing() = assertEquals(0, IslandMeter.litSegments(Vu.FLOOR_DB))

    @Test fun aQuietSignalStillShowsOneSegment() = assertEquals(1, IslandMeter.litSegments(-47f))

    @Test fun fullScaleLightsEverySegment() = assertEquals(IslandMeter.SEGMENTS, IslandMeter.litSegments(0f))

    @Test fun halfwayLightsHalf() = assertEquals(IslandMeter.SEGMENTS / 2, IslandMeter.litSegments(-24f))

    @Test fun topSegmentIsRedAndLowOnesAreGreen() {
        val red = IslandMeter.segmentColor(IslandMeter.SEGMENTS - 1)
        val green = IslandMeter.segmentColor(0)
        assertEquals(false, red == green)
        // Green must hold until the amber threshold, as in the app's own meter.
        assertEquals(green, IslandMeter.segmentColor(9))
        assertEquals(false, green == IslandMeter.segmentColor(10))
    }
}
