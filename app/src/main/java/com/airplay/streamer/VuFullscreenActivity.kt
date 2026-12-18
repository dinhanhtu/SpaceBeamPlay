package com.airplay.streamer

import android.os.Bundle
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.airplay.streamer.service.AudioCaptureService
import com.airplay.streamer.ui.VuMeterView
import com.airplay.streamer.util.Prefs
import com.google.android.material.color.DynamicColors

/** The level meter on the whole screen, opened by tapping it on the main screen. Tap or Back closes. */
class VuFullscreenActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        val meter = VuMeterView(this).apply {
            expanded = true
            val prefs = Prefs(this@VuFullscreenActivity)
            look = prefs.vuLook
            theme = prefs.vuTheme
            source = { AudioCaptureService.takeLevels() }
            contentDescription = getString(R.string.vu_fullscreen_description)
            setOnClickListener { finish() }
        }
        // A margin, not padding: the lit panel is drawn by the view and must not run to the screen edge.
        setContentView(meter, ViewGroup.MarginLayoutParams(MATCH_PARENT, MATCH_PARENT).apply { setMargins(MARGIN_DP.dp, MARGIN_DP.dp, MARGIN_DP.dp, MARGIN_DP.dp) })
        // A meter is watched, not touched: keep the screen on and the system bars out of the way.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, meter).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private val Int.dp get() = (this * resources.displayMetrics.density).toInt()

    private companion object {
        const val MARGIN_DP = 24
    }
}
