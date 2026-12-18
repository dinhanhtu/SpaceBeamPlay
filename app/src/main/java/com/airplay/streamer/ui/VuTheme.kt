package com.airplay.streamer.ui

import androidx.annotation.ColorInt

/**
 * The meter's face. [APP] draws straight on the screen; the lamp faces paint a panel like an old
 * studio VU meter lit from behind by a bulb: bright in the middle, falling off to the edges.
 * [glow] is the bulb's colour at the centre, [edge] the vignette, [ink] the scale and needle.
 */
enum class VuTheme(
    val label: String,
    @ColorInt val glow: Int = 0,
    @ColorInt val edge: Int = 0,
    @ColorInt val ink: Int = 0,
) {
    APP("follow the app"),
    LAMP_LIGHT("light lamp", glow = 0xFFFFF0BF.toInt(), edge = 0xFFD2AE63.toInt(), ink = 0xFF2A2018.toInt()),
    LAMP_DARK("dark lamp", glow = 0xFF5A3A16.toInt(), edge = 0xFF140D08.toInt(), ink = 0xFFFFD79A.toInt());

    val lit get() = this != APP

    companion object {
        /** An unknown or missing stored name falls back to the app's own colours. */
        fun parse(name: String?): VuTheme = entries.firstOrNull { it.name == name } ?: APP
    }
}
