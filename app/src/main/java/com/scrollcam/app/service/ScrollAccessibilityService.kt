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
    // AKSI 1: DOUBLE-TAP TENGAH LAYAR (SEKUENSIAL VIA GestureResultCallback)
    // =========================================================================
    fun performCenterDoubleTap(appContext: Context) {
        mainHandler.post {
            val (screenW, screenH) = getScreenDimensions()
            if (screenW <= 0 || screenH <= 0) return@post

            val centerX = ((screenW / 2f) + Random.nextInt(-6, 7))
                .coerceIn(1f, screenW - 1f)
            val centerY = ((screenH / 2f) + Random.nextInt(-6, 7))
                .coerceIn(1f, screenH - 1f)

            dispatchTap(
                x = centerX,
                y = centerY,
                callback = object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        mainHandler.postDelayed({
                            if (instance == null) return@postDelayed
                            val secondX = (centerX + 2f).coerceIn(1f, screenW - 1f)
                            val secondY = (centerY - 2f).coerceIn(1f, screenH - 1f)

                            dispatchTap(
                                x = secondX,
                                y = secondY,
                                callback = object : GestureResultCallback() {
                                    override fun onCompleted(gestureDescription: GestureDescription?) {
                                        vibratePulse(appContext, 35L)
                                        val msg = "Double-Tap Like terkirim!"
                                        ScrollCamState.updateStatus(msg)
                                        NotificationHelper.updateNotification(appContext, msg)
                                    }
                                }
                            )
                        }, 45L)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        Log.w("ScrollCam", "Tap pertama double-tap dibatalkan oleh sistem.")
                    }
                }
            )
        }
    }

    private fun dispatchTap(
        x: Float,
        y: Float,
        callback: GestureResultCallback?
    ): Boolean {
        val tapPath = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(tapPath, 0L, 28L)
        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .build()
        return dispatchGesture(gesture, callback, mainHandler)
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
            // Abaikan jika perangkat tidak memiliki fitur vibrate
        }
    }
}
