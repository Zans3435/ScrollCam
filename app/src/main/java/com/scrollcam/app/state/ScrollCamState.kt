package com.scrollcam.app.state

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import android.text.TextUtils
import com.scrollcam.app.service.ScrollAccessibilityService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ScrollCamState {
    private const val PREFS_NAME = "scroll_cam_prefs"
    private const val KEY_DOUBLE_TAP_LIKE = "enable_double_tap_like"
    private const val KEY_INDEX_SCROLL = "enable_index_scroll"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _statusMessage = MutableStateFlow("Service tidak aktif")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _enableDoubleTapLike = MutableStateFlow(true)
    val enableDoubleTapLike: StateFlow<Boolean> = _enableDoubleTapLike.asStateFlow()

    private val _enableIndexScroll = MutableStateFlow(true)
    val enableIndexScroll: StateFlow<Boolean> = _enableIndexScroll.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val appPrefs = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = appPrefs
            _enableDoubleTapLike.value = appPrefs.getBoolean(KEY_DOUBLE_TAP_LIKE, true)
            _enableIndexScroll.value = appPrefs.getBoolean(KEY_INDEX_SCROLL, true)
        }
    }

    fun setDoubleTapLikeEnabled(enabled: Boolean) {
        _enableDoubleTapLike.value = enabled
        prefs?.edit()?.putBoolean(KEY_DOUBLE_TAP_LIKE, enabled)?.apply()
    }

    fun setIndexScrollEnabled(enabled: Boolean) {
        _enableIndexScroll.value = enabled
        prefs?.edit()?.putBoolean(KEY_INDEX_SCROLL, enabled)?.apply()
    }

    fun setServiceRunning(running: Boolean, message: String? = null) {
        _isServiceRunning.value = running
        _statusMessage.value = message
            ?: if (running) "Siap mendeteksi gestur..." else "Service tidak aktif"
    }

    fun updateStatus(message: String) {
        _statusMessage.value = message
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val expectedComponent = ComponentName(context, ScrollAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentNameString = splitter.next()
            val enabledComponent = ComponentName.unflattenFromString(componentNameString)
            if (enabledComponent != null && enabledComponent == expectedComponent) {
                return true
            }
        }
        return false
    }
}
