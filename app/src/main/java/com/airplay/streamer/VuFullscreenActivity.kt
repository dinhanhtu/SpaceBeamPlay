package com.airplay.streamer

import android.os.Bundle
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
            look = Prefs(this@VuFullscreenActivity).vuLook
            source = { AudioCaptureService.takeLevels() }
            contentDescription = getString(R.string.vu_fullscreen_description)
            setOnClickListener { finish() }
            setPadding(PAD_DP.dp, PAD_DP.dp, PAD_DP.dp, PAD_DP.dp)
        }
        setContentView(meter)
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
        const val PAD_DP = 24
    }
}
