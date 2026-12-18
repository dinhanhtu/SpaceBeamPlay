package com.airplay.streamer.service

import android.content.Context
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.airplay.streamer.R

/**
 * Xiaomi HyperOS 3 "Super Island": the streaming notification carries an extra JSON param that
 * the system turns into an island. Xiaomi enables it per package (mail to mipush-permission@),
 * so every step is gated on the system's own answer and other phones get the plain notification.
 */
object FocusIsland {
    private const val PARAM = "miui.focus.param"
    private const val PICS = "miui.focus.pics"
    private const val PIC = "miui.focus.pic_speaker"
    private const val PERMISSION_TTL_MS = 60_000L

    private var permissionAt = -PERMISSION_TTL_MS
    private var permission = false

    fun apply(context: Context, builder: NotificationCompat.Builder, title: String, text: String) {
        if (!available(context)) return
        val pics = Bundle().apply { putParcelable(PIC, Icon.createWithResource(context, R.drawable.ic_speaker)) }
        builder.addExtras(Bundle().apply { putBundle(PICS, pics) })
        builder.extras.putString(PARAM, params(title, text))
    }

    /** The permission query is a cross-process call, so it is cached; the protocol read is cheap and goes first. */
    private fun available(context: Context): Boolean {
        val protocol = Settings.System.getInt(context.contentResolver, "notification_focus_protocol", 0)
        if (protocol < 3) return false
        val now = SystemClock.elapsedRealtime()
        if (now - permissionAt >= PERMISSION_TTL_MS) {
            permission = hasFocusPermission(context)
            permissionAt = now
        }
        return permission
    }

    private fun hasFocusPermission(context: Context): Boolean = try {
        val extras = Bundle().apply { putString("package", context.packageName) }
        context.contentResolver
            .call(Uri.parse("content://miui.statusbar.notification.public"), "canShowFocus", null, extras)
            ?.getBoolean("canShowFocus", false) ?: false
    } catch (_: Exception) {
        false
    }

    /** Hand-built: org.json is a stub in unit tests, and only two strings vary. */
    internal fun params(title: String, text: String): String {
        val t = escape(title)
        val c = escape(text)
        val pic = """{"type":1,"pic":"$PIC"}"""
        return """{"param_v2":{"protocol":1,"business":"airplay","updatable":true,""" +
            """"islandFirstFloat":false,"enableFloat":false,"ticker":"$t","aodTitle":"$t",""" +
            """"param_island":{"islandProperty":1,""" +
            """"bigIslandArea":{"imageTextInfoLeft":{"type":1,"picInfo":$pic,"textInfo":{"title":"$t"}}},""" +
            """"smallIslandArea":{"picInfo":$pic}},""" +
            """"baseInfo":{"type":1,"title":"$t","content":"$c"}}}"""
    }

    internal fun escape(s: String): String = buildString {
        for (ch in s) when {
            ch == '"' -> append("\\\"")
            ch == '\\' -> append("\\\\")
            ch < ' ' -> append("\\u%04x".format(ch.code))
            else -> append(ch)
        }
    }
}
