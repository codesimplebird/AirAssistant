package com.codesimplebird.airassistant

/**
 * 手势动作执行器：识别层（HandLandmarkerHelper）只产生动作事件，
 * 由执行层（GestureAccessibilityService）消费——解耦"检测"与"系统控制"。
 *
 * 新增手势/动作时只需扩展事件语义，执行层内部实现可替换（如后续加确认模式、事件日志）。
 */
interface GestureActionDispatcher {

    /** 执行层是否就绪（无障碍服务已连接且可派发手势） */
    fun isReady(): Boolean

    /** 一次性动作：上滑/下滑/点击/长按（action 取值 GestureSettings.ACTION_*） */
    fun execute(source: GestureSource, action: Int)

    /** 拖动（捏合按住并移动）：按下 / 移动 / 抬起，坐标为单位像素 */
    fun dragStart(x: Float, y: Float)

    fun dragMove(x: Float, y: Float)

    fun dragEnd(x: Float, y: Float)
}
