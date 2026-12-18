package com.scrollcam.app

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.scrollcam.app.vision.GestureDetector
import com.scrollcam.app.vision.GestureDetector.ScrollDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class GestureDetectorTest {

    @Test
    fun thumbsUp_triggersDoubleTapLikeAfterTwoFramesAndRespectsCooldown() {
        var now = 10_000L
        var likeCount = 0
        val scrolls = mutableListOf<ScrollDirection>()

        val detector = GestureDetector(
            onDoubleTapLikeTriggered = { likeCount++ },
            onScrollTriggered = { scrolls.add(it) },
            isDoubleTapLikeEnabled = { true },
            isIndexScrollEnabled = { true },
            clockMs = { now }
        )

        val thumbsUp = createThumbsUpLandmarks(scale = 1.0f)

        // Frame 1 belum memicu
        detector.processLandmarks(thumbsUp)
        assertEquals(0, likeCount)

        // Frame 2 memicu
        now += 60L
        detector.processLandmarks(thumbsUp)
        assertEquals(1, likeCount)

        // Selama cooldown (< 1400ms), tidak memicu ulang
        repeat(4) {
            now += 100L
            detector.processLandmarks(thumbsUp)
        }
        assertEquals(1, likeCount)

        // Setelah cooldown lewat + 2 frame baru, memicu lagi
        now += 1500L
        repeat(2) {
            detector.processLandmarks(thumbsUp)
            now += 60L
        }
        assertEquals(2, likeCount)
        assertEquals(0, scrolls.size)
    }

    @Test
    fun thumbsUp_sidewaysLeaningOverPalm_triggersDoubleTapLike() {
        var now = 10_000L
        var likeCount = 0

        val detector = GestureDetector(
            onDoubleTapLikeTriggered = { likeCount++ },
            onScrollTriggered = {},
            isDoubleTapLikeEnabled = { true },
            isIndexScrollEnabled = { true },
            clockMs = { now }
        )

        // Posisi tangan menyamping di mana jempol agak condong ke arah telapak tangan
        val sidewaysThumbsUp = createThumbsUpLandmarks(
            scale = 1.0f,
            thumbMcpDx = -0.06f,
            thumbMcpDy = -0.14f,
            thumbIpDx = -0.03f,
            thumbIpDy = -0.20f,
            thumbTipDx = 0.00f,
            thumbTipDy = -0.25f
        )

        repeat(2) {
            detector.processLandmarks(sidewaysThumbsUp)
            now += 60L
        }
        assertEquals(1, likeCount)
    }

    @Test
    fun thumbsUp_worksWhenHandIsFarAwayFromCamera() {
        var now = 10_000L
        var likeCount = 0

        val detector = GestureDetector(
            onDoubleTapLikeTriggered = { likeCount++ },
            onScrollTriggered = {},
            isDoubleTapLikeEnabled = { true },
            isIndexScrollEnabled = { true },
            clockMs = { now }
        )

        val farThumbsUp = createThumbsUpLandmarks(
            scale = 0.25f,
            thumbTipDx = -0.11f,
            thumbTipDy = -0.246f
        )
        repeat(2) {
            detector.processLandmarks(farThumbsUp)
            now += 60L
        }
        assertEquals(1, likeCount)
    }

    @Test
    fun thumbsDownAndClosedFist_doNotTriggerDoubleTapLike() {
        var now = 10_000L
        var likeCount = 0

        val detector = GestureDetector(
            onDoubleTapLikeTriggered = { likeCount++ },
            onScrollTriggered = {},
            isDoubleTapLikeEnabled = { true },
            isIndexScrollEnabled = { true },
            clockMs = { now }
        )

        val closedFist = createClosedHandLandmarks(scale = 1.0f)
        repeat(3) {
            detector.processLandmarks(closedFist)
            now += 60L
        }

        val thumbsDown = createThumbsUpLandmarks(
            scale = 1.0f,
            thumbMcpDx = -0.06f,
            thumbMcpDy = 0.05f,
            thumbIpDx = -0.07f,
            thumbIpDy = 0.12f,
            thumbTipDx = -0.08f,
            thumbTipDy = 0.19f
        )
        repeat(3) {
            detector.processLandmarks(thumbsDown)
            now += 60L
        }

        assertEquals(0, likeCount)
    }

    @Test
    fun oneFingerAndTwoFingerPoses_triggerCorrectScrollDirections() {
        var now = 10_000L
        val scrolls = mutableListOf<ScrollDirection>()

        val detector = GestureDetector(
            onDoubleTapLikeTriggered = {},
            onScrollTriggered = { scrolls.add(it) },
            isDoubleTapLikeEnabled = { true },
            isIndexScrollEnabled = { true },
            clockMs = { now }
        )

        val oneFinger = createOneFingerLandmarks()
        repeat(3) {
            detector.processLandmarks(oneFinger)
            now += 60L
        }
        assertEquals(listOf(ScrollDirection.UP), scrolls)

        now += 900L
        val twoFingers = createTwoFingerLandmarks()
        repeat(3) {
            detector.processLandmarks(twoFingers)
            now += 60L
        }
        assertEquals(listOf(ScrollDirection.UP, ScrollDirection.DOWN), scrolls)
    }

    @Test
    fun onHandLost_resetsPartialFrameProgress() {
        var now = 10_000L
        var likeCount = 0
        val scrolls = mutableListOf<ScrollDirection>()

        val detector = GestureDetector(
            onDoubleTapLikeTriggered = { likeCount++ },
            onScrollTriggered = { scrolls.add(it) },
            isDoubleTapLikeEnabled = { true },
            isIndexScrollEnabled = { true },
            clockMs = { now }
        )

        val thumbsUp = createThumbsUpLandmarks()
        detector.processLandmarks(thumbsUp)
        detector.onHandLost()
        now += 60L
        detector.processLandmarks(thumbsUp)
        assertEquals(0, likeCount)

        val oneFinger = createOneFingerLandmarks()
        detector.processLandmarks(oneFinger)
        now += 60L
        detector.processLandmarks(oneFinger)
        detector.onHandLost()

        now += 60L
        detector.processLandmarks(oneFinger)
        assertEquals(0, scrolls.size)
    }

    @Test
    fun disabledToggles_preventCallbacksFromFiring() {
        var now = 10_000L
        var likeCount = 0
        val scrolls = mutableListOf<ScrollDirection>()

        val detector = GestureDetector(
            onDoubleTapLikeTriggered = { likeCount++ },
            onScrollTriggered = { scrolls.add(it) },
            isDoubleTapLikeEnabled = { false },
            isIndexScrollEnabled = { false },
            clockMs = { now }
        )

        repeat(4) {
            detector.processLandmarks(createThumbsUpLandmarks())
            now += 60L
        }
        repeat(4) {
            detector.processLandmarks(createOneFingerLandmarks())
            now += 60L
        }

        assertEquals(0, likeCount)
        assertEquals(0, scrolls.size)
    }

    private fun createClosedHandLandmarks(scale: Float = 1.0f): MutableList<NormalizedLandmark> {
        val ox = 0.5f
        val oy = 0.7f
        fun p(dx: Float, dy: Float): NormalizedLandmark =
            NormalizedLandmark.create(ox + dx * scale, oy + dy * scale, 0f)

        return mutableListOf(
            p(0.00f, 0.00f),   // 0: WRIST
            p(-0.06f, -0.05f), // 1: THUMB_CMC
            p(-0.09f, -0.10f), // 2: THUMB_MCP
            p(-0.07f, -0.12f), // 3: THUMB_IP
            p(-0.03f, -0.12f), // 4: THUMB_TIP
            p(-0.05f, -0.19f), // 5: INDEX_MCP
            p(-0.05f, -0.24f), // 6: INDEX_PIP
            p(-0.05f, -0.20f), // 7: INDEX_DIP
            p(-0.05f, -0.16f), // 8: INDEX_TIP
            p(0.00f, -0.20f),  // 9: MIDDLE_MCP
            p(0.00f, -0.25f),  // 10: MIDDLE_PIP
            p(0.00f, -0.21f),  // 11: MIDDLE_DIP
            p(0.00f, -0.17f),  // 12: MIDDLE_TIP
            p(0.04f, -0.19f),  // 13: RING_MCP
            p(0.04f, -0.24f),  // 14: RING_PIP
            p(0.04f, -0.20f),  // 15: RING_DIP
            p(0.04f, -0.16f),  // 16: RING_TIP
            p(0.08f, -0.17f),  // 17: PINKY_MCP
            p(0.08f, -0.21f),  // 18: PINKY_PIP
            p(0.08f, -0.18f),  // 19: PINKY_DIP
            p(0.08f, -0.15f)   // 20: PINKY_TIP
        )
    }

    private fun createThumbsUpLandmarks(
        scale: Float = 1.0f,
        thumbMcpDx: Float = -0.06f,
        thumbMcpDy: Float = -0.14f,
        thumbIpDx: Float = -0.07f,
        thumbIpDy: Float = -0.21f,
        thumbTipDx: Float = -0.09f,
        thumbTipDy: Float = -0.28f
    ): List<NormalizedLandmark> {
        val ox = 0.5f
        val oy = 0.7f
        fun p(dx: Float, dy: Float): NormalizedLandmark =
            NormalizedLandmark.create(ox + dx * scale, oy + dy * scale, 0f)

        return createClosedHandLandmarks(scale).apply {
            this[2] = p(thumbMcpDx, thumbMcpDy)
            this[3] = p(thumbIpDx, thumbIpDy)
            this[4] = p(thumbTipDx, thumbTipDy)
        }
    }

    private fun createOneFingerLandmarks(): List<NormalizedLandmark> {
        val ox = 0.5f
        val oy = 0.7f
        fun p(dx: Float, dy: Float): NormalizedLandmark =
            NormalizedLandmark.create(ox + dx, oy + dy, 0f)

        return createClosedHandLandmarks(1.0f).apply {
            this[7] = p(-0.05f, -0.30f)
            this[8] = p(-0.05f, -0.36f)
        }
    }

    private fun createTwoFingerLandmarks(): List<NormalizedLandmark> {
        val ox = 0.5f
        val oy = 0.7f
        fun p(dx: Float, dy: Float): NormalizedLandmark =
            NormalizedLandmark.create(ox + dx, oy + dy, 0f)

        return createClosedHandLandmarks(1.0f).apply {
            this[7] = p(-0.05f, -0.30f)
            this[8] = p(-0.05f, -0.36f)
            this[11] = p(0.00f, -0.32f)
            this[12] = p(0.00f, -0.38f)
        }
    }
}