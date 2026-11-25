package com.codesimplebird.airassistant

import org.junit.Assert.assertEquals
import org.junit.Test

class GestureSettingsTest {

    @Test
    fun updateThresholdsClampWithinValidBounds() {
        GestureSettings.updateSwipeCooldownMs(100L)
        assertEquals(GestureSettings.MIN_SWIPE_COOLDOWN_MS, GestureSettings.swipeCooldownMs)
        GestureSettings.updateSwipeCooldownMs(99999L)
        assertEquals(GestureSettings.MAX_SWIPE_COOLDOWN_MS, GestureSettings.swipeCooldownMs)

        GestureSettings.updatePinchThreshold(0.01f)
        assertEquals(GestureSettings.MIN_PINCH_THRESHOLD, GestureSettings.pinchThreshold, 1e-6f)
        GestureSettings.updatePinchThreshold(2.0f)
        assertEquals(GestureSettings.MAX_PINCH_THRESHOLD, GestureSettings.pinchThreshold, 1e-6f)

        GestureSettings.updateWaveMinDistance(0.01f)
        assertEquals(GestureSettings.MIN_WAVE_MIN_DISTANCE, GestureSettings.waveMinDistance, 1e-6f)
        GestureSettings.updateWaveMinDistance(2.0f)
        assertEquals(GestureSettings.MAX_WAVE_MIN_DISTANCE, GestureSettings.waveMinDistance, 1e-6f)

        GestureSettings.updateWaveMinSpeed(0.00001f)
        assertEquals(GestureSettings.MIN_WAVE_MIN_SPEED, GestureSettings.waveMinSpeed, 1e-6f)
        GestureSettings.updateWaveMinSpeed(1.0f)
        assertEquals(GestureSettings.MAX_WAVE_MIN_SPEED, GestureSettings.waveMinSpeed, 1e-6f)

        GestureSettings.updateFistBendRatio(0.01f)
        assertEquals(GestureSettings.MIN_FIST_BEND_RATIO, GestureSettings.fistBendRatio, 1e-6f)
        GestureSettings.updateFistBendRatio(5.0f)
        assertEquals(GestureSettings.MAX_FIST_BEND_RATIO, GestureSettings.fistBendRatio, 1e-6f)

        GestureSettings.updatePalmExtendRatio(0.01f)
        assertEquals(GestureSettings.MIN_PALM_EXTEND_RATIO, GestureSettings.palmExtendRatio, 1e-6f)
        GestureSettings.updatePalmExtendRatio(5.0f)
        assertEquals(GestureSettings.MAX_PALM_EXTEND_RATIO, GestureSettings.palmExtendRatio, 1e-6f)
    }

    @Test
    fun updateActionsAndUnitsClampWithinRange() {
        GestureSettings.updateRightWaveAction(-1)
        assertEquals(0, GestureSettings.rightWaveAction)
        GestureSettings.updateRightWaveAction(99)
        assertEquals(3, GestureSettings.rightWaveAction)

        GestureSettings.updatePinchAction(GestureSettings.ACTION_DRAG)
        assertEquals(GestureSettings.ACTION_DRAG, GestureSettings.pinchAction)

        GestureSettings.updatePositionUnit(GestureSource.RIGHT_WAVE, 5)
        assertEquals(1, GestureSettings.positionUnit(GestureSource.RIGHT_WAVE))
        GestureSettings.updatePositionUnit(GestureSource.RIGHT_WAVE, -3)
        assertEquals(0, GestureSettings.positionUnit(GestureSource.RIGHT_WAVE))

        GestureSettings.updateHudOpacityPercent(10)
        assertEquals(GestureSettings.MIN_HUD_OPACITY_PERCENT, GestureSettings.hudOpacityPercent)
        GestureSettings.updateHudOpacityPercent(150)
        assertEquals(GestureSettings.MAX_HUD_OPACITY_PERCENT, GestureSettings.hudOpacityPercent)
    }
}
