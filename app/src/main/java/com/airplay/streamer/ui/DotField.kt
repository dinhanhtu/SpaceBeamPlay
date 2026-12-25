package com.airplay.streamer.ui

import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The six animations of dotmatrix (github.com/dinhanhtu/dotmatrix, same author) sampled per dot.
 * Positions are in virtual px where one dot sits every [PITCH], so the look does not depend on
 * the screen density; the view only scales them.
 */
object DotField {
    const val PITCH = 16f
    const val STYLES = 6
    const val PERIOD_SEC = 30f
    const val FADE_SEC = 3f

    /** Backdrop mode besides a fixed style index (0 until [STYLES]). */
    const val OFF = -1
    const val CYCLE = -2

    val NAMES = arrayOf("aurora", "ripple", "rain", "plasma", "stars", "radar")

    /** Odd rows sit half a pitch to the right, as in dotmatrix's hex grid; 0 or 0.5 in pitches. */
    fun stagger(row: Int): Float = if (row and 1 == 1) 0.5f else 0f

    /** Dots per row so the shifted odd rows still end inside [width]. */
    fun columnsFor(width: Float, pitch: Float): Int = max(1, floor(width / pitch - 0.5f).toInt())

    /** A stored value from an older or newer build may not name a style we have. */
    fun normalize(mode: Int): Int = if (mode == OFF || mode in 0 until STYLES) mode else CYCLE

    /** Style playing at [elapsed]; the one fading out is the previous index. */
    fun styleAt(first: Int, elapsed: Float): Int = (first + floor(elapsed / PERIOD_SEC).toInt()) % STYLES

    /** 0 = still the previous style, 1 = fully the current one. The very first style needs no fade. */
    fun blendAt(elapsed: Float): Float {
        if (elapsed < PERIOD_SEC) return 1f
        return clamp((elapsed % PERIOD_SEC) / FADE_SEC, 0f, 1f)
    }

    /** Writes glow (0..1, how lit the dot is) to out[0] and tint (0..1, accent vs second colour) to out[1]. */
    fun sample(style: Int, t: Float, px: Float, py: Float, resx: Float, resy: Float, out: FloatArray) {
        val qx = px / resx
        val qy = py / resy
        val mx = resx * 0.5f
        val my = resy * 0.5f
        when (style) {
            0 -> { // aurora: two slow ribbons
                val m1 = 0.55f + 0.45f * sin(qx * 2.1f + t * 0.21f)
                val m2 = 0.55f + 0.45f * sin(qx * 1.7f - t * 0.17f + 2.0f)
                val a1 = ribbon(t, qx, qy, 0.36f, 0.12f, 3.0f, 0.17f, 0.13f) * m1
                val a2 = ribbon(t, qx, qy, 0.64f, 0.10f, 2.4f, -0.13f, 0.16f) * m2
                val a = a1 + a2
                out[0] = clamp(a, 0f, 1f)
                out[1] = clamp(a2 / max(a, 0.001f), 0f, 1f)
            }
            1 -> { // ripple: rings travelling from the centre to the rim
                val d = dist(px - mx, py - my)
                val maxr = dist(mx, my)
                val u = fract((t * 150f - d) / 380f)
                var g = exp(-u * 5f)
                g *= 0.3f + 0.7f * smoothstep(90f, 280f, d)
                g *= 1f - smoothstep(0.65f * maxr, 1.02f * maxr, d)
                out[0] = clamp(g, 0f, 1f)
                out[1] = 0f
            }
            2 -> { // rain: columns of falling dots with fading tails
                val c = floor(px / PITCH)
                val h1 = hash2(c, 1f)
                val h2 = hash2(c, 7f)
                val len = resy * 1.5f
                val head = (t * (110f + 230f * h1) + h2 * len) % len
                var behind = head - py
                if (behind < 0f) behind += len
                val tail = exp(-behind / (resy * (0.10f + 0.12f * h1)))
                val tip = exp(-behind / (PITCH * 1.5f))
                out[0] = if (h2 >= 0.25f) clamp(tail * 0.8f + tip, 0f, 1f) else 0f
                out[1] = if (h1 >= 0.72f) 1f else 0f
            }
            3 -> { // plasma: interfering sine waves
                val d = dist(px - mx, py - my)
                val v = sin(px * 0.010f + t * 0.6f) + sin(py * 0.012f - t * 0.5f) +
                    sin((px + py) * 0.008f + t * 0.4f) + sin(d * 0.015f - t * 0.7f)
                val n = v * 0.125f + 0.5f
                out[0] = clamp(n * n * 2.4f, 0f, 1f)
                out[1] = clamp(0.5f + 0.5f * sin(v * 1.5f), 0f, 1f)
            }
            4 -> { // stars: dots twinkling on their own clocks
                val h = hash2(floor(px / PITCH), floor(py / PITCH))
                val s = 0.5f + 0.5f * sin(t * (0.4f + 1.6f * h) + h * 40f)
                val s2 = s * s
                val s5 = s2 * s2 * s
                out[0] = if (h >= 0.55f) s5 * s5 else 0f
                out[1] = if (h >= 0.93f) 1f else 0f
            }
            else -> { // radar: a sweeping beam over faint range rings
                val d = dist(px - mx, py - my)
                val r = 0.48f * resy
                val ang = atan2(py - my, px - mx)
                val sweep = fract(ang / 6.2831853f - t * 0.10f)
                val gate = 1f - smoothstep(0.9f * r, r, d)
                val beam = exp(-sweep * 7f) * gate
                val rings = smoothstep(0.88f, 1f, fract(d / 180f)) * (if (d < r) 1f else 0f) * 0.45f
                out[0] = clamp(beam + rings, 0f, 1f)
                out[1] = 0f
            }
        }
    }

    private fun ribbon(t: Float, qx: Float, qy: Float, y0: Float, amp: Float, k: Float, speed: Float, width: Float): Float {
        val centre = y0 + amp * sin(qx * k + t * speed) + 0.4f * amp * sin(qx * k * 2.3f - t * speed * 1.7f)
        val d = (qy - centre) / width
        return exp(-d * d)
    }

    private fun clamp(x: Float, lo: Float, hi: Float) = min(max(x, lo), hi)
    private fun fract(x: Float) = x - floor(x)
    private fun dist(dx: Float, dy: Float) = sqrt(dx * dx + dy * dy)
    private fun hash2(x: Float, y: Float) = fract(sin(x * 127.1f + y * 311.7f) * 43758.5453f)

    private fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        val t = clamp((x - e0) / (e1 - e0), 0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
