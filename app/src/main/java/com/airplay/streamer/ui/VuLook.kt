package com.airplay.streamer.ui

/** How the level meter is drawn; [OFF] hides it. */
enum class VuLook(val label: String) {
    BARS("bars"),
    NEEDLE("needle"),
    TALL("tall bars"),
    OFF("off");

    companion object {
        /** An unknown or missing stored name falls back to the default look. */
        fun parse(name: String?): VuLook = entries.firstOrNull { it.name == name } ?: BARS
    }
}
