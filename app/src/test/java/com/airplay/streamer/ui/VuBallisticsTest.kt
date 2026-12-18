package com.airplay.streamer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VuBallisticsTest {
    @Test fun fullScaleIsZeroDbHalfIsMinusSixAndSilenceSitsOnTheFloor() {
        assertEquals(0f, Vu.db(1f), 0f)
        assertEquals(-6.02f, Vu.db(0.5f), 0.01f)
        assertEquals(Vu.FLOOR_DB, Vu.db(0f), 0f)
        assertEquals(Vu.FLOOR_DB, Vu.db(1e-6f), 0f)
        assertEquals(0f, Vu.fraction(Vu.FLOOR_DB), 0f)
        assertEquals(1f, Vu.fraction(6f), 0f)
    }

    @Test fun aBarRisesAtOnceAndSinksAtAFixedRateButNeverBelowTheSignal() {
        val c = Vu.Channel()
        c.step(-12f, -6f, 100)
        assertEquals(-12f, c.level, 0f)
        c.step(Vu.FLOOR_DB, Vu.FLOOR_DB, 500)
        assertEquals(-30f, c.level, 1e-4f)
        c.step(-40f, -40f, 10_000)
        assertEquals(-40f, c.level, 0f)
    }

    @Test fun aPeakIsHeldThenSinksSlowerThanTheBar() {
        val c = Vu.Channel()
        c.step(-30f, -3f, 100)
        c.step(Vu.FLOOR_DB, Vu.FLOOR_DB, 1000)
        assertEquals(-3f, c.peak, 0f)
        c.step(Vu.FLOOR_DB, Vu.FLOOR_DB, 400)
        c.step(Vu.FLOOR_DB, Vu.FLOOR_DB, 1000)
        assertTrue("peak ${c.peak}", c.peak < -3f && c.peak > c.level)
    }

    @Test fun aLouderPeakRestartsTheHold() {
        val c = Vu.Channel()
        c.step(-30f, -10f, 100)
        c.step(-30f, -2f, 1000)
        c.step(-30f, Vu.FLOOR_DB, 1000)
        assertEquals(-2f, c.peak, 0f)
    }

    @Test fun aChannelThatSettledOnTheFloorIsAtRest() {
        val c = Vu.Channel()
        assertTrue(c.atRest)
        c.step(-20f, -20f, 10)
        assertTrue(!c.atRest)
    }

    @Test fun unknownStoredLookFallsBackToBars() {
        assertEquals(VuLook.BARS, VuLook.parse(null))
        assertEquals(VuLook.BARS, VuLook.parse("sparkles"))
        assertEquals(VuLook.OFF, VuLook.parse("OFF"))
    }
}
