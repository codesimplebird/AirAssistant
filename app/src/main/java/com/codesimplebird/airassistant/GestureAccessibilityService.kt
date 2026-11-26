package com.codesimplebird.airassistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent

class GestureAccessibilityService : AccessibilityService() {

    /** 手势派发必须切回主线程：dispatchGesture 是同步 binder 调用，
     * 直接放在 visionExecutor（推理线程）会阻塞后续所有帧推理 */
    private val mainHandler = Handler(Looper.getMainLooper())

    companion object {

        private const val TAG = "GestureAccessibilityService"

        /** 拖拽 stroke 每段时长（ms），也是 move 事件的最小派发间隔 */
        const val DRAG_SEGMENT_MS = 100L

        /**
         * 必须 @Volatile：onServiceConnected/onDestroy 在系统 binder 线程回调，
         * 而 isConnected() 与手势派发在 visionExecutor 线程读取，
         * 普通 var 在弱内存模型下无可见性保证。
         */
        @Volatile
        var instance: GestureAccessibilityService? = null

        fun isConnected(): Boolean = instance != null

        fun swipeUp(source: GestureSource) {
            if (!GestureSettings.actionEnabled) return
            // 用局部引用，避免检查后、调用前 instance 被 onDestroy 置空
            val svc = instance
            if (svc == null) {
                Log.w(TAG, "swipeUp FAILED: AccessibilityService not enabled!")
                return
            }
            Log.d(TAG, "Executing swipeUp")
            svc.dispatchSwipe(source, true)
        }

        fun swipeDown(source: GestureSource) {
            if (!GestureSettings.actionEnabled) return
            val svc = instance
            if (svc == null) {
                Log.w(TAG, "swipeDown FAILED: AccessibilityService not enabled!")
                return
            }
            Log.d(TAG, "Executing swipeDown")
            svc.dispatchSwipe(source, false)
        }

        /** 单击（手势触发点击操作） */
        fun click(source: GestureSource) {
            if (!GestureSettings.actionEnabled) return
            val svc = instance
            if (svc == null) {
                Log.w(TAG, "click FAILED: AccessibilityService not enabled!")
                return
            }
            Log.d(TAG, "Executing click")
            svc.dispatchTap(source, 120)
        }

        /** 长按（手势触发长按操作） */
        fun longPress(source: GestureSource) {
            if (!GestureSettings.actionEnabled) return
            val svc = instance
            if (svc == null) {
                Log.w(TAG, "longPress FAILED: AccessibilityService not enabled!")
                return
            }
            Log.d(TAG, "Executing longPress")
            svc.dispatchLongPress(source)
        }

        /** 拖动开始：在指定像素坐标按下 */
        fun dragStart(x: Float, y: Float) {
            if (!GestureSettings.actionEnabled) return
            val svc = instance
            if (svc == null) {
                Log.w(TAG, "dragStart FAILED: AccessibilityService not enabled!")
                return
            }
            svc.dispatchDragStart(x, y)
        }

        /** 拖动中：移动到新的像素坐标（自动续接当前 stroke） */
        fun dragMove(x: Float, y: Float) {
            val svc = instance
            if (svc == null) {
                Log.w(TAG, "dragMove FAILED: AccessibilityService not enabled!")
                return
            }
            svc.dispatchDragMove(x, y)
        }

        /** 拖动结束：在指定像素坐标抬起 */
        fun dragEnd(x: Float, y: Float) {
            val svc = instance
            if (svc == null) {
                Log.w(TAG, "dragEnd FAILED: AccessibilityService not enabled!")
                return
            }
            svc.dispatchDragEnd(x, y)
        }

        /** 拖动状态：正在拖动中的 stroke 是否有效 */
        fun isDragging(): Boolean =
            instance?.dragStroke != null

        /**
         * 动作执行器（识别层经此解耦调用）：
         * 内部仍走上述静态入口，统一检查动作开关与服务连接。
         */
        val dispatcher: GestureActionDispatcher = object : GestureActionDispatcher {
            override fun isReady(): Boolean = isConnected()

            override fun execute(source: GestureSource, action: Int) {
                when (action) {
                    GestureSettings.ACTION_SWIPE_DOWN -> swipeDown(source)
                    GestureSettings.ACTION_CLICK -> click(source)
                    GestureSettings.ACTION_LONG_PRESS -> longPress(source)
                    else -> swipeUp(source)
                }
            }

            override fun dragStart(x: Float, y: Float) = GestureAccessibilityService.dragStart(x, y)

            override fun dragMove(x: Float, y: Float) = GestureAccessibilityService.dragMove(x, y)

            override fun dragEnd(x: Float, y: Float) = GestureAccessibilityService.dragEnd(x, y)
        }

    }

    /** 由推理线程调用；内部切主线程执行实际手势 */
    private fun dispatchSwipe(source: GestureSource, up: Boolean) {
        mainHandler.post { performSwipe(source, up) }
    }

    /** 派发系统手势；失败时记录日志（服务被停用/系统拒绝时返回 false） */
    private fun dispatch(gesture: GestureDescription, action: String): Boolean {
        val ok = dispatchGesture(gesture, null, null)
        if (!ok) {
            Log.w(TAG, "dispatchGesture FAILED: $action")
        }
        return ok
    }

    /** 由推理线程调用；内部切主线程执行点击 */
    private fun dispatchTap(source: GestureSource, durationMs: Long) {
        mainHandler.post { performTap(source, durationMs) }
    }

    /** 由推理线程调用；内部切主线程执行长按（长按位置/时长按手势来源独立配置） */
    private fun dispatchLongPress(source: GestureSource) {
        mainHandler.post {
            performTapAt(
                GestureSettings.longPressXPx(source).toFloat(),
                GestureSettings.longPressYPx(source).toFloat(),
                GestureSettings.longPressDurationMs(source)
            )
        }
    }

    // ─── 拖动（捏合+移动=拖动） ─────────────────────────

    /** 当前进行中的拖动 stroke；@Volatile 供 isDragging() 从推理线程读取 */
    @Volatile
    private var dragStroke: GestureDescription.StrokeDescription? = null

    private var dragElapsedMs: Long = 0L

    /** 上一段 stroke 的终点坐标：续接段必须以它为起点（continueStroke 连续性要求） */
    private var dragLastX = 0f
    private var dragLastY = 0f

    private fun dispatchDragStart(x: Float, y: Float) {
        mainHandler.post { performDragStart(x, y) }
    }

    private fun dispatchDragMove(x: Float, y: Float) {
        mainHandler.post { performDragMove(x, y) }
    }

    private fun dispatchDragEnd(x: Float, y: Float) {
        mainHandler.post { performDragEnd(x, y) }
    }

    private fun performDragStart(x: Float, y: Float) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) {
            // API 24-25 不支持分段续接 stroke，降级为普通点击避免 NoSuchMethodError 崩溃
            performTapAt(x, y, 120L)
            return
        }
        val path = Path()
        path.moveTo(x, y)
        val stroke = GestureDescription.StrokeDescription(
            path, 0L, DRAG_SEGMENT_MS, true
        )
        dragStroke = stroke
        dragElapsedMs = DRAG_SEGMENT_MS
        dragLastX = x
        dragLastY = y
        if (!dispatch(GestureDescription.Builder().addStroke(stroke).build(), "dragStart")) {
            dragStroke = null
            dragElapsedMs = 0L
        }
    }

    private fun performDragMove(x: Float, y: Float) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return
        val current = dragStroke ?: return
        // 续接段必须从上一段终点开始，否则系统可能拒绝或产生断点
        val path = Path()
        path.moveTo(dragLastX, dragLastY)
        path.lineTo(x, y)
        val next = current.continueStroke(path, dragElapsedMs, DRAG_SEGMENT_MS, true)
        dragStroke = next
        dragElapsedMs += DRAG_SEGMENT_MS
        dragLastX = x
        dragLastY = y
        if (!dispatch(GestureDescription.Builder().addStroke(next).build(), "dragMove")) {
            dragStroke = null
            dragElapsedMs = 0L
        }
    }

    private fun performDragEnd(x: Float, y: Float) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return
        val current = dragStroke ?: return
        val path = Path()
        path.moveTo(dragLastX, dragLastY)
        path.lineTo(x, y)
        val final = current.continueStroke(path, dragElapsedMs, DRAG_SEGMENT_MS, false)
        dragStroke = null
        dragElapsedMs = 0L
        dispatch(GestureDescription.Builder().addStroke(final).build(), "dragEnd")
    }

    /** 拖拽 move 事件注入节流：连续帧派发间隔（ms） */
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.d("GestureService", "Accessibility Connected")
    }

    override fun onAccessibilityEvent(
        event: AccessibilityEvent?
    ) {
    }

    override fun onInterrupt() {
    }

    /**
     * 用户在系统设置中关闭无障碍服务时，系统解绑服务。
     * 必须清空 instance，否则 isConnected() 假阳性：
     * 界面显示"已生效"但 dispatchGesture 实际失败。
     */
    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        Log.d("GestureService", "Accessibility Unbound")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        Log.d("GestureService", "Accessibility Destroyed")
        super.onDestroy()
    }

    /**
     * 屏幕内滑动：起点/终点/X 位置/时长全部取自 GestureSettings（可配置），
     * 按实际屏幕尺寸换算，适配不同分辨率与横竖屏。
     */
    private fun performSwipe(
        source: GestureSource,
        up: Boolean
    ) {

        val metrics = resources.displayMetrics
        val x = metrics.widthPixels * GestureSettings.swipeXPercent(source) / 100f
        val yStart = metrics.heightPixels * GestureSettings.swipeStartYPercent(source) / 100f
        val yEnd = metrics.heightPixels * GestureSettings.swipeEndYPercent(source) / 100f
        val duration = GestureSettings.swipeDurationMs(source)

        val path = Path()

        if (up) {
            // 从下往上滑
            path.moveTo(x, yStart)
            path.lineTo(x, yEnd)
        } else {
            // 从上往下滑
            path.moveTo(x, yEnd)
            path.lineTo(x, yStart)
        }

        val gesture =
            GestureDescription.Builder()
                .addStroke(
                    GestureDescription.StrokeDescription(
                        path,
                        0,
                        duration
                    )
                )
                .build()

        dispatch(gesture, "swipe(up=$up)")

    }

    /**
     * 屏幕点击：保持按压 durationMs，位置取自点击 X/Y 配置（像素）。
     */
    private fun performTap(source: GestureSource, durationMs: Long) {
        performTapAt(
            GestureSettings.clickXPx(source).toFloat(),
            GestureSettings.clickYPx(source).toFloat(),
            durationMs
        )
    }

    /**
     * 在指定像素坐标执行点击/长按。
     */
    private fun performTapAt(x: Float, y: Float, durationMs: Long) {
        val path = Path()
        path.moveTo(x, y)

        val gesture =
            GestureDescription.Builder()
                .addStroke(
                    GestureDescription.StrokeDescription(
                        path,
                        0,
                        durationMs
                    )
                )
                .build()

        dispatch(gesture, "tap($x,$y,${durationMs}ms)")
    }

}
