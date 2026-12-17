package com.scrollcam.app.service

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.Display
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleService
import com.scrollcam.app.notification.NotificationHelper
import com.scrollcam.app.state.ScrollCamState
import com.scrollcam.app.vision.GestureDetector
import com.scrollcam.app.vision.HandLandmarkerHelper
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class CameraGestureService : LifecycleService() {

    companion object {
        const val ACTION_STOP_SERVICE = "com.scrollcam.app.ACTION_STOP_SERVICE"
        private const val READY_MESSAGE = "Aktif (Like 👍 • Scroll ☝️/✌️)"
    }

    private lateinit var cameraExecutor: ExecutorService
    private val mainHandler = Handler(Looper.getMainLooper())

    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var activeCamera: Camera? = null
    private var displayManager: DisplayManager? = null

    @Volatile
    private var handLandmarkerHelper: HandLandmarkerHelper? = null
    private lateinit var gestureDetector: GestureDetector

    @Volatile
    private var isServiceAborted = false

    @Volatile
    private var isScreenOn = true

    @Volatile
    private var isAiReady = false

    @Volatile
    private var lastTargetRotation = Surface.ROTATION_0

    private val isDetecting = AtomicBoolean(false)
    @Volatile
    private var detectStartTime = 0L

    @Volatile
    private var lastHandSeenTime = 0L
    private var lastProcessedFrameTime = 0L
    private val idleIntervalMs = 130L
    private val activeIntervalMs = 55L
    private val activeWindowMs = 2500L
    private val detectionWatchdogMs = 1500L

    // 2-slot ping-pong bitmap agar frame tidak tertimpa saat inferensi lambat
    private val bitmapPool = arrayOfNulls<Bitmap>(2)
    private var bitmapPoolIndex = 0
    private var reusableByteBuffer: ByteBuffer? = null
    private var reusableRowArray: ByteArray? = null

    private val stopReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == NotificationHelper.ACTION_STOP_FROM_NOTIFICATION) {
                stopSelf()
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    isDetecting.set(false)
                    gestureDetector.onHandLost()
                    unbindCameraOnly()
                    val msg = "Layar mati — deteksi dijeda"
                    ScrollCamState.updateStatus(msg)
                    NotificationHelper.updateNotification(this@CameraGestureService, msg)
                }
                Intent.ACTION_SCREEN_ON -> {
                    isScreenOn = true
                    if (!isServiceAborted && isAiReady) {
                        startCamera()
                    }
                }
            }
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) {
                val rotation = displayManager
                    ?.getDisplay(Display.DEFAULT_DISPLAY)
                    ?.rotation ?: return
                if (rotation != lastTargetRotation) {
                    lastTargetRotation = rotation
                    imageAnalysis?.targetRotation = rotation
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ScrollCamState.init(this)
        NotificationHelper.createNotificationChannel(this)

        val cameraPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
        if (cameraPermission != PackageManager.PERMISSION_GRANTED) {
            isServiceAborted = true
            ScrollCamState.setServiceRunning(false, "Izin kamera belum diberikan")
            stopSelf()
            return
        }

        try {
            val notification = NotificationHelper.buildNotification(this, "Menyiapkan model AI...")
            ServiceCompat.startForeground(
                this,
                NotificationHelper.getNotificationId(),
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                } else {
                    0
                }
            )
        } catch (t: Throwable) {
            Log.e("ScrollCam", "Gagal startForeground", t)
            isServiceAborted = true
            ScrollCamState.setServiceRunning(false, "Error Foreground: ${t.message}")
            stopSelf()
            return
        }

        val powerManager = getSystemService(PowerManager::class.java)
        isScreenOn = powerManager?.isInteractive ?: true

        ScrollCamState.setServiceRunning(true, "Menyiapkan model AI...")

        gestureDetector = GestureDetector(
            onDoubleTapLikeTriggered = {
                if (!ScrollAccessibilityService.triggerDoubleTapLike(this)) {
                    notifyAccessibilityMissing()
                }
            },
            onScrollTriggered = { direction ->
                if (!ScrollAccessibilityService.triggerScroll(this, direction)) {
                    notifyAccessibilityMissing()
                }
            },
            onLog = { msg -> Log.d("GestureDetector", msg) }
        )

        registerServiceListeners()

        // Muat model MediaPipe di background thread agar Main Thread tidak freeze / ANR
        cameraExecutor = Executors.newSingleThreadExecutor()
        cameraExecutor.execute {
            if (isServiceAborted) return@execute
            try {
                val helper = HandLandmarkerHelper(
                    context = applicationContext,
                    onResults = { result ->
                        isDetecting.set(false)
                        if (isServiceAborted || !isScreenOn) return@HandLandmarkerHelper
                        val landmarksList = result.landmarks()
                        if (landmarksList.isNotEmpty()) {
                            lastHandSeenTime = SystemClock.uptimeMillis()
                            gestureDetector.processLandmarks(landmarksList[0])
                        } else {
                            gestureDetector.onHandLost()
                        }
                    },
                    onError = {
                        isDetecting.set(false)
                    }
                )
                if (isServiceAborted) {
                    helper.close()
                    return@execute
                }
                handLandmarkerHelper = helper
                isAiReady = true
                mainHandler.post {
                    if (!isServiceAborted && isScreenOn) {
                        startCamera()
                    } else if (!isServiceAborted) {
                        val pausedMsg = "Layar mati — deteksi dijeda"
                        ScrollCamState.updateStatus(pausedMsg)
                        NotificationHelper.updateNotification(this@CameraGestureService, pausedMsg)
                    }
                }
            } catch (t: Throwable) {
                Log.e("ScrollCam", "Gagal init HandLandmarkerHelper", t)
                isServiceAborted = true
                mainHandler.post {
                    ScrollCamState.setServiceRunning(false, "Error AI: ${t.message}")
                    stopSelf()
                }
            }
        }
    }

    private fun registerServiceListeners() {
        ContextCompat.registerReceiver(
            this,
            stopReceiver,
            IntentFilter(NotificationHelper.ACTION_STOP_FROM_NOTIFICATION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            screenFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        displayManager = getSystemService(DisplayManager::class.java)
        lastTargetRotation = displayManager
            ?.getDisplay(Display.DEFAULT_DISPLAY)
            ?.rotation ?: Surface.ROTATION_0
        displayManager?.registerDisplayListener(displayListener, mainHandler)
    }

    private fun notifyAccessibilityMissing() {
        val err = "Izin Aksesibilitas belum aktif!"
        ScrollCamState.updateStatus(err)
        NotificationHelper.updateNotification(this, err)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP_SERVICE || isServiceAborted) {
            isServiceAborted = true
            stopSelf()
            return START_NOT_STICKY
        }

        if (isAiReady && isScreenOn && activeCamera == null) {
            startCamera()
        }
        return START_NOT_STICKY
    }

    private fun startCamera() {
        if (isServiceAborted || !isScreenOn || !isAiReady ||
            lifecycle.currentState == Lifecycle.State.DESTROYED
        ) {
            return
        }

        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            if (isServiceAborted || !isScreenOn ||
                lifecycle.currentState == Lifecycle.State.DESTROYED
            ) {
                return@addListener
            }

            try {
                val provider = cameraProviderFuture.get()
                cameraProvider = provider

                val currentRotation = displayManager
                    ?.getDisplay(Display.DEFAULT_DISPLAY)
                    ?.rotation ?: Surface.ROTATION_0
                lastTargetRotation = currentRotation

                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(320, 240),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setTargetRotation(currentRotation)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(cameraExecutor, FrameAnalyzer())
                imageAnalysis = analysis

                val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA

                provider.unbindAll()
                val camera = provider.bindToLifecycle(this, cameraSelector, analysis)
                activeCamera = camera
                observeCameraState(camera)

                ScrollCamState.setServiceRunning(true, READY_MESSAGE)
                NotificationHelper.updateNotification(this, READY_MESSAGE)
            } catch (t: Throwable) {
                val rootCause = t.cause ?: t
                Log.e("ScrollCam", "Gagal menyalakan kamera", rootCause)
                ScrollCamState.setServiceRunning(false, "Error Kamera: ${rootCause.message}")
                stopSelf()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun observeCameraState(camera: Camera) {
        camera.cameraInfo.cameraState.observe(this) { state ->
            if (isServiceAborted || !isScreenOn) return@observe
            val error = state.error
            if (error != null) {
                when (error.code) {
                    CameraState.ERROR_CAMERA_IN_USE,
                    CameraState.ERROR_MAX_CAMERAS_IN_USE -> {
                        val msg = "Kamera sedang dipakai aplikasi lain..."
                        ScrollCamState.updateStatus(msg)
                        NotificationHelper.updateNotification(this, msg)
                    }
                    CameraState.ERROR_CAMERA_DISABLED -> {
                        val msg = "Kamera dinonaktifkan oleh sistem"
                        ScrollCamState.setServiceRunning(false, msg)
                        stopSelf()
                    }
                    else -> {
                        val msg = "Gangguan kamera (Kode: ${error.code})"
                        ScrollCamState.updateStatus(msg)
                        NotificationHelper.updateNotification(this, msg)
                    }
                }
            } else if (state.type == CameraState.Type.OPEN) {
                ScrollCamState.updateStatus(READY_MESSAGE)
                NotificationHelper.updateNotification(this, READY_MESSAGE)
            }
        }
    }

    private fun unbindCameraOnly() {
        try {
            cameraProvider?.unbindAll()
        } catch (_: Throwable) {
        }
        activeCamera = null
        imageAnalysis = null
    }

    override fun onDestroy() {
        isServiceAborted = true
        mainHandler.removeCallbacksAndMessages(null)

        try {
            unregisterReceiver(stopReceiver)
        } catch (_: Throwable) {
        }
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Throwable) {
        }
        try {
            displayManager?.unregisterDisplayListener(displayListener)
        } catch (_: Throwable) {
        }

        unbindCameraOnly()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        NotificationHelper.cancelNotification(this)

        if (ScrollCamState.isServiceRunning.value) {
            ScrollCamState.setServiceRunning(false, "Service tidak aktif")
        }

        // Tutup MediaPipe & bersihkan buffer secara berurutan di cameraExecutor agar bebas race condition
        if (::cameraExecutor.isInitialized && !cameraExecutor.isShutdown) {
            cameraExecutor.execute {
                handLandmarkerHelper?.close()
                handLandmarkerHelper = null
                bitmapPool.fill(null)
                reusableByteBuffer = null
                reusableRowArray = null
            }
            cameraExecutor.shutdown()
        } else {
            handLandmarkerHelper?.close()
            handLandmarkerHelper = null
        }

        super.onDestroy()
        Log.d("ScrollCam", "CameraGestureService dihentikan.")
    }

    private inner class FrameAnalyzer : ImageAnalysis.Analyzer {
        override fun analyze(image: ImageProxy) {
            try {
                if (isServiceAborted || !isScreenOn) return

                val now = SystemClock.uptimeMillis()

                if (isDetecting.get() && (now - detectStartTime) > detectionWatchdogMs) {
                    isDetecting.set(false)
                }

                if (isDetecting.get()) {
                    return
                }

                val isActive = (now - lastHandSeenTime) < activeWindowMs
                val minInterval = if (isActive) activeIntervalMs else idleIntervalMs

                if ((now - lastProcessedFrameTime) < minInterval) {
                    return
                }

                lastProcessedFrameTime = now
                detectStartTime = now
                isDetecting.set(true)

                val bitmap = copyRgbaToPoolBitmap(image)
                val rotationDegrees = image.imageInfo.rotationDegrees

                val sent = handLandmarkerHelper?.detectAsync(bitmap, rotationDegrees, now) ?: false
                if (!sent) {
                    isDetecting.set(false)
                }
            } catch (t: Throwable) {
                isDetecting.set(false)
                Log.e("ScrollCam", "Gagal memproses frame: ${t.message}")
            } finally {
                image.close()
            }
        }

        private fun copyRgbaToPoolBitmap(image: ImageProxy): Bitmap {
            val width = image.width
            val height = image.height
            val plane = image.planes[0]
            val buffer = plane.buffer
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val expectedRowBytes = width * pixelStride

            val slot = bitmapPoolIndex
            bitmapPoolIndex = (bitmapPoolIndex + 1) and 1

            val existing = bitmapPool[slot]
            val bitmap = if (existing != null && !existing.isRecycled &&
                existing.width == width && existing.height == height
            ) {
                existing
            } else {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                    bitmapPool[slot] = it
                }
            }

            buffer.rewind()
            if (rowStride == expectedRowBytes) {
                bitmap.copyPixelsFromBuffer(buffer)
            } else {
                val totalBytes = expectedRowBytes * height
                val packedBuffer = reusableByteBuffer?.takeIf { it.capacity() >= totalBytes }
                    ?: ByteBuffer.allocateDirect(totalBytes).also { reusableByteBuffer = it }

                val rowData = reusableRowArray?.takeIf { it.size >= expectedRowBytes }
                    ?: ByteArray(expectedRowBytes).also { reusableRowArray = it }

                packedBuffer.clear()
                for (row in 0 until height) {
                    buffer.position(row * rowStride)
                    buffer.get(rowData, 0, expectedRowBytes)
                    packedBuffer.put(rowData, 0, expectedRowBytes)
                }
                packedBuffer.rewind()
                bitmap.copyPixelsFromBuffer(packedBuffer)
            }

            return bitmap
        }
    }
}
