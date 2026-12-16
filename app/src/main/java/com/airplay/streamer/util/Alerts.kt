package com.airplay.streamer.util

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat

/**
 * Notifications are optional: a sideloaded APK on Android 13+ is under "restricted settings",
 * which denies POST_NOTIFICATIONS until the user allows it in App info. Streaming works
 * without them; only the banners are lost, so alerts fall back to a toast.
 */
object Alerts {

    /** False when the permission is denied or the user muted the app. */
    fun notificationsEnabled(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Safe from any thread; text toasts are allowed from the background. */
    fun toast(context: Context, text: String) {
        val app = context.applicationContext
        Handler(Looper.getMainLooper()).post { Toast.makeText(app, text, Toast.LENGTH_LONG).show() }
    }
}
