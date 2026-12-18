package com.airplay.streamer.ui

/** Pulls a window position onto a screen edge when it is released close to one. */
object EdgeSnap {
    /** One axis: [pos] of a window [size] long on a [screen] long axis, [margin] kept from the edge. */
    fun snap(pos: Int, size: Int, screen: Int, threshold: Int, margin: Int): Int {
        val far = screen - size - margin
        return when {
            pos - margin <= threshold -> margin
            far - pos <= threshold -> far
            else -> pos
        }
    }
}
