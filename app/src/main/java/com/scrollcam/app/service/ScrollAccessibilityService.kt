package com.scrollcam.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.scrollcam.app.notification.NotificationHelper
import com.scrollcam.app.state.ScrollCamState
import com.scrollcam.app.vision.GestureDetector.ScrollDirection
import kotlin.random.Random

class ScrollAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    companion object {
        @Volatile
        var instance: ScrollAccessibilityService? = null
            private set

        private const val DOUBLE_TAP_DURATION_MS = 60L
        private const val DOUBLE_TAP_GAP_MS = 90L

        fun triggerDoubleTapLike(context: Context): Boolean {
            val service = instance ?: return false
            service.performCenterDoubleTap(context.applicationContext)
            return true
        }

        fun triggerScroll(context: Context, direction: ScrollDirection): Boolean {
            val service = instance ?: return false
            service.performVerticalScroll(context.applicationContext, direction)
            return true
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.d("ScrollCam", "ScrollAccessibilityService terhubung.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Kosong agar hemat CPU & baterai
    }

    override fun onInterrupt() {
        Log.w("ScrollCam", "ScrollAccessibilityService terputus.")
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        mainHandler.removeCallbacksAndMessages(null)
    }

    // =========================================================================
    // AKSI 1: DOUBLE-TAP TENGAH LAYAR (1 PAKET 2 STROKE: 60ms + 90ms + 60ms)
    // =========================================================================
    fun performCenterDoubleTap(appContext: Context) {
        mainHandler.post {
            val (screenW, screenH) = getScreenDimensions()
            if (screenW <= 0 || screenH <= 0) return@post

            val centerX = ((screenW / 2f) + Random.nextInt(-6, 7))
                .coerceIn(1f, screenW - 1f)
            val centerY = ((screenH / 2f) + Random.nextInt(-6, 7))
                .coerceIn(1f, screenH - 1f)

            val secondX = (centerX + 2f).coerceIn(1f, screenW - 1f)
            val secondY = (centerY - 2f).coerceIn(1f, screenH - 1f)

            val firstTap = GestureDescription.StrokeDescription(
                Path().apply { moveTo(centerX, centerY) },
                0L,
                DOUBLE_TAP_DURATION_MS
            )
            val secondTap = GestureDescription.StrokeDescription(
                Path().apply { moveTo(secondX, secondY) },
                DOUBLE_TAP_DURATION_MS + DOUBLE_TAP_GAP_MS,
                DOUBLE_TAP_DURATION_MS
            )

            val gesture = GestureDescription.Builder()
                .addStroke(firstTap)
                .addStroke(secondTap)
                .build()

            dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        vibratePulse(appContext, 35L)
                        val msg = "Double-Tap Like terkirim!"
                        ScrollCamState.updateStatus(msg)
                        NotificationHelper.updateNotification(appContext, msg)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        Log.w("ScrollCam", "Double-tap dibatalkan oleh sistem.")
                    }
                },
                mainHandler
            )
        }
    }

    // =========================================================================
    // AKSI 2: SWIPE VERTIKAL (SCROLL NEXT / PREV VIDEO)
    // =========================================================================
    fun performVerticalScroll(appContext: Context, direction: ScrollDirection) {
        mainHandler.post {
            val (screenW, screenH) = getScreenDimensions()
            if (screenW <= 0 || screenH <= 0) return@post

            val x = ((screenW / 2f) + Random.nextInt(-10, 11))
                .coerceIn(1f, screenW - 1f)

            val startY: Float
            val endY: Float
            val label: String

            if (direction == ScrollDirection.UP) {
                startY = screenH * 0.76f
                endY = screenH * 0.24f
                label = "Scroll Next (Swipe Atas)"
            } else {
                startY = screenH * 0.26f
                endY = screenH * 0.78f
                label = "Scroll Prev (Swipe Bawah)"
            }

            val swipePath = Path().apply {
                moveTo(x, startY)
                lineTo(x, endY)
            }

            val stroke = GestureDescription.StrokeDescription(swipePath, 0L, 210L)
            val gesture = GestureDescription.Builder()
                .addStroke(stroke)
                .build()

            val dispatched = dispatchGesture(gesture, null, mainHandler)
            if (dispatched) {
                vibratePulse(appContext, 25L)
                ScrollCamState.updateStatus(label)
                NotificationHelper.updateNotification(appContext, label)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getScreenDimensions(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = getSystemService(WindowManager::class.java)
            val bounds = wm.currentWindowMetrics.bounds
            Pair(bounds.width(), bounds.height())
        } else {
            val dm = resources.displayMetrics
            Pair(dm.widthPixels, dm.heightPixels)
        }
    }

    @Suppress("DEPRECATION")
    private fun vibratePulse(context: Context, durationMs: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(
                        VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    vibrator.vibrate(durationMs)
                }
            }
        } catch (_: Exception) {
            // Abaikan jika perangkat tidak memiliki motor getar
        }
    }
}