package com.airplay.streamer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VuThemeTest {
    @Test fun unknownOrMissingNameFallsBackToTheAppFace() {
        assertEquals(VuTheme.APP, VuTheme.parse(null))
        assertEquals(VuTheme.APP, VuTheme.parse("gone"))
    }

    @Test fun storedNamesRoundTrip() {
        for (t in VuTheme.entries) assertEquals(t, VuTheme.parse(t.name))
    }

    @Test fun onlyTheLampFacesPaintAPanel() {
        assertFalse(VuTheme.APP.lit)
        assertTrue(VuTheme.LAMP_LIGHT.lit && VuTheme.LAMP_DARK.lit)
    }
}
