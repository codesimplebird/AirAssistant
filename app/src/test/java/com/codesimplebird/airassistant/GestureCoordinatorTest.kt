package com.codesimplebird.airassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureCoordinatorTest {

    private class FakeConfig : GestureCoordinator.Config {
        override var gestureEnabled: Boolean = true
        override var actionEnabled: Boolean = true
        override var rightWaveEnabled: Boolean = true
        override var leftWaveEnabled: Boolean = true
        override var pinchEnabled: Boolean = true
        override var fistEnabled: Boolean = true
        override var palmEnabled: Boolean = true
        override var rightWaveAction: Int = GestureSettings.ACTION_SWIPE_UP
        override var leftWaveAction: Int = GestureSettings.ACTION_SWIPE_DOWN
        override var pinchAction: Int = GestureSettings.ACTION_CLICK
        override var fistAction: Int = GestureSettings.ACTION_CLICK
        override var palmAction: Int = GestureSettings.ACTION_LONG_PRESS
        override var swipeCooldownMs: Long = 800L
        override var waveMinDistance: Float = 0.20f
        override var waveMinSpeed: Float = 0.0006f
        override var pinchThreshold: Float = 0.35f
    }

    private class RecordingCallbacks : GestureCoordinator.Callbacks {
        var dispatcherReady = true
        val executed = mutableListOf<Pair<GestureSource, Int>>()
        val dragEvents = mutableListOf<String>()
        val waveEvents = mutableListOf<Triple<WaveDetector.Direction, Boolean, String>>()
        val pinchEvents = mutableListOf<Pair<Boolean, String>>()
        val staticEvents = mutableListOf<Triple<HandLandmarkerHelper.StaticGesture, Boolean, String>>()
        val vibrations = mutableListOf<Boolean>()

        override fun isDispatcherReady(): Boolean = dispatcherReady

        override fun execute(source: GestureSource, action: Int) {
            executed.add(source to action)
        }

        override fun dragStart(x: Float, y: Float) {
            dragEvents.add("start:$x,$y")
        }

        override fun dragMove(x: Float, y: Float) {
            dragEvents.add("move:$x,$y")
        }

        override fun dragEnd(x: Float, y: Float) {
            dragEvents.add("end:$x,$y")
        }

        override fun onWaveDetected(
            direction: WaveDetector.Direction,
            effective: Boolean,
            reason: String
        ) {
            waveEvents.add(Triple(direction, effective, reason))
        }

        override fun onPinchDetected(effective: Boolean, reason: String) {
            pinchEvents.add(effective to reason)
        }

        override fun onStaticGestureDetected(
            gesture: HandLandmarkerHelper.StaticGesture,
            effective: Boolean,
            reason: String
        ) {
            staticEvents.add(Triple(gesture, effective, reason))
        }

        override fun onFeedbackVibrate(effective: Boolean) {
            vibrations.add(effective)
        }
    }

    private fun frame(
        palmX: Float = 0.5f,
        thumbTipX: Float = 0.2f,
        indexTipX: Float = 0.5f,
        dragX: Float = 100f,
        dragY: Float = 200f,
        isFist: Boolean = false,
        isOpenPalm: Boolean = false
    ) = GestureCoordinator.HandInput(
        palmX = palmX,
        thumbTipX = thumbTipX,
        thumbTipY = 0.5f,
        indexTipX = indexTipX,
        indexTipY = 0.5f,
        palmWidth = 0.2f,
        dragX = dragX,
        dragY = dragY,
        isFist = isFist,
        isOpenPalm = isOpenPalm
    )

    @Test
    fun staticGestureSuppressesPinchAndWave() {
        var now = 1000L
        val config = FakeConfig()
        val callbacks = RecordingCallbacks()
        val coordinator = GestureCoordinator(config, callbacks) { now }

        // Fist confirmFrames = 5; 同时给一个接近捏合的距离，验证握拳期间抑制捏合
        repeat(5) {
            now += 40L
            coordinator.processFrame(
                frame(
                    palmX = 0.2f + it * 0.1f,
                    thumbTipX = 0.5f,
                    indexTipX = 0.51f,
                    isFist = true
                )
            )
        }

        assertEquals(1, callbacks.staticEvents.size)
        assertEquals(HandLandmarkerHelper.StaticGesture.FIST, callbacks.staticEvents[0].first)
        assertTrue(callbacks.staticEvents[0].second)
        assertTrue(callbacks.pinchEvents.isEmpty())
        assertTrue(callbacks.waveEvents.isEmpty())
    }

    @Test
    fun dragThrottlesMovesAndEndsWhenHandLost() {
        var now = 1000L
        val config = FakeConfig().apply {
            pinchAction = GestureSettings.ACTION_DRAG
            fistEnabled = false
            palmEnabled = false
        }
        val callbacks = RecordingCallbacks()
        val coordinator = GestureCoordinator(config, callbacks) { now }

        // Pinch confirmFrames = 3
        repeat(3) {
            now += 30L
            coordinator.processFrame(frame(thumbTipX = 0.5f, indexTipX = 0.51f, dragX = 100f, dragY = 200f))
        }
        assertTrue(coordinator.isDragActive)
        assertEquals(listOf("start:100.0,200.0"), callbacks.dragEvents)

        // 50ms 内移动应被节流
        now += 50L
        coordinator.processFrame(frame(thumbTipX = 0.5f, indexTipX = 0.51f, dragX = 150f, dragY = 250f))
        assertEquals(1, callbacks.dragEvents.size)

        // 达到 100ms 间隔后应派发 move
        now += 60L
        coordinator.processFrame(frame(thumbTipX = 0.5f, indexTipX = 0.51f, dragX = 180f, dragY = 260f))
        assertEquals(listOf("start:100.0,200.0", "move:180.0,260.0"), callbacks.dragEvents)

        // 手消失时应以上一次已知坐标收尾
        coordinator.processFrame(null)
        assertFalse(coordinator.isDragActive)
        assertEquals(
            listOf("start:100.0,200.0", "move:180.0,260.0", "end:180.0,260.0"),
            callbacks.dragEvents
        )
    }

    @Test
    fun actionDisabledReportsReasonWithoutExecuting() {
        var now = 1000L
        val config = FakeConfig().apply {
            actionEnabled = false
            fistEnabled = false
            palmEnabled = false
            pinchEnabled = false
        }
        val callbacks = RecordingCallbacks()
        val coordinator = GestureCoordinator(config, callbacks) { now }

        coordinator.processFrame(frame(palmX = 0.2f))
        now += 30L
        coordinator.processFrame(frame(palmX = 0.38f))
        now += 30L
        coordinator.processFrame(frame(palmX = 0.55f))

        assertTrue(callbacks.executed.isEmpty())
        assertEquals(1, callbacks.waveEvents.size)
        assertEquals(WaveDetector.Direction.RIGHT, callbacks.waveEvents[0].first)
        assertFalse(callbacks.waveEvents[0].second)
        assertEquals("action_disabled", callbacks.waveEvents[0].third)
        assertEquals(listOf(false), callbacks.vibrations)
    }

    @Test
    fun disabledWaveDirectionIsSilentlyIgnored() {
        var now = 1000L
        val config = FakeConfig().apply {
            rightWaveEnabled = false
            fistEnabled = false
            palmEnabled = false
            pinchEnabled = false
        }
        val callbacks = RecordingCallbacks()
        val coordinator = GestureCoordinator(config, callbacks) { now }

        coordinator.processFrame(frame(palmX = 0.2f))
        now += 30L
        coordinator.processFrame(frame(palmX = 0.38f))
        now += 30L
        coordinator.processFrame(frame(palmX = 0.55f))

        assertTrue(callbacks.executed.isEmpty())
        assertTrue(callbacks.waveEvents.isEmpty())
        assertTrue(callbacks.vibrations.isEmpty())
    }
}
