package com.scrollcam.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.scrollcam.app.ui.theme.ScrollCamTheme

@Composable
fun SetupScreen(
    hasCameraPermission: Boolean,
    hasNotificationPermission: Boolean,
    isBatteryUnrestricted: Boolean,
    hasAccessibilityPermission: Boolean,
    isServiceRunning: Boolean,
    statusMessage: String,
    enableDoubleTapLike: Boolean,
    enableIndexScroll: Boolean,
    onToggleDoubleTapLike: (Boolean) -> Unit,
    onToggleIndexScroll: (Boolean) -> Unit,
    onRequestCamera: () -> Unit,
    onRequestNotification: () -> Unit,
    onRequestBattery: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onToggleService: () -> Unit
) {
    val allPermissionsReady = hasCameraPermission &&
        hasNotificationPermission &&
        isBatteryUnrestricted &&
        hasAccessibilityPermission

    val anyGestureEnabled = enableDoubleTapLike || enableIndexScroll
    var expandPermissions by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            item(key = "header") {
                Column {
                    Text(
                        text = "Scroll Cam",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Hands-Free Camera Scroller",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Status Banner
            item(key = "status") {
                val containerColor = if (isServiceRunning)
                    MaterialTheme.colorScheme.primaryContainer
                else
                    MaterialTheme.colorScheme.surfaceVariant

                val contentColor = if (isServiceRunning)
                    MaterialTheme.colorScheme.onPrimaryContainer
                else
                    MaterialTheme.colorScheme.onSurfaceVariant

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(containerColor)
                        .padding(14.dp)
                ) {
                    Text(
                        text = if (isServiceRunning) "● SERVICE AKTIF" else "○ SERVICE BERHENTI",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor
                    )
                }
            }

            // Kontrol Gestur Scroll & Like
            item(key = "gestures") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    GestureRow(
                        title = "Scroll Konten (☝️ Next • ✌️ Prev)",
                        subtitle = "Tahan 1 telunjuk untuk scroll bawah, 2 jari (Peace) untuk scroll atas.",
                        checked = enableIndexScroll,
                        onCheckedChange = onToggleIndexScroll
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    )
                    GestureRow(
                        title = "Double-Tap Like (👍)",
                        subtitle = "Acungkan jempol ke atas untuk tap 2x di tengah layar.",
                        checked = enableDoubleTapLike,
                        onCheckedChange = onToggleDoubleTapLike
                    )
                }
            }

            // Bagian Izin Sistem (Auto-Collapse jika semua sudah siap)
            item(key = "permissions") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    if (allPermissionsReady && !expandPermissions) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandPermissions = true }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Izin Sistem (4/4 Siap)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = "Ketuk untuk melihat detail izin",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "Tampilkan",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        if (allPermissionsReady) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expandPermissions = false }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Izin Sistem (4/4 Siap)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Sembunyikan",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            )
                        }

                        PermissionRow(
                            title = "1. Izin Kamera",
                            isGranted = hasCameraPermission,
                            onRequest = onRequestCamera
                        )
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        )
                        PermissionRow(
                            title = "2. Izin Notifikasi",
                            isGranted = hasNotificationPermission,
                            onRequest = onRequestNotification
                        )
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        )
                        PermissionRow(
                            title = "3. Bebas Optimasi Baterai",
                            isGranted = isBatteryUnrestricted,
                            onRequest = onRequestBattery,
                            buttonText = "Atur"
                        )
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                        )
                        PermissionRow(
                            title = "4. Layanan Aksesibilitas",
                            isGranted = hasAccessibilityPermission,
                            onRequest = onRequestAccessibility,
                            buttonText = "Settings"
                        )
                    }
                }
            }

            // Tombol Utama Start / Stop
            item(key = "action_button") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onToggleService,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        enabled = (allPermissionsReady && anyGestureEnabled) || isServiceRunning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isServiceRunning)
                                MaterialTheme.colorScheme.error
                            else
                                MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text(
                            text = if (isServiceRunning) "HENTIKAN SERVICE" else "MULAI SERVICE",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (!anyGestureEnabled && !isServiceRunning) {
                        Text(
                            text = "Aktifkan minimal satu gestur di atas untuk memulai.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GestureRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    isGranted: Boolean,
    onRequest: () -> Unit,
    buttonText: String = "Izinkan"
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = if (isGranted) "Siap" else "Belum diizinkan",
                style = MaterialTheme.typography.labelSmall,
                color = if (isGranted)
                    MaterialTheme.colorScheme.secondary
                else
                    MaterialTheme.colorScheme.error
            )
        }
        if (!isGranted) {
            FilledTonalButton(
                onClick = onRequest,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(buttonText, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

// =========================================================================
// PREVIEW UNTUK CODEASSIST & ANDROID STUDIO
// =========================================================================

@Preview(showBackground = true, name = "Light - Setup Izin")
@Composable
private fun SetupScreenLightSetupPreview() {
    ScrollCamTheme(darkTheme = false) {
        SetupScreen(
            hasCameraPermission = true,
            hasNotificationPermission = true,
            isBatteryUnrestricted = false,
            hasAccessibilityPermission = false,
            isServiceRunning = false,
            statusMessage = "Service tidak aktif",
            enableDoubleTapLike = true,
            enableIndexScroll = true,
            onToggleDoubleTapLike = {},
            onToggleIndexScroll = {},
            onRequestCamera = {},
            onRequestNotification = {},
            onRequestBattery = {},
            onRequestAccessibility = {},
            onToggleService = {}
        )
    }
}

@Preview(showBackground = true, name = "Dark - Service Aktif")
@Composable
private fun SetupScreenDarkActivePreview() {
    ScrollCamTheme(darkTheme = true) {
        SetupScreen(
            hasCameraPermission = true,
            hasNotificationPermission = true,
            isBatteryUnrestricted = true,
            hasAccessibilityPermission = true,
            isServiceRunning = true,
            statusMessage = "Aktif (Like 👍 • Scroll ☝️/✌️)",
            enableDoubleTapLike = true,
            enableIndexScroll = true,
            onToggleDoubleTapLike = {},
            onToggleIndexScroll = {},
            onRequestCamera = {},
            onRequestNotification = {},
            onRequestBattery = {},
            onRequestAccessibility = {},
            onToggleService = {}
        )
    }
}
