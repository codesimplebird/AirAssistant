package com.codesimplebird.airassistant

/**
 * 静态手势（握拳/张掌）触发状态机：姿态保持 N 帧后触发一次，
 * 触发后保持姿态不再重复触发；去抖窗口内重复进入返回 DEBOUNCED。
 */
class StaticGestureDetector(
    private val confirmFrames: Int = DEFAULT_CONFIRM_FRAMES,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
    private val nowProvider: () -> Long = { android.os.SystemClock.uptimeMillis() }
) {
    enum class State {
        NONE,
        HOLDING,
        TRIGGERED,
        DEBOUNCED
    }

    private var poseFrames = 0
    private var holding = false
    private var lastTriggerTime = Long.MIN_VALUE

    fun detect(pose: Boolean): State {
        if (!pose) {
            poseFrames = 0
            holding = false
            return State.NONE
        }
        if (holding) return State.HOLDING

        poseFrames++
        if (poseFrames < confirmFrames) return State.NONE

        poseFrames = 0
        holding = true
        val now = nowProvider()
        if (lastTriggerTime != Long.MIN_VALUE && now - lastTriggerTime < debounceMs) {
            return State.DEBOUNCED
        }
        lastTriggerTime = now
        return State.TRIGGERED
    }

    /** 手消失或进入其他手势时重置，防止残留状态误触发 */
    fun reset() {
        poseFrames = 0
        holding = false
    }

    companion object {
        const val DEFAULT_CONFIRM_FRAMES = 5
        const val DEFAULT_DEBOUNCE_MS = 700L
    }
}
