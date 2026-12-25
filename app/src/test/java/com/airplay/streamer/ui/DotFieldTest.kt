package com.airplay.streamer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DotFieldTest {
    @Test fun everyStyleStaysInColourRangeOverTime() {
        val out = FloatArray(2)
        for (style in 0 until DotField.STYLES) {
            for (t in listOf(0f, 7.3f, 91f, 1234.5f)) {
                for (gy in 0 until 30) for (gx in 0 until 24) {
                    DotField.sample(style, t, (gx + 0.5f) * 16f, (gy + 0.5f) * 16f, 24 * 16f, 30 * 16f, out)
                    // blendARGB with a fraction outside 0..1 would wrap channels into garish colours.
                    assertTrue("style $style glow ${out[0]}", out[0] in 0f..1f)
                    assertTrue("style $style tint ${out[1]}", out[1] in 0f..1f)
                }
            }
        }
    }

    @Test fun firstStyleShowsWithoutAFade() {
        assertEquals(1f, DotField.blendAt(0f), 0f)
        assertEquals(1f, DotField.blendAt(29.9f), 0f)
    }

    @Test fun switchFadesInOverThreeSecondsThenHolds() {
        assertEquals(0f, DotField.blendAt(30f), 0.001f)
        assertEquals(0.5f, DotField.blendAt(31.5f), 0.001f)
        assertEquals(1f, DotField.blendAt(33f), 0.001f)
        assertEquals(1f, DotField.blendAt(59f), 0.001f)
        assertEquals(0f, DotField.blendAt(60f), 0.001f)
    }

    @Test fun normalizeKeepsKnownModesAndFallsBackToCycle() {
        assertEquals(DotField.OFF, DotField.normalize(DotField.OFF))
        assertEquals(DotField.CYCLE, DotField.normalize(DotField.CYCLE))
        assertEquals(5, DotField.normalize(5))
        assertEquals(DotField.CYCLE, DotField.normalize(6))
        assertEquals(DotField.CYCLE, DotField.normalize(-7))
    }

    @Test fun oddRowsShiftHalfAPitchAndStillFitTheWidth() {
        assertEquals(0f, DotField.stagger(0), 0f)
        assertEquals(0.5f, DotField.stagger(1), 0f)
        for (w in listOf(1f, 20f, 100f, 361f, 1080f)) {
            val cols = DotField.columnsFor(w, 20f)
            assertTrue("at least one dot at width $w", cols >= 1)
            // The right-most dot of a shifted row, centred in its cell, must not pass the edge.
            if (w >= 40f) assertTrue("width $w cols $cols", (cols + 0.5f) * 20f <= w)
        }
    }

    @Test fun everyStyleHasAName() {
        assertEquals(DotField.STYLES, DotField.NAMES.size)
    }

    @Test fun stylesAdvanceOnePerPeriodAndWrap() {
        assertEquals(4, DotField.styleAt(4, 0f))
        assertEquals(5, DotField.styleAt(4, 30f))
        assertEquals(0, DotField.styleAt(4, 60f))
    }
}
