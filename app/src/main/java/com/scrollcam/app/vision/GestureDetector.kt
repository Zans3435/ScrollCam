package com.scrollcam.app.vision

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.scrollcam.app.state.ScrollCamState
import kotlin.math.sqrt

class GestureDetector(
    private val onDoubleTapLikeTriggered: () -> Unit,
    private val onScrollTriggered: (ScrollDirection) -> Unit,
    private val isDoubleTapLikeEnabled: () -> Boolean = { ScrollCamState.enableDoubleTapLike.value },
    private val isIndexScrollEnabled: () -> Boolean = { ScrollCamState.enableIndexScroll.value },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val onLog: (String) -> Unit = {}
) {
    enum class ScrollDirection {
        UP,   // 1 Telunjuk (☝️) -> Swipe layar ke atas (Next video / scroll bawah)
        DOWN  // 2 Jari Peace (✌️) -> Swipe layar ke bawah (Prev video / scroll atas)
    }

    // --- 1. Thumbs Up (👍 -> Double-Tap Like) ---
    private var thumbsUpFrames = 0
    private var lastLikeTriggerTime = Long.MIN_VALUE / 2
    private val thumbsUpRequiredFrames = 3
    private val likeCooldownMs = 1400L

    // --- 2. Static Pose Scroll (☝️ = Next, ✌️ = Prev) ---
    private var scrollUpFrames = 0
    private var scrollDownFrames = 0
    private var lastScrollTriggerTime = Long.MIN_VALUE / 2
    private val scrollRequiredFrames = 3  // ~165ms hold agar stabil tanpa salah deteksi
    private val scrollCooldownMs = 850L

    @Synchronized
    fun processLandmarks(landmarks: List<NormalizedLandmark>) {
        if (landmarks.size < 21) return
        val now = clockMs()

        val wrist = landmarks[0]
        val middleMcp = landmarks[9]
        val pinkyMcp = landmarks[17]

        // Skala telapak tangan agar threshold bekerja konsisten di jarak dekat maupun jauh
        val palmSize = distance(wrist, middleMcp).coerceAtLeast(0.02f)

        val indexExtended = isFingerExtended(wrist, landmarks[8], landmarks[6], 1.15f)
        val middleExtended = isFingerExtended(wrist, landmarks[12], landmarks[10], 1.14f)
        val ringExtended = isFingerExtended(wrist, landmarks[16], landmarks[14], 1.13f)
        val pinkyExtended = isFingerExtended(wrist, landmarks[20], landmarks[18], 1.13f)
        val thumbExtended = isThumbExtended(pinkyMcp, landmarks[4], landmarks[3], 1.12f)

        val fourFingersClosed = !indexExtended && !middleExtended && !ringExtended && !pinkyExtended

        // =========================================================================
        // 1. POSE JEMPOL KE ATAS (👍) -> DOUBLE-TAP LIKE
        // =========================================================================
        val thumbRiseThreshold = palmSize * 0.08f
        val isThumbsUpPose = fourFingersClosed &&
            thumbExtended &&
            landmarks[4].y() < landmarks[3].y() - thumbRiseThreshold &&
            landmarks[3].y() < landmarks[2].y()

        if (isDoubleTapLikeEnabled() && isThumbsUpPose) {
            resetScrollCounters()

            if (now - lastLikeTriggerTime >= likeCooldownMs) {
                thumbsUpFrames++
                if (thumbsUpFrames >= thumbsUpRequiredFrames) {
                    onLog("THUMBS UP (👍) -> Double-Tap Like")
                    lastLikeTriggerTime = now
                    thumbsUpFrames = 0
                    onDoubleTapLikeTriggered()
                }
            }
            return
        } else {
            thumbsUpFrames = 0
        }

        // =========================================================================
        // 2. POSE SCROLL STATIS: 1 TELUNJUK (☝️ = UP) & 2 JARI PEACE (✌️ = DOWN)
        // =========================================================================
        val isOneFingerPose = indexExtended && !middleExtended && !ringExtended && !pinkyExtended
        val isTwoFingerPeacePose = indexExtended && middleExtended && !ringExtended && !pinkyExtended

        if (isIndexScrollEnabled() && (isOneFingerPose || isTwoFingerPeacePose)) {
            if (isOneFingerPose) {
                scrollDownFrames = 0
                if (now - lastScrollTriggerTime >= scrollCooldownMs) {
                    scrollUpFrames++
                    if (scrollUpFrames >= scrollRequiredFrames) {
                        onLog("POSE 1 JARI (☝️) -> Scroll Next")
                        lastScrollTriggerTime = now
                        scrollUpFrames = 0
                        onScrollTriggered(ScrollDirection.UP)
                    }
                }
            } else {
                scrollUpFrames = 0
                if (now - lastScrollTriggerTime >= scrollCooldownMs) {
                    scrollDownFrames++
                    if (scrollDownFrames >= scrollRequiredFrames) {
                        onLog("POSE 2 JARI (✌️) -> Scroll Prev")
                        lastScrollTriggerTime = now
                        scrollDownFrames = 0
                        onScrollTriggered(ScrollDirection.DOWN)
                    }
                }
            }
        } else {
            resetScrollCounters()
        }
    }

    private fun resetScrollCounters() {
        scrollUpFrames = 0
        scrollDownFrames = 0
    }

    @Synchronized
    fun onHandLost() {
        resetScrollCounters()
        thumbsUpFrames = 0
    }

    private fun isFingerExtended(
        wrist: NormalizedLandmark,
        tip: NormalizedLandmark,
        pip: NormalizedLandmark,
        ratio: Float
    ): Boolean = distance(wrist, tip) > distance(wrist, pip) * ratio

    private fun isThumbExtended(
        pinkyMcp: NormalizedLandmark,
        thumbTip: NormalizedLandmark,
        thumbIp: NormalizedLandmark,
        ratio: Float
    ): Boolean = distance(pinkyMcp, thumbTip) > distance(pinkyMcp, thumbIp) * ratio

    private fun distance(p1: NormalizedLandmark, p2: NormalizedLandmark): Float {
        val dx = p1.x() - p2.x()
        val dy = p1.y() - p2.y()
        return sqrt(dx * dx + dy * dy)
    }
}
