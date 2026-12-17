package com.scrollcam.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.google.accompanist.permissions.shouldShowRationale
import com.scrollcam.app.service.CameraGestureService
import com.scrollcam.app.state.ScrollCamState
import com.scrollcam.app.ui.SetupScreen
import com.scrollcam.app.ui.theme.ScrollCamTheme

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalPermissionsApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ScrollCamState.init(this)

        setContent {
            ScrollCamTheme {
                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current

                val isServiceRunning by ScrollCamState.isServiceRunning.collectAsState()
                val statusMessage by ScrollCamState.statusMessage.collectAsState()
                val enableDoubleTapLike by ScrollCamState.enableDoubleTapLike.collectAsState()
                val enableIndexScroll by ScrollCamState.enableIndexScroll.collectAsState()

                var isBatteryUnrestricted by remember {
                    mutableStateOf(checkBatteryUnrestricted(context))
                }
                var hasAccessibilityPermission by remember {
                    mutableStateOf(ScrollCamState.isAccessibilityEnabled(context))
                }

                var cameraRequestedOnce by rememberSaveable { mutableStateOf(false) }
                var notifRequestedOnce by rememberSaveable { mutableStateOf(false) }

                val cameraPermissionState = rememberPermissionState(Manifest.permission.CAMERA)
                val notificationPermissionState =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        rememberPermissionState(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        null
                    }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            isBatteryUnrestricted = checkBatteryUnrestricted(context)
                            hasAccessibilityPermission =
                                ScrollCamState.isAccessibilityEnabled(context)
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                SetupScreen(
                    hasCameraPermission = cameraPermissionState.status.isGranted,
                    hasNotificationPermission =
                        notificationPermissionState?.status?.isGranted ?: true,
                    isBatteryUnrestricted = isBatteryUnrestricted,
                    hasAccessibilityPermission = hasAccessibilityPermission,
                    isServiceRunning = isServiceRunning,
                    statusMessage = statusMessage,
                    enableDoubleTapLike = enableDoubleTapLike,
                    enableIndexScroll = enableIndexScroll,
                    onToggleDoubleTapLike = { ScrollCamState.setDoubleTapLikeEnabled(it) },
                    onToggleIndexScroll = { ScrollCamState.setIndexScrollEnabled(it) },
                    onRequestCamera = {
                        val status = cameraPermissionState.status
                        if (cameraRequestedOnce && !status.isGranted && !status.shouldShowRationale) {
                            openAppSettings(context)
                        } else {
                            cameraRequestedOnce = true
                            cameraPermissionState.launchPermissionRequest()
                        }
                    },
                    onRequestNotification = {
                        notificationPermissionState?.let { state ->
                            val status = state.status
                            if (notifRequestedOnce && !status.isGranted && !status.shouldShowRationale) {
                                openAppSettings(context)
                            } else {
                                notifRequestedOnce = true
                                state.launchPermissionRequest()
                            }
                        }
                    },
                    onRequestBattery = { requestIgnoreBatteryOptimization(context) },
                    onRequestAccessibility = {
                        try {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        } catch (_: Throwable) {
                            openAppSettings(context)
                        }
                    },
                    onToggleService = {
                        val serviceIntent = Intent(context, CameraGestureService::class.java)
                        try {
                            if (isServiceRunning) {
                                context.stopService(serviceIntent)
                            } else {
                                ContextCompat.startForegroundService(context, serviceIntent)
                            }
                        } catch (t: Throwable) {
                            ScrollCamState.setServiceRunning(
                                false,
                                "Gagal menjalankan service: ${t.message}"
                            )
                        }
                    }
                )
            }
        }
    }
}

private fun checkBatteryUnrestricted(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

@SuppressLint("BatteryLife")
private fun requestIgnoreBatteryOptimization(context: Context) {
    val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    try {
        context.startActivity(directIntent)
    } catch (_: Throwable) {
        try {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Throwable) {
            openAppSettings(context)
        }
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    try {
        context.startActivity(intent)
    } catch (_: Throwable) {
    }
}
