package com.airplay.streamer.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class EdgeSnapTest {
    @Test fun nearStartEdgePullsToMargin() = assertEquals(8, EdgeSnap.snap(30, 400, 1080, 60, 8))

    @Test fun nearFarEdgePullsToMarginFromFarSide() = assertEquals(672, EdgeSnap.snap(640, 400, 1080, 60, 8))

    @Test fun middleStaysPut() = assertEquals(340, EdgeSnap.snap(340, 400, 1080, 60, 8))

    @Test fun justOutsideThresholdStaysPut() = assertEquals(69, EdgeSnap.snap(69, 400, 1080, 60, 8))

    @Test fun windowWiderThanScreenStaysOnTheStartEdge() = assertEquals(8, EdgeSnap.snap(0, 1200, 1080, 60, 8))
}
