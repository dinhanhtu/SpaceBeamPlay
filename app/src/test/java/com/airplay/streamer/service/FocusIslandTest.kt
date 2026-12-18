package com.airplay.streamer.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusIslandTest {
    @Test
    fun escapesQuotesBackslashesAndControlChars() {
        assertEquals("a\\\"b\\\\c\\u000ad", FocusIsland.escape("a\"b\\c\nd"))
    }

    @Test
    fun speakerNameWithQuoteKeepsParamsParseable() {
        val json = FocusIsland.params("""Kim's "Den"""", "streaming", "miui.focus.pic_speaker")
        // Unescaped quotes would end a string early; count only the unescaped ones.
        val bare = json.replace("\\\"", "").count { it == '"' }
        assertEquals(0, bare % 2)
        assertTrue(json.contains("""Kim's \"Den\""""))
    }

    @Test
    fun bothIslandSizesUseTheGivenPicture() {
        val json = FocusIsland.params("t", "c", "miui.focus.pic_meter")
        assertEquals(2, Regex("\"pic\":\"miui.focus.pic_meter\"").findAll(json).count())
    }
}
