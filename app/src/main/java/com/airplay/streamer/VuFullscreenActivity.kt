package com.airplay.streamer

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.airplay.streamer.service.AudioCaptureService
import com.airplay.streamer.ui.VuMeterView
import com.airplay.streamer.util.Prefs

/** The level meter on the whole screen, opened by tapping it on the main screen. Tap or Back closes. */
class VuFullscreenActivity : AppCompatActivity() {

    override fun onStart() {
        super.onStart()
        AudioCaptureService.suspendFloatingMeter(true)
    }

    override fun onStop() {
        AudioCaptureService.suspendFloatingMeter(false)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        val face = prefs.vuTheme
        val meter = VuMeterView(this).apply {
            expanded = true
            look = prefs.vuLook
            theme = face
            source = { AudioCaptureService.takeLevels() }
            contentDescription = getString(R.string.vu_fullscreen_description)
            setOnClickListener { finish() }
        }
        setContentView(meter)
        // Behind the panel, so no app-coloured strip shows around it (cutouts, rotation).
        if (face.lit) window.setBackgroundDrawable(ColorDrawable(face.edge))
        // A meter is watched, not touched: keep the screen on and the system bars out of the way.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, meter).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
