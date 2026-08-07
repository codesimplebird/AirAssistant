package com.codesimplebird.airassistant

import org.junit.Assert.assertEquals
import org.junit.Test

class StaticGestureDetectorTest {

    @Test
    fun `pose held for confirm frames triggers once`() {
        val detector = StaticGestureDetector(confirmFrames = 5, debounceMs = 700)
        repeat(4) {
            assertEquals(StaticGestureDetector.State.NONE, detector.detect(true))
        }
        assertEquals(StaticGestureDetector.State.TRIGGERED, detector.detect(true))
    }

    @Test
    fun `holding pose stays in HOLDING without re-triggering`() {
        val detector = StaticGestureDetector(confirmFrames = 2, debounceMs = 700)
        detector.detect(true)
        assertEquals(StaticGestureDetector.State.TRIGGERED, detector.detect(true))
        repeat(3) {
            assertEquals(StaticGestureDetector.State.HOLDING, detector.detect(true))
        }
    }

    @Test
    fun `interrupted pose resets frame counter`() {
        val detector = StaticGestureDetector(confirmFrames = 5, debounceMs = 700)
        detector.detect(true)
        detector.detect(true)
        detector.detect(false)
        repeat(4) {
            assertEquals(StaticGestureDetector.State.NONE, detector.detect(true))
        }
        assertEquals(StaticGestureDetector.State.TRIGGERED, detector.detect(true))
    }

    @Test
    fun `second trigger within debounce window is DEBOUNCED`() {
        var now = 0L
        val detector = StaticGestureDetector(confirmFrames = 2, debounceMs = 700) { now }
        detector.detect(true)
        assertEquals(StaticGestureDetector.State.TRIGGERED, detector.detect(true))
        // 松开后立即再次进入姿态
        detector.detect(false)
        detector.detect(true)
        assertEquals(StaticGestureDetector.State.DEBOUNCED, detector.detect(true))
    }

    @Test
    fun `trigger after debounce window fires again`() {
        var now = 0L
        val detector = StaticGestureDetector(confirmFrames = 2, debounceMs = 700) { now }
        detector.detect(true)
        assertEquals(StaticGestureDetector.State.TRIGGERED, detector.detect(true))
        detector.detect(false)
        now = 800L
        detector.detect(true)
        assertEquals(StaticGestureDetector.State.TRIGGERED, detector.detect(true))
    }

    @Test
    fun `reset clears holding state`() {
        val detector = StaticGestureDetector(confirmFrames = 2, debounceMs = 700)
        detector.detect(true)
        assertEquals(StaticGestureDetector.State.TRIGGERED, detector.detect(true))
        detector.reset()
        detector.detect(false)
        assertEquals(StaticGestureDetector.State.NONE, detector.detect(true))
    }
}
