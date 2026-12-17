package com.scrollcam.app.vision

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult

class HandLandmarkerHelper(
    private val context: Context,
    private val onResults: (HandLandmarkerResult) -> Unit,
    private val onError: (Throwable) -> Unit = {}
) {
    private val lock = Any()
    private var handLandmarker: HandLandmarker? = null
    private var lastTimestampMs = -1L

    @Volatile
    private var isClosed = false

    init {
        setupHandLandmarker()
    }

    private fun setupHandLandmarker() {
        try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath("hand_landmarker.task")
                .build()

            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setMinHandDetectionConfidence(0.50f)
                .setMinHandPresenceConfidence(0.50f)
                .setMinTrackingConfidence(0.35f)
                .setNumHands(1)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setResultListener { result, _ ->
                    if (!isClosed) {
                        onResults(result)
                    }
                }
                .setErrorListener { error ->
                    Log.e("MediaPipe", "Error deteksi: ${error.message}")
                    if (!isClosed) {
                        onError(error)
                    }
                }
                .build()

            synchronized(lock) {
                if (!isClosed) {
                    handLandmarker = HandLandmarker.createFromOptions(context, options)
                }
            }
        } catch (t: Throwable) {
            val rootCause = t.cause ?: t
            Log.e("MediaPipe", "Gagal inisialisasi MediaPipe", rootCause)
            throw RuntimeException(
                "${rootCause.javaClass.simpleName}: ${rootCause.message}",
                rootCause
            )
        }
    }

    /**
     * Mengembalikan true jika frame benar-benar dikirim ke MediaPipe (callback akan dipanggil),
     * atau false jika dilewati/gagal agar caller langsung mereset status deteksi.
     */
    fun detectAsync(bitmap: Bitmap, rotationDegrees: Int, timestampMs: Long): Boolean {
        synchronized(lock) {
            val landmarker = handLandmarker
            if (isClosed || landmarker == null || bitmap.isRecycled) {
                return false
            }

            val safeTimestampMs = if (timestampMs <= lastTimestampMs) {
                lastTimestampMs + 1L
            } else {
                timestampMs
            }
            lastTimestampMs = safeTimestampMs

            return try {
                val mpImage = BitmapImageBuilder(bitmap).build()
                val imageProcessingOptions = ImageProcessingOptions.builder()
                    .setRotationDegrees(rotationDegrees)
                    .build()
                landmarker.detectAsync(mpImage, imageProcessingOptions, safeTimestampMs)
                true
            } catch (t: Throwable) {
                Log.e("MediaPipe", "detectAsync gagal: ${t.message}")
                false
            }
        }
    }

    fun close() {
        isClosed = true
        synchronized(lock) {
            try {
                handLandmarker?.close()
            } catch (t: Throwable) {
                Log.e("MediaPipe", "Gagal menutup MediaPipe", t)
            } finally {
                handLandmarker = null
            }
        }
    }
}
