package com.codesimplebird.airassistant

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandPoseClassifierTest {

    private fun landmark(x: Float, y: Float): NormalizedLandmark =
        NormalizedLandmark.create(x, y, 0f)

    /** 21 个点，lm5/lm17 构成掌宽基准（水平距离 0.2），lm9 为掌心。 */
    private fun hand(palmX: Float = 0.5f, palmY: Float = 0.5f): List<NormalizedLandmark> {
        val points = Array(21) { landmark(palmX, palmY) }
        points[0] = landmark(palmX, palmY + 0.35f)
        points[5] = landmark(palmX - 0.1f, palmY)
        points[9] = landmark(palmX, palmY)
        points[13] = landmark(palmX + 0.1f, palmY)
        points[17] = landmark(palmX + 0.1f, palmY)
        return points.toList()
    }

    @Test
    fun `fist when all four finger tips are close to palm center`() {
        val h = hand().toMutableList()
        // 四指指尖贴近掌心：与 lm9 距离 0.06 / 掌宽 0.2 = 0.30 < 0.55
        listOf(8, 12, 16, 20).forEach { i ->
            h[i] = landmark(0.5f + (i - 12) * 0.01f, 0.47f)
        }
        assertTrue(HandPoseClassifier.isFist(h))
        assertFalse(HandPoseClassifier.isOpenPalm(h))
    }

    @Test
    fun `open palm when all four finger tips are far from palm center`() {
        val h = hand().toMutableList()
        // 指尖伸展：距 lm9 0.24 / 掌宽 0.2 = 1.2 > 0.85
        listOf(8, 12, 16, 20).forEach { i ->
            h[i] = landmark(0.5f + (i - 12) * 0.02f, 0.27f)
        }
        assertTrue(HandPoseClassifier.isOpenPalm(h))
        assertFalse(HandPoseClassifier.isFist(h))
    }

    @Test
    fun `pinch-like pose with only thumb and index bent is not a fist`() {
        val h = hand().toMutableList()
        // 仅拇指(4)与食指(8)弯曲，其余三指伸展
        h[4] = landmark(0.49f, 0.48f)
        h[8] = landmark(0.51f, 0.48f)
        listOf(12, 16, 20).forEach { i ->
            h[i] = landmark(0.5f + (i - 12) * 0.02f, 0.27f)
        }
        assertFalse(HandPoseClassifier.isFist(h))
    }

    @Test
    fun `invalid hand with tiny palm width returns false`() {
        val h = hand().toMutableList()
        listOf(5, 17).forEach { i -> h[i] = landmark(0.5f, 0.5f) }
        assertFalse(HandPoseClassifier.isFist(h))
        assertFalse(HandPoseClassifier.isOpenPalm(h))
    }

    @Test
    fun `custom bend ratio tightens or loosens fist detection`() {
        val h = hand().toMutableList()
        // 指尖距掌心 0.12 / 掌宽 0.2 = 0.60：默认 0.55 不触发，宽松阈值 0.65 触发
        listOf(8, 12, 16, 20).forEach { i ->
            h[i] = landmark(0.5f, 0.38f)
        }
        assertFalse(HandPoseClassifier.isFist(h, 0.55f))
        assertTrue(HandPoseClassifier.isFist(h, 0.65f))
    }

    @Test
    fun `custom extend ratio tightens or loosens palm detection`() {
        val h = hand().toMutableList()
        // 指尖距掌心 0.17 / 掌宽 0.2 = 0.85：默认 0.85 边界触发，严格阈值 0.90 不触发
        listOf(8, 12, 16, 20).forEach { i ->
            h[i] = landmark(0.5f, 0.33f)
        }
        assertTrue(HandPoseClassifier.isOpenPalm(h, 0.80f))
        assertFalse(HandPoseClassifier.isOpenPalm(h, 0.90f))
    }

    @Test
    fun `incomplete hand returns false`() {
        assertFalse(HandPoseClassifier.isFist(listOf(landmark(0f, 0f))))
        assertFalse(HandPoseClassifier.isOpenPalm(listOf(landmark(0f, 0f))))
    }
}
