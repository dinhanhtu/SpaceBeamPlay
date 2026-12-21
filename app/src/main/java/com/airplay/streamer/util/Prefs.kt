package com.airplay.streamer.util

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import com.airplay.streamer.ui.DotField
import com.airplay.streamer.ui.VuLook
import com.airplay.streamer.ui.VuTheme

/** Typed access to user settings (shared by activities, the service, the tile and the router). */
class Prefs(context: Context) {
    private val app = context.applicationContext
    val raw: SharedPreferences = app.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    private val secrets = SecretStore(app.getSharedPreferences("airplay_secrets", Context.MODE_PRIVATE))

    var latencyMs: Int
        get() = raw.getInt("latency_ms", 1000)
        set(v) = raw.edit().putInt("latency_ms", v).apply()

    /** Tone trims in dB (-10..10) applied to the whole stream: sub bass, mid, super treble. */
    var toneBass: Int
        get() = raw.getInt("tone_bass", 0)
        set(v) = raw.edit().putInt("tone_bass", v).apply()
    var toneMid: Int
        get() = raw.getInt("tone_mid", 0)
        set(v) = raw.edit().putInt("tone_mid", v).apply()
    var toneTreble: Int
        get() = raw.getInt("tone_treble", 0)
        set(v) = raw.edit().putInt("tone_treble", v).apply()

    /** Send uncompressed PCM instead of ALAC (more bandwidth, zero encode cost). */
    var preferPcm: Boolean
        get() = raw.getBoolean("prefer_pcm", false)
        set(v) = raw.edit().putBoolean("prefer_pcm", v).apply()

    /** Use AirPlay 2 even when the device also offers AirPlay 1. */
    var preferAirPlay2: Boolean
        get() = raw.getBoolean("prefer_airplay2", false)
        set(v) = raw.edit().putBoolean("prefer_airplay2", v).apply()

    /** Mute the phone's own speaker while streaming (capture is pre-volume, so the stream is unaffected). */
    var silencePhone: Boolean
        get() = raw.getBoolean("silence_phone", true)
        set(v) = raw.edit().putBoolean("silence_phone", v).apply()

    /** Hardware volume keys control the speakers while streaming. */
    var volumeKeysControlSpeakers: Boolean
        get() = raw.getBoolean("volume_keys_speakers", true)
        set(v) = raw.edit().putBoolean("volume_keys_speakers", v).apply()

    /** Stop streaming after this many minutes of silence (0 = never). */
    var autoStopMinutes: Int
        get() = raw.getInt("auto_stop_minutes", 15)
        set(v) = raw.edit().putInt("auto_stop_minutes", v).apply()

    /** Also stream game audio (USAGE_GAME); off keeps game sounds on the phone. */
    var includeGames: Boolean
        get() = raw.getBoolean("include_games", true)
        set(v) = raw.edit().putBoolean("include_games", v).apply()

    /** AudioAttributes usages that go to the speakers. */
    val captureUsages: IntArray
        get() = buildList {
            add(android.media.AudioAttributes.USAGE_MEDIA)
            add(android.media.AudioAttributes.USAGE_UNKNOWN)
            if (includeGames) add(android.media.AudioAttributes.USAGE_GAME)
        }.toIntArray()

    var sendMetadata: Boolean
        get() = raw.getBoolean("send_metadata", true)
        set(v) = raw.edit().putBoolean("send_metadata", v).apply()

    /** Start streaming to the last speakers automatically when any app starts playing. */
    var autoPlay: Boolean
        get() = raw.getBoolean("auto_play", false)
        set(v) = raw.edit().putBoolean("auto_play", v).apply()

    /** Auto-play is paused until this time (set when the user stops streaming by hand). */
    var autoPlaySuppressedUntil: Long
        get() = raw.getLong("auto_play_suppressed_until", 0)
        set(v) = raw.edit().putLong("auto_play_suppressed_until", v).apply()

    var autoConnect: Boolean
        get() = raw.getBoolean("auto_connect", false)
        set(v) = raw.edit().putBoolean("auto_connect", v).apply()

    /** Backdrop animation of the speaker list: a style index, [DotField.CYCLE] or [DotField.OFF]. */
    var dotStyle: Int
        get() = DotField.normalize(raw.getInt("dot_style", DotField.CYCLE))
        set(v) = raw.edit().putInt("dot_style", v).apply()

    var vuLook: VuLook
        get() = VuLook.parse(raw.getString("vu_look", null))
        set(v) = raw.edit().putString("vu_look", v.name).apply()

    var vuTheme: VuTheme
        get() = VuTheme.parse(raw.getString("vu_theme", null))
        set(v) = raw.edit().putString("vu_theme", v.name).apply()

    /** Show the level meter in a window over other apps while streaming. */
    var floatMeter: Boolean
        get() = raw.getBoolean("float_meter", false)
        set(v) = raw.edit().putBoolean("float_meter", v).apply()

    var floatX: Int
        get() = raw.getInt("float_x", -1)
        set(v) = raw.edit().putInt("float_x", v).apply()

    var floatY: Int
        get() = raw.getInt("float_y", -1)
        set(v) = raw.edit().putInt("float_y", v).apply()

    var floatZoom: Float
        get() = raw.getFloat("float_zoom", 1f)
        set(v) = raw.edit().putFloat("float_zoom", v).apply()

    var floatOpacity: Float
        get() = raw.getFloat("float_opacity", 0.75f)
        set(v) = raw.edit().putFloat("float_opacity", v).apply()

    var keepScreenOn: Boolean
        get() = raw.getBoolean("keep_screen_on", false)
        set(v) = raw.edit().putBoolean("keep_screen_on", v).apply()

    var showNowPlaying: Boolean
        get() = raw.getBoolean("show_now_playing", true)
        set(v) = raw.edit().putBoolean("show_now_playing", v).apply()

    /** List AirPlay speakers in the system Output Switcher of whatever app is playing. */
    var systemSwitcher: Boolean
        get() = raw.getBoolean("system_switcher", true)
        set(v) = raw.edit().putBoolean("system_switcher", v).apply()

    /** Let other apps (Home Assistant, Tasker, adb) start/stop streaming and set volume (issue #13). */
    var externalControl: Boolean
        get() = raw.getBoolean("external_control", false)
        set(v) = raw.edit().putBoolean("external_control", v).apply()

    /** AirPlay 2 timing protocol (auto = PTP only where NTP is known not to work). */
    var clockMode: com.airplay.streamer.engine.ClockMode
        get() = runCatching { com.airplay.streamer.engine.ClockMode.valueOf(raw.getString("clock_mode", null) ?: "AUTO") }
            .getOrDefault(com.airplay.streamer.engine.ClockMode.AUTO)
        set(v) = raw.edit().putString("clock_mode", v.name).apply()

    var debugLogServer: Boolean
        get() = raw.getBoolean("debug_mode", false)
        set(v) = raw.edit().putBoolean("debug_mode", v).apply()

    /** Identities of the speakers used last time (for auto-connect / one-tap reconnect). */
    var lastSpeakers: Set<String>
        get() = raw.getStringSet("last_speakers", emptySet()) ?: emptySet()
        set(v) = raw.edit().putStringSet("last_speakers", v).apply()

    /** Recently used multi-speaker groups (most recent first), each "id1,id2|label". */
    var recentGroups: List<Pair<Set<String>, String>>
        get() = (raw.getString("recent_groups", "") ?: "").split("\n").filter { it.contains("|") }.map {
            it.substringBefore("|").split(",").toSet() to it.substringAfter("|")
        }
        set(v) = raw.edit().putString("recent_groups", v.take(3).joinToString("\n") { (ids, label) ->
            ids.joinToString(",") + "|" + label
        }).apply()

    fun rememberGroup(ids: Set<String>, label: String) {
        if (ids.size < 2) return
        recentGroups = listOf(ids to label) + recentGroups.filterNot { it.first == ids }
    }

    /** Manually added speakers ("host:port"), kept across restarts. */
    var manualSpeakers: Set<String>
        get() = raw.getStringSet("manual_speakers", emptySet()) ?: emptySet()
        set(v) = raw.edit().putStringSet("manual_speakers", v).apply()

    fun speakerVolume(identity: String): Float = raw.getFloat("vol_$identity", 0.6f)
    fun setSpeakerVolume(identity: String, v: Float) = raw.edit().putFloat("vol_$identity", v).apply()

    fun speakerOffsetMs(identity: String): Int = raw.getInt("offset_$identity", 0)
    fun setSpeakerOffsetMs(identity: String, ms: Int) = raw.edit().putInt("offset_$identity", ms).apply()

    /** Per-speaker protocol choice (null = automatic). */
    fun transportOverride(identity: String): com.airplay.streamer.engine.Transport? =
        raw.getString("transport_$identity", null)?.let { runCatching { com.airplay.streamer.engine.Transport.valueOf(it) }.getOrNull() }
    fun setTransportOverride(identity: String, t: com.airplay.streamer.engine.Transport?) =
        raw.edit().apply { if (t == null) remove("transport_$identity") else putString("transport_$identity", t.name) }.apply()

    fun password(identity: String): String? = secrets.get("pw_$identity")
    fun setPassword(identity: String, password: String?) =
        if (password == null) secrets.remove("pw_$identity") else secrets.put("pw_$identity", password)

    /** Shared secret the debug log server demands (`?t=<token>`), created on first use. */
    val logToken: String
        get() = secrets.get("log_token") ?: ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
            .joinToString("") { "%02x".format(it) }.also { secrets.put("log_token", it) }

    /** Long-term AirPlay 2 pairings (HAP), per receiver. */
    val hapStore = object : com.airplay.streamer.airplay2.HapCredentialStore {
        override fun load(identity: String) =
            com.airplay.streamer.airplay2.HapCredentials.parse(secrets.get("hap_$identity"))
        override fun save(identity: String, credentials: com.airplay.streamer.airplay2.HapCredentials) =
            secrets.put("hap_$identity", credentials.serialize())
        override fun clear(identity: String) = secrets.remove("hap_$identity")
    }

    /** Custom name shown on receivers; empty = automatic. */
    var customSenderName: String
        get() = raw.getString("sender_name", "") ?: ""
        set(v) = raw.edit().putString("sender_name", v.trim()).apply()

    /**
     * Name shown on receivers ("… would like to AirPlay"): the user's choice, else the phone's
     * device name — unless that is just the model code (MIUI), then the marketing name.
     */
    val senderName: String
        get() {
            customSenderName.takeIf { it.isNotBlank() }?.let { return it }
            val deviceName = Settings.Global.getString(app.contentResolver, Settings.Global.DEVICE_NAME)
            if (!deviceName.isNullOrBlank() && deviceName != Build.MODEL) return deviceName
            systemProperty("ro.product.marketname")?.let { return it }
            systemProperty("ro.product.vendor.marketname")?.let { return it }
            return "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
        }

    private fun systemProperty(key: String): String? = try {
        @Suppress("PrivateApi")
        val sp = Class.forName("android.os.SystemProperties")
        (sp.getMethod("get", String::class.java).invoke(null, key) as String).takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        null
    }

    companion object {
        const val NAME = "airplay_prefs"
        const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

        /**
         * Android 17+ blocks mDNS/LAN access without ACCESS_LOCAL_NETWORK (enforced even for
         * older target SDKs). True if this OS has the permission and it isn't granted yet.
         */
        fun needsLocalNetworkPermission(context: Context): Boolean {
            val exists = runCatching { context.packageManager.getPermissionInfo(LOCAL_NETWORK, 0) }.isSuccess
            return exists && context.checkSelfPermission(LOCAL_NETWORK) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }
}
