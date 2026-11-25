package com.codesimplebird.airassistant

import android.os.SystemClock

/**
 * 纯 Kotlin 手势仲裁与状态协调器：
 * 将多手势互斥优先级（静态手势 > 捏合/拖拽 > 挥手）、冷却提示节流与拖拽状态机
 * 从 [HandLandmarkerHelper] 抽离，不持有 Android Context/View，支持注入时钟进行离线单元测试。
 */
class GestureCoordinator(
    private val config: Config,
    private val callbacks: Callbacks,
    private val nowProvider: () -> Long = { SystemClock.uptimeMillis() }
) {
    interface Config {
        val gestureEnabled: Boolean
        val actionEnabled: Boolean
        val rightWaveEnabled: Boolean
        val leftWaveEnabled: Boolean
        val pinchEnabled: Boolean
        val fistEnabled: Boolean
        val palmEnabled: Boolean
        val rightWaveAction: Int
        val leftWaveAction: Int
        val pinchAction: Int
        val fistAction: Int
        val palmAction: Int
        val swipeCooldownMs: Long
        val waveMinDistance: Float
        val waveMinSpeed: Float
        val pinchThreshold: Float
    }

    interface Callbacks {
        fun isDispatcherReady(): Boolean
        fun execute(source: GestureSource, action: Int)
        fun dragStart(x: Float, y: Float)
        fun dragMove(x: Float, y: Float)
        fun dragEnd(x: Float, y: Float)
        fun onWaveDetected(direction: WaveDetector.Direction, effective: Boolean, reason: String)
        fun onPinchDetected(effective: Boolean, reason: String)
        fun onStaticGestureDetected(
            gesture: HandLandmarkerHelper.StaticGesture,
            effective: Boolean,
            reason: String
        )
        fun onFeedbackVibrate(effective: Boolean)
    }

    data class HandInput(
        val palmX: Float,
        val thumbTipX: Float,
        val thumbTipY: Float,
        val indexTipX: Float,
        val indexTipY: Float,
        val palmWidth: Float,
        val dragX: Float,
        val dragY: Float,
        val isFist: Boolean,
        val isOpenPalm: Boolean
    )

    private data class StaticResult(
        val fist: StaticGestureDetector.State,
        val palm: StaticGestureDetector.State
    ) {
        val active: Boolean
            get() = fist != StaticGestureDetector.State.NONE ||
                palm != StaticGestureDetector.State.NONE
    }

    private val waveDetector = WaveDetector(nowProvider = nowProvider)
    private val pinchDetector = PinchDetector(nowProvider = nowProvider)
    private val fistDetector = StaticGestureDetector(nowProvider = nowProvider)
    private val palmDetector = StaticGestureDetector(nowProvider = nowProvider)

    private var lastDebounceNotifyTime = 0L
    private var dragActive = false
    private var dragLastMoveTime = 0L
    private var dragLastX = 0f
    private var dragLastY = 0f

    val isDragActive: Boolean
        get() = dragActive

    fun processFrame(input: HandInput?) {
        if (input == null) {
            pinchDetector.reset()
            waveDetector.reset()
            fistDetector.reset()
            palmDetector.reset()
            if (dragActive) {
                dragActive = false
                callbacks.dragEnd(dragLastX, dragLastY)
            }
            return
        }

        // 静态手势（握拳/张掌）优先检测：姿态激活期间抑制捏合与挥手；
        // 拖拽进行中不检测静态手势，防止张掌误触发中断拖拽。
        val static = if (dragActive) {
            StaticResult(
                StaticGestureDetector.State.NONE,
                StaticGestureDetector.State.NONE
            )
        } else {
            detectStaticGestures(input.isFist, input.isOpenPalm)
        }
        if (static.active) {
            pinchDetector.reset()
            waveDetector.reset()
        }

        val pinch = if (config.pinchEnabled && !static.active) {
            pinchDetector.pinchThreshold = config.pinchThreshold
            pinchDetector.detect(
                thumbTipX = input.thumbTipX,
                thumbTipY = input.thumbTipY,
                indexTipX = input.indexTipX,
                indexTipY = input.indexTipY,
                palmWidth = input.palmWidth
            )
        } else {
            pinchDetector.reset()
            if (dragActive) {
                endDrag(dragLastX, dragLastY)
            }
            PinchDetector.Result(PinchDetector.State.NONE, Float.POSITIVE_INFINITY)
        }

        if (pinch.state != PinchDetector.State.NONE) {
            waveDetector.reset()
            if (config.pinchAction == GestureSettings.ACTION_DRAG) {
                handlePinchDrag(pinch.state, input.dragX, input.dragY)
            } else {
                handlePinch(pinch.state)
            }
        }

        if (pinch.state == PinchDetector.State.NONE && !static.active && !dragActive) {
            processWave(input.palmX)
        }
    }

    private fun processWave(palmX: Float) {
        waveDetector.debounceMs = config.swipeCooldownMs
        waveDetector.minDistance = config.waveMinDistance
        waveDetector.minSpeed = config.waveMinSpeed
        val wave = waveDetector.detect(palmX)

        if (wave.state != WaveDetector.State.DETECTED &&
            wave.state != WaveDetector.State.DEBOUNCED
        ) {
            return
        }

        val direction = wave.direction
        val directionEnabled = when (direction) {
            WaveDetector.Direction.RIGHT -> config.rightWaveEnabled
            WaveDetector.Direction.LEFT -> config.leftWaveEnabled
            else -> true
        }
        if (!directionEnabled) {
            waveDetector.reset()
            return
        }

        var effective = false
        var reason = ""
        when (wave.state) {
            WaveDetector.State.DEBOUNCED -> {
                val now = nowProvider()
                if (now - lastDebounceNotifyTime >= DEBOUNCE_NOTIFY_INTERVAL_MS) {
                    lastDebounceNotifyTime = now
                    reason = "cooldown"
                }
            }
            WaveDetector.State.DETECTED -> {
                when {
                    !config.gestureEnabled -> waveDetector.reset()
                    !config.actionEnabled -> reason = "action_disabled"
                    !callbacks.isDispatcherReady() -> reason = "accessibility_off"
                    else -> {
                        effective = true
                        val source = if (direction == WaveDetector.Direction.RIGHT) {
                            GestureSource.RIGHT_WAVE
                        } else {
                            GestureSource.LEFT_WAVE
                        }
                        val action = when (direction) {
                            WaveDetector.Direction.RIGHT -> config.rightWaveAction
                            WaveDetector.Direction.LEFT -> config.leftWaveAction
                            else -> GestureSettings.ACTION_SWIPE_UP
                        }
                        callbacks.execute(source, action)
                    }
                }
            }
            else -> {}
        }
        if (effective || reason.isNotEmpty()) {
            callbacks.onFeedbackVibrate(effective)
            callbacks.onWaveDetected(direction, effective, reason)
        }
    }

    private fun handlePinch(state: PinchDetector.State) {
        var effective = false
        var reason = ""
        when (state) {
            PinchDetector.State.DEBOUNCED -> reason = "cooldown"
            PinchDetector.State.RELEASED -> when {
                !config.gestureEnabled || !config.pinchEnabled -> return
                !config.actionEnabled -> reason = "action_disabled"
                !callbacks.isDispatcherReady() -> reason = "accessibility_off"
                else -> {
                    effective = true
                    callbacks.execute(GestureSource.PINCH, config.pinchAction)
                }
            }
            else -> return
        }
        if (effective || reason.isNotEmpty()) {
            callbacks.onFeedbackVibrate(effective)
            callbacks.onPinchDetected(effective, reason)
        }
    }

    private fun handlePinchDrag(state: PinchDetector.State, dragX: Float, dragY: Float) {
        if (!config.gestureEnabled || !config.pinchEnabled || !callbacks.isDispatcherReady()) {
            endDrag(dragLastX, dragLastY)
            return
        }
        when (state) {
            PinchDetector.State.PINCHING -> {
                val now = nowProvider()
                if (!dragActive) {
                    dragActive = true
                    dragLastX = dragX
                    dragLastY = dragY
                    dragLastMoveTime = now
                    callbacks.dragStart(dragX, dragY)
                } else if (now - dragLastMoveTime >= DRAG_MOVE_INTERVAL_MS) {
                    dragLastMoveTime = now
                    dragLastX = dragX
                    dragLastY = dragY
                    callbacks.dragMove(dragX, dragY)
                }
            }
            PinchDetector.State.RELEASED,
            PinchDetector.State.DEBOUNCED,
            PinchDetector.State.NONE -> endDrag(dragX, dragY)
        }
    }

    private fun endDrag(x: Float, y: Float) {
        if (!dragActive) return
        dragActive = false
        callbacks.dragEnd(x, y)
        callbacks.onFeedbackVibrate(true)
        callbacks.onPinchDetected(true, "")
    }

    private fun detectStaticGestures(isFist: Boolean, isOpenPalm: Boolean): StaticResult {
        if (!config.gestureEnabled) {
            fistDetector.reset()
            palmDetector.reset()
            return StaticResult(StaticGestureDetector.State.NONE, StaticGestureDetector.State.NONE)
        }
        val fistState = if (config.fistEnabled) {
            fistDetector.detect(isFist)
        } else {
            fistDetector.reset()
            StaticGestureDetector.State.NONE
        }
        val palmState = if (config.palmEnabled) {
            palmDetector.detect(isOpenPalm)
        } else {
            palmDetector.reset()
            StaticGestureDetector.State.NONE
        }
        dispatchStaticState(HandLandmarkerHelper.StaticGesture.FIST, fistState, config.fistAction)
        dispatchStaticState(HandLandmarkerHelper.StaticGesture.PALM, palmState, config.palmAction)
        return StaticResult(fistState, palmState)
    }

    private fun dispatchStaticState(
        gesture: HandLandmarkerHelper.StaticGesture,
        state: StaticGestureDetector.State,
        action: Int
    ) {
        when (state) {
            StaticGestureDetector.State.TRIGGERED -> {
                val effective = config.gestureEnabled && config.actionEnabled &&
                    callbacks.isDispatcherReady()
                val reason = when {
                    !config.gestureEnabled -> "disabled"
                    !config.actionEnabled -> "action_disabled"
                    !callbacks.isDispatcherReady() -> "accessibility_off"
                    else -> ""
                }
                handleStaticGesture(gesture, action, effective, reason)
            }
            StaticGestureDetector.State.DEBOUNCED -> {
                handleStaticGesture(gesture, action, effective = false, reason = "cooldown")
            }
            else -> {}
        }
    }

    private fun handleStaticGesture(
        gesture: HandLandmarkerHelper.StaticGesture,
        action: Int,
        effective: Boolean,
        reason: String
    ) {
        waveDetector.reset()
        if (effective) {
            val source = if (gesture == HandLandmarkerHelper.StaticGesture.FIST) {
                GestureSource.FIST
            } else {
                GestureSource.PALM
            }
            callbacks.execute(source, action)
        }
        callbacks.onFeedbackVibrate(effective)
        callbacks.onStaticGestureDetected(gesture, effective, reason)
    }

    companion object {
        private const val DEBOUNCE_NOTIFY_INTERVAL_MS = 400L
        private const val DRAG_MOVE_INTERVAL_MS = 100L
    }
}
