package com.airplay.streamer.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.provider.Settings
import com.airplay.streamer.R
import com.airplay.streamer.VuFullscreenActivity
import com.airplay.streamer.service.AudioCaptureService
import com.airplay.streamer.util.Prefs
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The level meter in a window over other apps. Tap for full screen, drag to move, drag the corner grip or pinch
 * to resize. Position and size are kept for the next session.
 */
class FloatingMeter(context: Context, private val prefs: Prefs) {
    // The service has no Material theme, which the meter needs to pick its colours.
    private val ctx = ContextThemeWrapper(context, R.style.Theme_AirPlayStreamer)
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val dp = ctx.resources.displayMetrics.density
    private val screen = ctx.resources.displayMetrics
    private val meter = VuMeterView(ctx)
    private val root = FrameLayout(ctx)
    private val lp = WindowManager.LayoutParams(
        0, 0,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }
    private var zoom = prefs.floatZoom.coerceIn(MIN_ZOOM, maxZoom())
    private var shown = false

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (shown || !Settings.canDrawOverlays(ctx) || prefs.vuLook == VuLook.OFF) return
        meter.look = prefs.vuLook
        meter.theme = prefs.vuTheme
        meter.source = { AudioCaptureService.takeLevels() }
        // The X lives in a strip above the meter, clear of the dB numbers.
        root.addView(meter, FrameLayout.LayoutParams(-1, -1).apply { topMargin = (STRIP_DP * dp).toInt() })
        root.addView(Grip(), FrameLayout.LayoutParams((GRIP_DP * dp).toInt(), (GRIP_DP * dp).toInt(), Gravity.BOTTOM or Gravity.END))
        val close = FloatingCloseButton(ctx, ctx.getString(R.string.float_meter_close))
        // Closing turns the setting off, so the meter does not come back with the next session.
        close.setOnClickListener {
            prefs.floatMeter = false
            AudioCaptureService.refreshFloatingMeter()
        }
        root.addView(close, FrameLayout.LayoutParams((STRIP_DP * dp).toInt(), (STRIP_DP * dp).toInt(), Gravity.TOP or Gravity.END))
        lp.x = prefs.floatX.takeIf { it >= 0 } ?: (DEFAULT_MARGIN_DP * dp).toInt()
        lp.y = prefs.floatY.takeIf { it >= 0 } ?: (DEFAULT_TOP_DP * dp).toInt()
        lp.alpha = prefs.floatOpacity
        applyZoom()
        wm.addView(root, lp)
        shown = true
        attachTouch()
    }

    /** Re-reads the opacity setting so the slider works on the live window. */
    fun applyOpacity() {
        lp.alpha = prefs.floatOpacity
        if (shown) wm.updateViewLayout(root, lp)
    }

    fun hide() {
        if (!shown) return
        shown = false
        wm.removeView(root)
    }

    private fun width() = (NATURAL_W_DP * dp * zoom).roundToInt()
    private fun maxZoom() = (screen.widthPixels / (NATURAL_W_DP * dp)).coerceAtLeast(MIN_ZOOM)

    private fun applyZoom() {
        meter.zoom = zoom
        lp.width = width()
        lp.height = (meter.naturalHeight() * zoom).roundToInt() + (STRIP_DP * dp).toInt()
        keepOnScreen()
    }

    private fun keepOnScreen() {
        lp.x = lp.x.coerceIn(0, (screen.widthPixels - lp.width).coerceAtLeast(0))
        lp.y = lp.y.coerceIn(0, (screen.heightPixels - lp.height).coerceAtLeast(0))
    }

    private fun update() {
        keepOnScreen()
        if (shown) wm.updateViewLayout(root, lp)
    }

    private fun save() {
        prefs.floatX = lp.x
        prefs.floatY = lp.y
        prefs.floatZoom = zoom
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachTouch() {
        val pinch = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean {
                resize(zoom * d.scaleFactor)
                return true
            }
        })
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        root.setOnTouchListener { _, e ->
            pinch.onTouchEvent(e)
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y
                    moved = false
                }
                MotionEvent.ACTION_POINTER_DOWN -> moved = true
                // Moving while two fingers pinch would make the window jump.
                MotionEvent.ACTION_MOVE -> if (!pinch.isInProgress && e.pointerCount == 1) {
                    if (abs(e.rawX - downX) > slop || abs(e.rawY - downY) > slop) moved = true
                    lp.x = startX + (e.rawX - downX).roundToInt()
                    lp.y = startY + (e.rawY - downY).roundToInt()
                    update()
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    // The remaining finger becomes the new reference for dragging.
                    val i = if (e.actionIndex == 0) 1 else 0
                    downX = e.getRawX(i); downY = e.getRawY(i); startX = lp.x; startY = lp.y
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) snapToEdges() else openFullScreen()
                    save()
                }
                MotionEvent.ACTION_CANCEL -> save()
            }
            true
        }
    }

    /** Slides to a nearby screen edge on release; [save] still stores the end position as set here. */
    private fun snapToEdges() {
        val threshold = (SNAP_DP * dp).toInt()
        val margin = (SNAP_MARGIN_DP * dp).toInt()
        lp.x = EdgeSnap.snap(lp.x, lp.width, screen.widthPixels, threshold, margin)
        lp.y = EdgeSnap.snap(lp.y, lp.height, screen.heightPixels, threshold, margin)
        update()
    }

    private fun openFullScreen() {
        ctx.startActivity(Intent(ctx, VuFullscreenActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun resize(newZoom: Float) {
        zoom = newZoom.coerceIn(MIN_ZOOM, maxZoom())
        applyZoom()
        update()
    }

    /** The corner handle: dragging it sets the width, the height follows the look's proportions. */
    private inner class Grip : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = GRIP_COLOR; strokeWidth = 2 * dp; strokeCap = Paint.Cap.ROUND
        }
        private var startZoom = 1f
        private var startW = 0f
        private var downX = 0f

        init {
            contentDescription = ctx.getString(R.string.float_meter_resize)
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val m = 6 * dp
            for (i in 1..2) {
                val o = i * 5 * dp
                canvas.drawLine(w - m, h - m - o, w - m - o, h - m, paint)
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { startZoom = zoom; startW = width().toFloat(); downX = e.rawX }
                MotionEvent.ACTION_MOVE -> resize(startZoom * (startW + e.rawX - downX) / startW)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> save()
            }
            return true
        }
    }

    private companion object {
        const val NATURAL_W_DP = 260f
        const val MIN_ZOOM = 0.5f
        const val GRIP_DP = 28f
        const val STRIP_DP = 28f
        const val SNAP_DP = 40f
        const val SNAP_MARGIN_DP = 6f
        const val GRIP_COLOR = 0x99FFFFFF.toInt()
        const val DEFAULT_MARGIN_DP = 16f
        const val DEFAULT_TOP_DP = 120f
    }
}
