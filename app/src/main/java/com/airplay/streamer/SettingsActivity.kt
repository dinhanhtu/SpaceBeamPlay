package com.airplay.streamer

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.airplay.streamer.audio.ToneEq
import com.airplay.streamer.service.AudioCaptureService
import com.airplay.streamer.service.MediaInfoTracker
import com.airplay.streamer.service.StreamController
import com.airplay.streamer.util.LogServer
import com.airplay.streamer.ui.DotField
import com.airplay.streamer.ui.VuLook
import com.airplay.streamer.ui.VuTheme
import com.airplay.streamer.util.Prefs
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    companion object {
        const val PREFS_NAME = Prefs.NAME
        const val KEY_DEBUG_MODE = "debug_mode"
        const val KEY_MANUAL_HOST = "manual_host"
    }

    private lateinit var prefs: Prefs
    private lateinit var container: LinearLayout
    private val refreshers = mutableListOf<() -> Unit>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The theme is always dark, so the bars need light icons whatever the system mode is.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContentView(R.layout.activity_settings)
        prefs = Prefs(this)
        container = findViewById(R.id.settingsContainer)
        findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener { finish() }
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.appBar)) { v, insets ->
            v.updatePadding(top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top); insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(container) { v, insets ->
            v.updatePadding(bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom + dp(32)); insets
        }
        build()
    }

    override fun onResume() {
        super.onResume()
        refreshers.forEach { it() }
    }

    private fun build() {
        section("streaming")
        slider(
            "latency", "how far behind the phone the speakers play. lower = snappier, higher = fewer dropouts on busy wi-fi. applies to the next stream.",
            0.15f, 4f, 0.05f, prefs.latencyMs / 1000f, { "%.2f s".format(it) }
        ) { prefs.latencyMs = (it * 1000).toInt() }
        switch("lossless compression (alac)", "halves wi-fi usage with no quality loss. turn off only for receivers that misbehave.", !prefs.preferPcm) { prefs.preferPcm = !it }
        switch("prefer airplay 2", "use airplay 2 for speakers that support both. airplay 1 is simpler and works with more receivers.", prefs.preferAirPlay2) { prefs.preferAirPlay2 = it }
        switch("stream game sounds", "off: games keep playing on the phone while music goes to the speakers. applies to the next stream.", prefs.includeGames) { prefs.includeGames = it }
        switch("show track info on speakers", "send song title, artist, artwork and progress to speakers with a display.", prefs.sendMetadata) { prefs.sendMetadata = it }

        section("tone")
        toneSlider("sub bass", "31-63 Hz", prefs.toneBass) { prefs.toneBass = it }
        toneSlider("mid", "250 Hz-4 kHz", prefs.toneMid) { prefs.toneMid = it }
        toneSlider("super treble", "16 kHz", prefs.toneTreble) { prefs.toneTreble = it }

        section("phone")
        switch("keep phone silent", "mute the phone's own speaker while streaming (the stream itself is unaffected).", prefs.silencePhone) { prefs.silencePhone = it }
        switch("volume buttons control speakers", "hardware volume keys and the system volume panel adjust the airplay speakers while streaming.", prefs.volumeKeysControlSpeakers) { prefs.volumeKeysControlSpeakers = it }
        slider("stop after silence", "stop streaming when nothing has played for this long, to save battery. 0 = never.", 0f, 60f, 5f, prefs.autoStopMinutes.toFloat(),
            { if (it < 1f) "never" else "${it.toInt()} min" }) { prefs.autoStopMinutes = it.toInt() }
        switch("auto-play on my speakers", "when music starts on the phone and your last speakers are on the wi-fi, stream there automatically. needs a held capture permission (see 'skip the capture prompt' below); skipped when headphones are connected.", prefs.autoPlay) { prefs.autoPlay = it }
        switch("reconnect on launch", "when the app opens, reconnect to the speakers you used last.", prefs.autoConnect) { prefs.autoConnect = it }
        switch("keep screen on while streaming", "only while the app is open.", prefs.keepScreenOn) { prefs.keepScreenOn = it }
        switch("now playing card", "show the current track and playback controls in the app.", prefs.showNowPlaying) { prefs.showNowPlaying = it }
        action("dotmatrix backdrop", { dotStyleLabel(prefs.dotStyle) }) {
            val modes = listOf(DotField.CYCLE) + DotField.NAMES.indices + DotField.OFF
            MaterialAlertDialogBuilder(this)
                .setTitle("dotmatrix backdrop")
                .setSingleChoiceItems(modes.map(::dotStyleLabel).toTypedArray(), modes.indexOf(prefs.dotStyle)) { d, i ->
                    prefs.dotStyle = modes[i]
                    d.dismiss()
                    recreate()
                }
                .show()
        }

        action("level meter", { prefs.vuLook.label }) {
            MaterialAlertDialogBuilder(this)
                .setTitle("level meter")
                .setSingleChoiceItems(VuLook.entries.map { it.label }.toTypedArray(), prefs.vuLook.ordinal) { d, i ->
                    prefs.vuLook = VuLook.entries[i]
                    AudioCaptureService.refreshFloatingMeter()
                    d.dismiss()
                    recreate()
                }
                .show()
        }

        action("meter face", { prefs.vuTheme.label }) {
            MaterialAlertDialogBuilder(this)
                .setTitle("meter face")
                .setSingleChoiceItems(VuTheme.entries.map { it.label }.toTypedArray(), prefs.vuTheme.ordinal) { d, i ->
                    prefs.vuTheme = VuTheme.entries[i]
                    AudioCaptureService.refreshFloatingMeter()
                    d.dismiss()
                    recreate()
                }
                .show()
        }

        switch("floating meter", "the level meter in a window over other apps while streaming. tap it for full screen, drag it to move, drag its corner or pinch to resize, x closes it.", prefs.floatMeter) { on ->
            if (on && !Settings.canDrawOverlays(this)) {
                // Granted on a system page; the user flips the switch again on return.
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                prefs.floatMeter = false
                recreate()
            } else {
                prefs.floatMeter = on
                AudioCaptureService.refreshFloatingMeter()
            }
        }

        slider("floating meter opacity", "lower = more see-through, so the app underneath shows. 100% = solid.", 20f, 100f, 5f, prefs.floatOpacity * 100f,
            { "${it.toInt()}%" }) { prefs.floatOpacity = it / 100f; AudioCaptureService.refreshFloatingOpacity() }

        section("system integration")
        switch("speakers in the system output switcher", "your airplay speakers appear in the media controls' output picker of any app, like bluetooth devices. hidden while headphones are connected.", prefs.systemSwitcher) { prefs.systemSwitcher = it }
        action("skip the capture prompt", {
            if (StreamController.projectionPreApproved(this)) "done — android won't ask again"
            else "one adb command from a computer, once"
        }) {
            val cmd = "adb shell appops set $packageName PROJECT_MEDIA allow"
            MaterialAlertDialogBuilder(this)
                .setTitle("skip the capture prompt")
                .setMessage("connect the phone to a computer with usb debugging on and run:\n\n$cmd\n\nandroid will then allow audio capture without asking (it survives reboots, not reinstalls).")
                .setPositiveButton("copy") { _, _ ->
                    val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("adb", cmd))
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
        action("track info access", {
            if (!MediaInfoTracker.isListenerBuilt(this)) "not included in this build"
            else if (MediaInfoTracker.hasNotificationAccess(this)) "allowed — speakers can show what's playing"
            else "not allowed — tap to allow. if android denies it: app info → ⋮ → allow restricted settings"
        }) {
            if (MediaInfoTracker.isListenerBuilt(this)) {
                MediaInfoTracker.enableListener(this)
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }
        action("battery optimisation", {
            val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
            if (pm.isIgnoringBatteryOptimizations(packageName)) "unrestricted — streams won't be killed in the background"
            else "restricted — tap to allow background streaming"
        }) {
            runCatching {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            }.onFailure { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        }
        action("quick settings tile", { "add the airplay tile: tap to reconnect your speakers, long-press to pick" }) {
            if (Build.VERSION.SDK_INT >= 33) requestTile()
            else Toast.makeText(this, "pull down quick settings → edit (pencil) → drag the airplay tile in", Toast.LENGTH_LONG).show()
        }

        action("home screen widget", { "one-tap play/stop on your usual speakers" }) {
            val awm = android.appwidget.AppWidgetManager.getInstance(this)
            if (awm.isRequestPinAppWidgetSupported) {
                awm.requestPinAppWidget(android.content.ComponentName(this, AirPlayWidget::class.java), null, null)
            } else {
                Toast.makeText(this, "long-press your home screen → widgets → SpaceBeamPlay", Toast.LENGTH_LONG).show()
            }
        }

        section("advanced")
        action("airplay 2 clock", { "${prefs.clockMode.name.lowercase()} — " + when (prefs.clockMode) {
            com.airplay.streamer.engine.ClockMode.AUTO -> "ptp for sonos and shairport-sync, ntp for the rest"
            com.airplay.streamer.engine.ClockMode.NTP -> "ntp for every airplay 2 speaker"
            com.airplay.streamer.engine.ClockMode.PTP -> "ptp for every speaker that supports it (experimental)"
        } }) {
            val modes = com.airplay.streamer.engine.ClockMode.values()
            MaterialAlertDialogBuilder(this)
                .setTitle("airplay 2 clock")
                .setSingleChoiceItems(modes.map { it.name.lowercase() }.toTypedArray(), modes.indexOf(prefs.clockMode)) { d, i ->
                    prefs.clockMode = modes[i]
                    d.dismiss()
                    recreate()
                }
                .show()
        }
        switch("allow external control", "let home assistant, tasker or adb start and stop streaming and set the volume. any app on the phone could then do this.", prefs.externalControl) { prefs.externalControl = it }
        action("external control commands", { "how to send them from home assistant, tasker or adb" }) {
            val text = """
                |broadcast (to package com.airplay.streamer) or activity actions:
                |com.airplay.streamer.action.START   device = speaker name (comma-separate several; none = last used)
                |com.airplay.streamer.action.STOP    device = optional, only those speakers
                |com.airplay.streamer.action.TOGGLE
                |com.airplay.streamer.action.SET_VOLUME   volume = 0-100, device = optional
                |
                |adb:
                |adb shell am broadcast -p com.airplay.streamer -a com.airplay.streamer.action.START --es device "Kitchen"
                |
                |send it as an activity (home assistant command_activity, or am start) so the capture prompt can show.
                |
                |results come back as a com.airplay.streamer.action.RESULT broadcast (action, success, message).
            """.trimMargin()
            MaterialAlertDialogBuilder(this)
                .setTitle("external control")
                .setMessage(text)
                .setPositiveButton("copy") { _, _ ->
                    val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("SpaceBeamPlay", text))
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
        switch("debug log server", "serve logs on port 8080, protected by a secret link. leave off unless debugging.", prefs.debugLogServer) {
            prefs.debugLogServer = it
            if (it) LogServer.start(prefs.logToken) else LogServer.stop()
        }
        action("copy log server link", { "http://<phone-ip>:8080/?t=… (or localhost after adb forward)" }) {
            val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("SpaceBeamPlay", "http://<phone-ip>:8080/?t=${prefs.logToken}"))
            Toast.makeText(this, "copied; replace <phone-ip>", Toast.LENGTH_SHORT).show()
        }
        action("name on speakers", { prefs.senderName }) { editSenderName() }
        action("share debug log", { "attach this to a github issue if something doesn't work" }) {
            val header = "SpaceBeamPlay ${BuildConfig.VERSION_NAME} · ${Build.MANUFACTURER} ${Build.MODEL} · android ${Build.VERSION.RELEASE} (sdk ${Build.VERSION.SDK_INT})\n" +
                "capture pre-approved: ${StreamController.projectionPreApproved(this)}\n\n"
            val text = header + LogServer.snapshot().joinToString("\n")
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "SpaceBeamPlay debug log")
                putExtra(Intent.EXTRA_TEXT, text.takeLast(200_000))
            }, "share debug log"))
        }
        action("add speaker manually", { "for receivers that don't show up automatically (ip:port)" }) { addManualDevice() }
        action("version", { "SpaceBeamPlay ${BuildConfig.VERSION_NAME} · airplay 1 + 2 · alac" }) {}
    }

    // ------------------------------------------------------------------ actions

    private fun requestTile() {
        if (Build.VERSION.SDK_INT < 33) return
        val sbm = getSystemService(android.app.StatusBarManager::class.java)
        sbm.requestAddTileService(
            android.content.ComponentName(this, com.airplay.streamer.service.AirPlayTileService::class.java),
            getString(R.string.tile_label),
            android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_speaker),
            mainExecutor,
        ) {}
    }

    private fun dotStyleLabel(mode: Int) = when (mode) {
        DotField.OFF -> "off"
        DotField.CYCLE -> "cycle through all"
        else -> DotField.NAMES[mode]
    }

    private fun editSenderName() {
        val input = EditText(this).apply {
            setText(prefs.customSenderName)
            hint = prefs.senderName
        }
        val frame = FrameLayout(this).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(input) }
        MaterialAlertDialogBuilder(this)
            .setTitle("name on speakers")
            .setMessage("shown by receivers that ask before playing (e.g. macs). leave empty for automatic.")
            .setView(frame)
            .setPositiveButton(R.string.ok) { _, _ ->
                prefs.customSenderName = input.text.toString()
                refreshers.forEach { it() }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun addManualDevice() {
        val input = EditText(this).apply {
            hint = getString(R.string.manual_connect_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(prefs.raw.getString(KEY_MANUAL_HOST, ""))
        }
        val frame = FrameLayout(this).apply { setPadding(dp(24), dp(8), dp(24), 0); addView(input) }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.manual_connect_title)
            .setView(frame)
            .setPositiveButton(R.string.save_manual_device) { _, _ ->
                val text = input.text.toString().trim()
                val host = text.substringBefore(":")
                val port = text.substringAfter(":", "5000").toIntOrNull() ?: 5000
                if (host.isEmpty()) return@setPositiveButton
                prefs.raw.edit()
                    .putString(KEY_MANUAL_HOST, text)
                    .putString("manual_device_host", host)
                    .putInt("manual_device_port", port)
                    .putBoolean("manual_device_pending", true)
                    .apply()
                Toast.makeText(this, "added $host:$port", Toast.LENGTH_SHORT).show()
                finish()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    // ------------------------------------------------------------------ row builders

    private fun section(title: String) {
        container.addView(TextView(this).apply {
            text = title
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge)
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary))
            setPadding(dp(24), dp(24), dp(24), dp(8))
        })
    }

    private fun row(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(24), dp(14), dp(20), dp(14))
        val ripple = android.util.TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
        setBackgroundResource(ripple.resourceId)
    }

    private fun texts(parent: LinearLayout, title: String, summary: String): TextView {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this).apply {
            text = title
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
        })
        val sum = TextView(this).apply {
            text = summary
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
        }
        col.addView(sum)
        parent.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return sum
    }

    private fun switch(title: String, summary: String, value: Boolean, onChange: (Boolean) -> Unit) {
        val r = row()
        texts(r, title, summary)
        val sw = MaterialSwitch(this).apply { isChecked = value; setOnCheckedChangeListener { _, c -> onChange(c) } }
        r.addView(sw)
        r.setOnClickListener { sw.toggle() }
        container.addView(r)
    }

    private fun action(title: String, summary: () -> String, onClick: () -> Unit) {
        val r = row()
        val sum = texts(r, title, summary())
        refreshers += { sum.text = summary() }
        r.setOnClickListener { onClick() }
        container.addView(r)
    }

    /** One tone trim in whole dB; it changes the stream that is playing as the slider moves. */
    private fun toneSlider(title: String, range: String, value: Int, set: (Int) -> Unit) {
        slider(
            title, "$range, every speaker. a boost lowers the whole stream a little so it cannot clip.",
            -ToneEq.MAX_DB.toFloat(), ToneEq.MAX_DB.toFloat(), 1f, value.toFloat(),
            { if (it == 0f) "0 dB" else "%+d dB".format(it.toInt()) },
        ) { set(it.toInt()); AudioCaptureService.refreshTone() }
    }

    private fun slider(
        title: String, summary: String, from: Float, to: Float, step: Float, value: Float,
        label: (Float) -> String, onChange: (Float) -> Unit,
    ) {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(14), dp(20), dp(4))
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        texts(head, title, summary)
        val valueText = TextView(this).apply {
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge)
            setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary))
            setPadding(dp(12), 0, 0, 0)
        }
        head.addView(valueText)
        col.addView(head)
        val sl = Slider(this).apply {
            valueFrom = from; valueTo = to; stepSize = step
            this.value = (Math.round(value / step) * step).coerceIn(from, to)
            labelBehavior = com.google.android.material.slider.LabelFormatter.LABEL_GONE
            isTickVisible = false
            addOnChangeListener { _, v, fromUser -> valueText.text = label(v); if (fromUser) onChange(v) }
        }
        valueText.text = label(sl.value)
        col.addView(sl)
        container.addView(col)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
