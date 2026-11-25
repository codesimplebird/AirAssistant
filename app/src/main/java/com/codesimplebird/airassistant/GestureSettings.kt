package com.codesimplebird.airassistant

import android.content.Context
import android.util.Log

/**
 * 手势操作设置（进程内共享 + SharedPreferences 持久化）。
 *
 * - gestureEnabled：是否允许手势控制手机（默认开）
 * - swipeCooldownMs：滑动冷却间隔，上一次滑动后该时间内忽略新检测，
 *   防止挥手后收手回滑触发反向滑动（默认 1s，范围 0.5~3s）
 */
object GestureSettings {

    private const val PREFS_NAME = "gesture_settings"
    private const val KEY_GESTURE_ENABLED = "gesture_enabled"
    private const val KEY_ACTION_ENABLED = "action_enabled"
    private const val KEY_SWIPE_COOLDOWN_MS = "swipe_cooldown_ms"
    private const val KEY_SHOW_HINT = "show_hint"
    private const val KEY_HINT_IN_BACKGROUND = "hint_in_background"
    private const val KEY_HINT_DURATION_MS = "hint_duration_ms"
    private const val KEY_FLOATING_WINDOW = "floating_window"
    private const val KEY_VIBRATION = "vibration"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_SWIPE_X_PERCENT = "swipe_x_percent"
    private const val KEY_SWIPE_START_Y_PERCENT = "swipe_start_y_percent"
    private const val KEY_SWIPE_END_Y_PERCENT = "swipe_end_y_percent"
    private const val KEY_SWIPE_DURATION_MS = "swipe_duration_ms"
    private const val KEY_CAMERA_PREVIEW = "camera_preview"
    private const val KEY_HUD_OPACITY_PERCENT = "hud_opacity_percent"
    private const val KEY_RIGHT_WAVE_ENABLED = "right_wave_enabled"
    private const val KEY_LEFT_WAVE_ENABLED = "left_wave_enabled"
    private const val KEY_RIGHT_WAVE_ACTION = "right_wave_action"
    private const val KEY_LEFT_WAVE_ACTION = "left_wave_action"
    private const val KEY_PINCH_ENABLED = "pinch_enabled"
    private const val KEY_PINCH_ACTION = "pinch_action"
    private const val KEY_FIST_ENABLED = "fist_enabled"
    private const val KEY_FIST_ACTION = "fist_action"
    private const val KEY_PALM_ENABLED = "palm_enabled"
    private const val KEY_PALM_ACTION = "palm_action"
    private const val KEY_FIST_BEND_RATIO = "fist_bend_ratio"
    private const val KEY_PALM_EXTEND_RATIO = "palm_extend_ratio"
    private const val KEY_PERFORMANCE_MODE = "performance_mode"
    private const val KEY_WAVE_MIN_DISTANCE = "wave_min_distance"
    private const val KEY_WAVE_MIN_SPEED = "wave_min_speed"
    private const val KEY_PINCH_THRESHOLD = "pinch_threshold"
    private const val KEY_CLICK_X_PX = "click_x_px"
    private const val KEY_CLICK_Y_PX = "click_y_px"
    private const val KEY_LONGPRESS_X_PX = "longpress_x_px"
    private const val KEY_LONGPRESS_Y_PX = "longpress_y_px"
    private const val KEY_LONGPRESS_DURATION_MS = "longpress_duration_ms"
    private const val KEY_POSITION_UNIT = "position_unit"
    private const val KEY_SHOW_DEBUG_ON_MAIN = "show_debug_on_main"
    /** 旧版本（百分比存储）迁移用 key */
    private const val KEY_CLICK_X_PERCENT_LEGACY = "click_x_percent"
    private const val KEY_CLICK_Y_PERCENT_LEGACY = "click_y_percent"

    const val DEFAULT_SHOW_DEBUG_ON_MAIN = false
    const val DEFAULT_HUD_OPACITY_PERCENT = 90
    const val MIN_HUD_OPACITY_PERCENT = 50
    const val MAX_HUD_OPACITY_PERCENT = 100
    const val STEP_HUD_OPACITY_PERCENT = 10
    const val DEFAULT_GESTURE_ENABLED = true
    const val DEFAULT_ACTION_ENABLED = true
    const val DEFAULT_SWIPE_COOLDOWN_MS = 1000L
    const val MIN_SWIPE_COOLDOWN_MS = 500L
    const val MAX_SWIPE_COOLDOWN_MS = 3000L
    const val COOLDOWN_STEP_MS = 500L

    const val DEFAULT_SHOW_HINT = true
    const val DEFAULT_HINT_IN_BACKGROUND = false
    const val DEFAULT_HINT_DURATION_MS = 2500L
    const val MIN_HINT_DURATION_MS = 1500L
    const val MAX_HINT_DURATION_MS = 5000L
    const val HINT_DURATION_STEP_MS = 500L
    const val DEFAULT_FLOATING_WINDOW = false
    const val DEFAULT_VIBRATION = false
    const val THEME_LIGHT = 0
    const val THEME_DARK = 1
    const val THEME_CYBER = 2
    const val DEFAULT_THEME_MODE = THEME_LIGHT

    const val PERFORMANCE_AUTO = 0
    const val PERFORMANCE_POWER_SAVING = 1
    const val PERFORMANCE_STANDARD = 2
    const val PERFORMANCE_HIGH_RESPONSE = 3
    const val DEFAULT_PERFORMANCE_MODE = PERFORMANCE_AUTO

    /** Android PowerManager thermal status: SEVERE and above. */
    private const val THERMAL_STATUS_SEVERE = 3

    /** 滑动 X 位置（屏幕宽度百分比，居中=50） */
    const val DEFAULT_SWIPE_X_PERCENT = 50
    const val MIN_SWIPE_X_PERCENT = 5
    const val MAX_SWIPE_X_PERCENT = 95
    const val SWIPE_POSITION_STEP = 5

    /** 滑动起点 Y（屏幕底部百分比，向上/下滑的起始侧） */
    const val DEFAULT_SWIPE_START_Y_PERCENT = 85
    const val MIN_SWIPE_START_Y_PERCENT = 60
    const val MAX_SWIPE_START_Y_PERCENT = 95

    /** 滑动终点 Y（屏幕顶部百分比，向上/下滑的结束侧） */
    const val DEFAULT_SWIPE_END_Y_PERCENT = 15
    const val MIN_SWIPE_END_Y_PERCENT = 5
    const val MAX_SWIPE_END_Y_PERCENT = 40

    /** 滑动时长 ms（越小越快） */
    const val DEFAULT_SWIPE_DURATION_MS = 400L
    const val MIN_SWIPE_DURATION_MS = 100L
    const val MAX_SWIPE_DURATION_MS = 1000L
    const val SWIPE_DURATION_STEP_MS = 50L

    const val DEFAULT_CAMERA_PREVIEW = true
    const val DEFAULT_RIGHT_WAVE_ENABLED = true
    const val DEFAULT_LEFT_WAVE_ENABLED = true
    const val DEFAULT_PINCH_ENABLED = false
    /** 操作：0=上滑 1=下滑 2=点击 3=长按 4=拖动（仅捏合） */
    const val ACTION_SWIPE_UP = 0
    const val ACTION_SWIPE_DOWN = 1
    const val ACTION_CLICK = 2
    const val ACTION_LONG_PRESS = 3
    const val ACTION_DRAG = 4
    const val DEFAULT_RIGHT_WAVE_ACTION = ACTION_SWIPE_UP
    const val DEFAULT_LEFT_WAVE_ACTION = ACTION_SWIPE_DOWN
    /** 捏合操作默认值：点击 */
    const val DEFAULT_PINCH_ACTION = ACTION_CLICK
    /** 握拳手势（2.0）：默认关闭，由用户按需开启 */
    const val DEFAULT_FIST_ENABLED = false
    const val DEFAULT_FIST_ACTION = ACTION_CLICK
    /** 张掌手势（2.0）：默认关闭，由用户按需开启 */
    const val DEFAULT_PALM_ENABLED = false
    const val DEFAULT_PALM_ACTION = ACTION_SWIPE_DOWN
    /** 握拳判定阈值：指尖-掌心距/掌宽 低于该值视为握拳（越大越容易触发） */
    const val DEFAULT_FIST_BEND_RATIO = 0.55f
    const val MIN_FIST_BEND_RATIO = 0.35f
    const val MAX_FIST_BEND_RATIO = 0.75f
    const val FIST_BEND_RATIO_STEP = 0.05f
    /** 张掌判定阈值：指尖-掌心距/掌宽 高于该值视为张掌（越小越容易触发） */
    const val DEFAULT_PALM_EXTEND_RATIO = 0.85f
    const val MIN_PALM_EXTEND_RATIO = 0.65f
    const val MAX_PALM_EXTEND_RATIO = 0.95f
    const val PALM_EXTEND_RATIO_STEP = 0.05f
    /** 挥手幅度（归一化位移，越大越迟钝） */
    const val DEFAULT_WAVE_MIN_DISTANCE = 0.20f
    const val MIN_WAVE_MIN_DISTANCE = 0.10f
    const val MAX_WAVE_MIN_DISTANCE = 0.30f
    const val WAVE_MIN_DISTANCE_STEP = 0.05f
    /** 挥手速度阈值（/ms，越小越灵敏） */
    const val DEFAULT_WAVE_MIN_SPEED = 0.0006f
    const val MIN_WAVE_MIN_SPEED = 0.0003f
    const val MAX_WAVE_MIN_SPEED = 0.0009f
    const val WAVE_MIN_SPEED_STEP = 0.0001f
    /** 捏合识别阈值（归一化距离，越小越难触发） */
    const val DEFAULT_PINCH_THRESHOLD = 0.35f
    const val MIN_PINCH_THRESHOLD = 0.25f
    const val MAX_PINCH_THRESHOLD = 0.45f
    const val PINCH_THRESHOLD_STEP = 0.05f
    /** 位置单位：0=百分比 1=像素坐标 */
    const val UNIT_PERCENT = 0
    const val UNIT_PIXEL = 1
    const val DEFAULT_POSITION_UNIT = UNIT_PERCENT
    /** 点击/长按位置默认值（像素，1080x2340 屏幕下 50% = 540/1170） */
    const val DEFAULT_CLICK_X_PX = 540
    const val DEFAULT_CLICK_Y_PX = 1170
    const val DEFAULT_LONGPRESS_X_PX = 540
    const val DEFAULT_LONGPRESS_Y_PX = 1170
    /** 像素模式步进 */
    const val POSITION_STEP_PX = 50
    const val DEFAULT_LONGPRESS_DURATION_MS = 800L
    const val MIN_LONGPRESS_DURATION_MS = 400L
    const val MAX_LONGPRESS_DURATION_MS = 1500L
    const val LONGPRESS_DURATION_STEP_MS = 100L

    @Volatile
    private var appContext: Context? = null

    @Volatile
    var gestureEnabled: Boolean = DEFAULT_GESTURE_ENABLED

    /** 操作执行开关：关闭后识别仍进行、提示仍显示，但滑动/点击/长按/拖动不会真正作用于屏幕 */
    @Volatile
    var actionEnabled: Boolean = DEFAULT_ACTION_ENABLED

    @Volatile
    var swipeCooldownMs: Long = DEFAULT_SWIPE_COOLDOWN_MS

    @Volatile
    var showHint: Boolean = DEFAULT_SHOW_HINT

    @Volatile
    var hintInBackground: Boolean = DEFAULT_HINT_IN_BACKGROUND

    @Volatile
    var hintDurationMs: Long = DEFAULT_HINT_DURATION_MS

    @Volatile
    var floatingWindowEnabled: Boolean = DEFAULT_FLOATING_WINDOW

    @Volatile
    var vibrationEnabled: Boolean = DEFAULT_VIBRATION

    @Volatile
    var themeMode: Int = DEFAULT_THEME_MODE

    /** 性能模式：自动 / 省电 / 标准 / 高响应 */
    @Volatile
    var performanceMode: Int = DEFAULT_PERFORMANCE_MODE

    /** 由前台服务更新的系统温度等级，低版本保持 0。 */
    @Volatile
    private var thermalStatus: Int = 0

    // ── 每个手势独立的一套位置/时长参数（右挥/左挥/捏合/握拳/张掌互不影响） ──
    private val swipeXPercentArr = IntArray(GestureSource.values().size) { DEFAULT_SWIPE_X_PERCENT }
    private val swipeStartYPercentArr = IntArray(GestureSource.values().size) { DEFAULT_SWIPE_START_Y_PERCENT }
    private val swipeEndYPercentArr = IntArray(GestureSource.values().size) { DEFAULT_SWIPE_END_Y_PERCENT }
    private val swipeDurationMsArr = LongArray(GestureSource.values().size) { DEFAULT_SWIPE_DURATION_MS }
    private val clickXPxArr = IntArray(GestureSource.values().size) { DEFAULT_CLICK_X_PX }
    private val clickYPxArr = IntArray(GestureSource.values().size) { DEFAULT_CLICK_Y_PX }
    private val longPressXPxArr = IntArray(GestureSource.values().size) { DEFAULT_LONGPRESS_X_PX }
    private val longPressYPxArr = IntArray(GestureSource.values().size) { DEFAULT_LONGPRESS_Y_PX }
    private val longPressDurationMsArr = LongArray(GestureSource.values().size) { DEFAULT_LONGPRESS_DURATION_MS }
    private val positionUnitArr = IntArray(GestureSource.values().size) { DEFAULT_POSITION_UNIT }

    @Synchronized fun swipeXPercent(s: GestureSource): Int = swipeXPercentArr[s.ordinal]
    @Synchronized fun swipeStartYPercent(s: GestureSource): Int = swipeStartYPercentArr[s.ordinal]
    @Synchronized fun swipeEndYPercent(s: GestureSource): Int = swipeEndYPercentArr[s.ordinal]
    @Synchronized fun swipeDurationMs(s: GestureSource): Long = swipeDurationMsArr[s.ordinal]
    @Synchronized fun clickXPx(s: GestureSource): Int = clickXPxArr[s.ordinal]
    @Synchronized fun clickYPx(s: GestureSource): Int = clickYPxArr[s.ordinal]
    @Synchronized fun longPressXPx(s: GestureSource): Int = longPressXPxArr[s.ordinal]
    @Synchronized fun longPressYPx(s: GestureSource): Int = longPressYPxArr[s.ordinal]
    @Synchronized fun longPressDurationMs(s: GestureSource): Long = longPressDurationMsArr[s.ordinal]
    @Synchronized fun positionUnit(s: GestureSource): Int = positionUnitArr[s.ordinal]

    /** 前台相机画面开关（关闭后前台显示占位，后台服务继续识别） */
    @Volatile
    var cameraPreviewEnabled: Boolean = DEFAULT_CAMERA_PREVIEW

    /** 是否在主界面显示调试参数（默认关闭，保持极简沉浸 HUD） */
    @Volatile
    var showDebugOnMain: Boolean = DEFAULT_SHOW_DEBUG_ON_MAIN

    /** 主界面悬浮 HUD 不透明度百分比（50~100%，默认 90%） */
    @Volatile
    var hudOpacityPercent: Int = DEFAULT_HUD_OPACITY_PERCENT

    /** 右挥开关 */
    @Volatile
    var rightWaveEnabled: Boolean = DEFAULT_RIGHT_WAVE_ENABLED

    /** 左挥开关 */
    @Volatile
    var leftWaveEnabled: Boolean = DEFAULT_LEFT_WAVE_ENABLED

    /** 捏合手势开关；捏合释放后执行一次操作 */
    @Volatile
    var pinchEnabled: Boolean = DEFAULT_PINCH_ENABLED

    /** 捏合操作（0=上滑 1=下滑 2=点击 3=长按 4=拖动） */
    @Volatile
    var pinchAction: Int = DEFAULT_PINCH_ACTION

    /** 握拳手势开关 */
    @Volatile
    var fistEnabled: Boolean = DEFAULT_FIST_ENABLED

    /** 握拳操作（0=上滑 1=下滑 2=点击 3=长按） */
    @Volatile
    var fistAction: Int = DEFAULT_FIST_ACTION

    /** 张掌手势开关 */
    @Volatile
    var palmEnabled: Boolean = DEFAULT_PALM_ENABLED

    /** 张掌操作（0=上滑 1=下滑 2=点击 3=长按） */
    @Volatile
    var palmAction: Int = DEFAULT_PALM_ACTION

    /** 握拳判定阈值（归一化弯曲度） */
    @Volatile
    var fistBendRatio: Float = DEFAULT_FIST_BEND_RATIO

    /** 张掌判定阈值（归一化伸展度） */
    @Volatile
    var palmExtendRatio: Float = DEFAULT_PALM_EXTEND_RATIO

    /** 挥手幅度阈值（归一化位移） */
    @Volatile
    var waveMinDistance: Float = DEFAULT_WAVE_MIN_DISTANCE

    /** 挥手速度阈值（/ms） */
    @Volatile
    var waveMinSpeed: Float = DEFAULT_WAVE_MIN_SPEED

    /** 捏合识别阈值（归一化距离） */
    @Volatile
    var pinchThreshold: Float = DEFAULT_PINCH_THRESHOLD

    /** 右挥操作（0=上滑 1=下滑 2=点击 3=长按） */
    @Volatile
    var rightWaveAction: Int = DEFAULT_RIGHT_WAVE_ACTION

    /** 左挥操作（0=上滑 1=下滑 2=点击 3=长按） */
    @Volatile
    var leftWaveAction: Int = DEFAULT_LEFT_WAVE_ACTION

    /** 从 SharedPreferences 加载（App 启动与服务创建时调用，幂等） */
    fun load(context: Context) {
        appContext = context.applicationContext
        val prefs = appContext!!.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        gestureEnabled = prefs.getBoolean(KEY_GESTURE_ENABLED, DEFAULT_GESTURE_ENABLED)
        // 旧版本迁移：升级前"手势识别总开关"的关闭状态继承给操作执行开关，
        // 避免升级后重新开启识别时动作被意外放行
        actionEnabled = if (prefs.contains(KEY_ACTION_ENABLED)) {
            prefs.getBoolean(KEY_ACTION_ENABLED, DEFAULT_ACTION_ENABLED)
        } else {
            gestureEnabled
        }
        swipeCooldownMs = prefs.getLong(KEY_SWIPE_COOLDOWN_MS, DEFAULT_SWIPE_COOLDOWN_MS)
        showHint = prefs.getBoolean(KEY_SHOW_HINT, DEFAULT_SHOW_HINT)
        hintInBackground = prefs.getBoolean(KEY_HINT_IN_BACKGROUND, DEFAULT_HINT_IN_BACKGROUND)
        hintDurationMs = prefs.getLong(KEY_HINT_DURATION_MS, DEFAULT_HINT_DURATION_MS)
        floatingWindowEnabled = prefs.getBoolean(KEY_FLOATING_WINDOW, DEFAULT_FLOATING_WINDOW)
        vibrationEnabled = prefs.getBoolean(KEY_VIBRATION, DEFAULT_VIBRATION)
        themeMode = prefs.getInt(KEY_THEME_MODE, DEFAULT_THEME_MODE)
            .coerceIn(THEME_LIGHT, THEME_CYBER)
        // 每个手势独立参数：优先读带后缀的新 key；缺失时回退旧版无后缀 key（迁移）
        fun legacyInt(base: String, s: GestureSource, default: Int): Int = when {
            prefs.contains(base + s.suffix) -> prefs.getInt(base + s.suffix, default)
            prefs.contains(base) -> prefs.getInt(base, default)
            else -> default
        }
        fun legacyLong(base: String, s: GestureSource, default: Long): Long = when {
            prefs.contains(base + s.suffix) -> prefs.getLong(base + s.suffix, default)
            prefs.contains(base) -> prefs.getLong(base, default)
            else -> default
        }
        GestureSource.values().forEach { src ->
            swipeXPercentArr[src.ordinal] = legacyInt(KEY_SWIPE_X_PERCENT, src, DEFAULT_SWIPE_X_PERCENT)
            swipeStartYPercentArr[src.ordinal] = legacyInt(KEY_SWIPE_START_Y_PERCENT, src, DEFAULT_SWIPE_START_Y_PERCENT)
            swipeEndYPercentArr[src.ordinal] = legacyInt(KEY_SWIPE_END_Y_PERCENT, src, DEFAULT_SWIPE_END_Y_PERCENT)
            swipeDurationMsArr[src.ordinal] = legacyLong(KEY_SWIPE_DURATION_MS, src, DEFAULT_SWIPE_DURATION_MS)
            longPressDurationMsArr[src.ordinal] = legacyLong(KEY_LONGPRESS_DURATION_MS, src, DEFAULT_LONGPRESS_DURATION_MS)
            positionUnitArr[src.ordinal] = legacyInt(KEY_POSITION_UNIT, src, DEFAULT_POSITION_UNIT)
        }
        cameraPreviewEnabled = prefs.getBoolean(KEY_CAMERA_PREVIEW, DEFAULT_CAMERA_PREVIEW)
        showDebugOnMain = prefs.getBoolean(KEY_SHOW_DEBUG_ON_MAIN, DEFAULT_SHOW_DEBUG_ON_MAIN)
        hudOpacityPercent = prefs.getInt(
            KEY_HUD_OPACITY_PERCENT, DEFAULT_HUD_OPACITY_PERCENT
        ).coerceIn(MIN_HUD_OPACITY_PERCENT, MAX_HUD_OPACITY_PERCENT)
        rightWaveEnabled = prefs.getBoolean(KEY_RIGHT_WAVE_ENABLED, DEFAULT_RIGHT_WAVE_ENABLED)
        leftWaveEnabled = prefs.getBoolean(KEY_LEFT_WAVE_ENABLED, DEFAULT_LEFT_WAVE_ENABLED)
        pinchEnabled = prefs.getBoolean(KEY_PINCH_ENABLED, DEFAULT_PINCH_ENABLED)
        pinchAction = prefs.getInt(KEY_PINCH_ACTION, DEFAULT_PINCH_ACTION).coerceIn(0, ACTION_DRAG)
        fistEnabled = prefs.getBoolean(KEY_FIST_ENABLED, DEFAULT_FIST_ENABLED)
        fistAction = prefs.getInt(KEY_FIST_ACTION, DEFAULT_FIST_ACTION).coerceIn(0, ACTION_LONG_PRESS)
        palmEnabled = prefs.getBoolean(KEY_PALM_ENABLED, DEFAULT_PALM_ENABLED)
        palmAction = prefs.getInt(KEY_PALM_ACTION, DEFAULT_PALM_ACTION).coerceIn(0, ACTION_LONG_PRESS)
        fistBendRatio = prefs.getFloat(
            KEY_FIST_BEND_RATIO, DEFAULT_FIST_BEND_RATIO
        ).coerceIn(MIN_FIST_BEND_RATIO, MAX_FIST_BEND_RATIO)
        palmExtendRatio = prefs.getFloat(
            KEY_PALM_EXTEND_RATIO, DEFAULT_PALM_EXTEND_RATIO
        ).coerceIn(MIN_PALM_EXTEND_RATIO, MAX_PALM_EXTEND_RATIO)
        waveMinDistance = prefs.getFloat(
            KEY_WAVE_MIN_DISTANCE, DEFAULT_WAVE_MIN_DISTANCE
        ).coerceIn(MIN_WAVE_MIN_DISTANCE, MAX_WAVE_MIN_DISTANCE)
        waveMinSpeed = prefs.getFloat(
            KEY_WAVE_MIN_SPEED, DEFAULT_WAVE_MIN_SPEED
        ).coerceIn(MIN_WAVE_MIN_SPEED, MAX_WAVE_MIN_SPEED)
        pinchThreshold = prefs.getFloat(
            KEY_PINCH_THRESHOLD, DEFAULT_PINCH_THRESHOLD
        ).coerceIn(MIN_PINCH_THRESHOLD, MAX_PINCH_THRESHOLD)
        performanceMode = prefs.getInt(
            KEY_PERFORMANCE_MODE, DEFAULT_PERFORMANCE_MODE
        ).coerceIn(PERFORMANCE_AUTO, PERFORMANCE_HIGH_RESPONSE)
        rightWaveAction = prefs.getInt(KEY_RIGHT_WAVE_ACTION, DEFAULT_RIGHT_WAVE_ACTION)
        leftWaveAction = prefs.getInt(KEY_LEFT_WAVE_ACTION, DEFAULT_LEFT_WAVE_ACTION)
        // 旧版本按百分比存储：迁移为像素值（每个手势独立）
        val w = screenWidthPx()
        fun legacyPosPx(basePx: String, basePercent: String, s: GestureSource, default: Int): Int = when {
            prefs.contains(basePx + s.suffix) -> prefs.getInt(basePx + s.suffix, default)
            prefs.contains(basePx) -> prefs.getInt(basePx, default)
            else -> {
                val legacyPct = prefs.getInt(basePercent, -1)
                if (legacyPct >= 0) {
                    legacyPct * w / 100
                } else {
                    default
                }
            }
        }
        GestureSource.values().forEach { src ->
            clickXPxArr[src.ordinal] = legacyPosPx(KEY_CLICK_X_PX, KEY_CLICK_X_PERCENT_LEGACY, src, DEFAULT_CLICK_X_PX)
            clickYPxArr[src.ordinal] = legacyPosPx(KEY_CLICK_Y_PX, KEY_CLICK_Y_PERCENT_LEGACY, src, DEFAULT_CLICK_Y_PX)
        }
        // 长按位置：缺失时跟随点击位置（旧行为）
        GestureSource.values().forEach { src ->
            longPressXPxArr[src.ordinal] = if (prefs.contains(KEY_LONGPRESS_X_PX + src.suffix)) {
                prefs.getInt(KEY_LONGPRESS_X_PX + src.suffix, DEFAULT_LONGPRESS_X_PX)
            } else if (prefs.contains(KEY_LONGPRESS_X_PX)) {
                prefs.getInt(KEY_LONGPRESS_X_PX, DEFAULT_LONGPRESS_X_PX)
            } else {
                clickXPxArr[src.ordinal]
            }
            longPressYPxArr[src.ordinal] = if (prefs.contains(KEY_LONGPRESS_Y_PX + src.suffix)) {
                prefs.getInt(KEY_LONGPRESS_Y_PX + src.suffix, DEFAULT_LONGPRESS_Y_PX)
            } else if (prefs.contains(KEY_LONGPRESS_Y_PX)) {
                prefs.getInt(KEY_LONGPRESS_Y_PX, DEFAULT_LONGPRESS_Y_PX)
            } else {
                clickYPxArr[src.ordinal]
            }
        }
        Log.d(
            "GestureSettings",
            "loaded: enabled=$gestureEnabled cooldownMs=$swipeCooldownMs " +
                    "showHint=$showHint hintBg=$hintInBackground duration=$hintDurationMs " +
                    "floating=$floatingWindowEnabled vibration=$vibrationEnabled " +
                    "rightAction=$rightWaveAction leftAction=$leftWaveAction"
        )
    }

    /** 屏幕宽度像素（无 context 时回退默认值） */
    fun screenWidthPx(): Int =
        appContext?.resources?.displayMetrics?.widthPixels ?: 1080

    /** 屏幕高度像素（无 context 时回退默认值） */
    fun screenHeightPx(): Int =
        appContext?.resources?.displayMetrics?.heightPixels ?: 2340

    /** 按当前单位显示位置值：百分比模式返回 %，像素模式返回 px */
    fun displayValue(s: GestureSource, px: Int, axisMaxPx: Int): String {
        return if (positionUnit(s) == UNIT_PIXEL) {
            "$px"
        } else {
            "${(px * 100f / axisMaxPx).toInt()}%"
        }
    }

    /** 按当前单位步进调整位置值（百分比模式 ±5%，像素模式 ±50px） */
    fun stepPosition(s: GestureSource, currentPx: Int, axisMaxPx: Int, delta: Int): Int {
        val step = if (positionUnit(s) == UNIT_PIXEL) {
            POSITION_STEP_PX
        } else {
            axisMaxPx * SWIPE_POSITION_STEP / 100
        }
        return (currentPx + delta * step).coerceIn(0, axisMaxPx)
    }

    private fun saveBoolean(key: String, value: Boolean) {
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putBoolean(key, value)?.apply()
    }

    private fun saveInt(key: String, value: Int) {
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putInt(key, value)?.apply()
    }

    private fun saveLong(key: String, value: Long) {
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putLong(key, value)?.apply()
    }

    private fun saveFloat(key: String, value: Float) {
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()?.putFloat(key, value)?.apply()
    }

    fun updateGestureEnabled(enabled: Boolean) {
        gestureEnabled = enabled
        saveBoolean(KEY_GESTURE_ENABLED, enabled)
    }

    fun updateActionEnabled(enabled: Boolean) {
        actionEnabled = enabled
        saveBoolean(KEY_ACTION_ENABLED, enabled)
    }

    fun updateSwipeCooldownMs(ms: Long) {
        val value = ms.coerceIn(MIN_SWIPE_COOLDOWN_MS, MAX_SWIPE_COOLDOWN_MS)
        swipeCooldownMs = value
        saveLong(KEY_SWIPE_COOLDOWN_MS, value)
    }

    fun updateShowHint(enabled: Boolean) {
        showHint = enabled
        saveBoolean(KEY_SHOW_HINT, enabled)
    }

    fun updateHintInBackground(enabled: Boolean) {
        hintInBackground = enabled
        saveBoolean(KEY_HINT_IN_BACKGROUND, enabled)
    }

    fun updateHintDurationMs(ms: Long) {
        val value = ms.coerceIn(MIN_HINT_DURATION_MS, MAX_HINT_DURATION_MS)
        hintDurationMs = value
        saveLong(KEY_HINT_DURATION_MS, value)
    }

    fun updateFloatingWindowEnabled(enabled: Boolean) {
        floatingWindowEnabled = enabled
        saveBoolean(KEY_FLOATING_WINDOW, enabled)
    }

    fun updateVibrationEnabled(enabled: Boolean) {
        vibrationEnabled = enabled
        saveBoolean(KEY_VIBRATION, enabled)
    }

    fun updateThemeMode(mode: Int) {
        val value = mode.coerceIn(THEME_LIGHT, THEME_CYBER)
        themeMode = value
        saveInt(KEY_THEME_MODE, value)
    }

    fun updatePerformanceMode(mode: Int) {
        val value = mode.coerceIn(PERFORMANCE_AUTO, PERFORMANCE_HIGH_RESPONSE)
        performanceMode = value
        saveInt(KEY_PERFORMANCE_MODE, value)
    }

    fun updateThermalStatus(status: Int) {
        thermalStatus = status
    }

    /** 当前分析帧步长：相机约 30fps 时，2≈15fps、3≈10fps、6≈5fps。 */
    fun analysisStride(hasHand: Boolean): Int {
        if (thermalStatus >= THERMAL_STATUS_SEVERE) {
            return if (hasHand) 3 else 8
        }
        return when (performanceMode) {
            PERFORMANCE_POWER_SAVING -> if (hasHand) 3 else 8
            PERFORMANCE_HIGH_RESPONSE -> if (hasHand) 1 else 4
            else -> if (hasHand) 2 else 6
        }
    }

    /** 温度过高或手动省电时，分析流使用更低分辨率。 */
    fun useLowAnalysisResolution(): Boolean =
        performanceMode == PERFORMANCE_POWER_SAVING ||
            thermalStatus >= THERMAL_STATUS_SEVERE

    @Synchronized fun updateSwipeXPercent(s: GestureSource, percent: Int) {
        val value = percent.coerceIn(MIN_SWIPE_X_PERCENT, MAX_SWIPE_X_PERCENT)
        swipeXPercentArr[s.ordinal] = value
        saveInt(KEY_SWIPE_X_PERCENT + s.suffix, value)
    }

    @Synchronized fun updateSwipeStartYPercent(s: GestureSource, percent: Int) {
        val value = percent.coerceIn(MIN_SWIPE_START_Y_PERCENT, MAX_SWIPE_START_Y_PERCENT)
        swipeStartYPercentArr[s.ordinal] = value
        saveInt(KEY_SWIPE_START_Y_PERCENT + s.suffix, value)
    }

    @Synchronized fun updateSwipeEndYPercent(s: GestureSource, percent: Int) {
        val value = percent.coerceIn(MIN_SWIPE_END_Y_PERCENT, MAX_SWIPE_END_Y_PERCENT)
        swipeEndYPercentArr[s.ordinal] = value
        saveInt(KEY_SWIPE_END_Y_PERCENT + s.suffix, value)
    }

    @Synchronized fun updateSwipeDurationMs(s: GestureSource, ms: Long) {
        val value = ms.coerceIn(MIN_SWIPE_DURATION_MS, MAX_SWIPE_DURATION_MS)
        swipeDurationMsArr[s.ordinal] = value
        saveLong(KEY_SWIPE_DURATION_MS + s.suffix, value)
    }

    fun updateCameraPreviewEnabled(enabled: Boolean) {
        cameraPreviewEnabled = enabled
        saveBoolean(KEY_CAMERA_PREVIEW, enabled)
    }

    fun updateShowDebugOnMain(enabled: Boolean) {
        showDebugOnMain = enabled
        saveBoolean(KEY_SHOW_DEBUG_ON_MAIN, enabled)
    }

    fun updateHudOpacityPercent(percent: Int) {
        val value = percent.coerceIn(MIN_HUD_OPACITY_PERCENT, MAX_HUD_OPACITY_PERCENT)
        hudOpacityPercent = value
        saveInt(KEY_HUD_OPACITY_PERCENT, value)
    }

    fun updateRightWaveEnabled(enabled: Boolean) {
        rightWaveEnabled = enabled
        saveBoolean(KEY_RIGHT_WAVE_ENABLED, enabled)
    }

    fun updateLeftWaveEnabled(enabled: Boolean) {
        leftWaveEnabled = enabled
        saveBoolean(KEY_LEFT_WAVE_ENABLED, enabled)
    }

    fun updatePinchEnabled(enabled: Boolean) {
        pinchEnabled = enabled
        saveBoolean(KEY_PINCH_ENABLED, enabled)
    }

    fun updatePinchAction(action: Int) {
        val value = action.coerceIn(0, ACTION_DRAG)
        pinchAction = value
        saveInt(KEY_PINCH_ACTION, value)
    }

    fun updateFistEnabled(enabled: Boolean) {
        fistEnabled = enabled
        saveBoolean(KEY_FIST_ENABLED, enabled)
    }

    fun updateFistAction(action: Int) {
        val value = action.coerceIn(0, ACTION_LONG_PRESS)
        fistAction = value
        saveInt(KEY_FIST_ACTION, value)
    }

    fun updatePalmEnabled(enabled: Boolean) {
        palmEnabled = enabled
        saveBoolean(KEY_PALM_ENABLED, enabled)
    }

    fun updatePalmAction(action: Int) {
        val value = action.coerceIn(0, ACTION_LONG_PRESS)
        palmAction = value
        saveInt(KEY_PALM_ACTION, value)
    }

    fun updateFistBendRatio(value: Float) {
        val v = value.coerceIn(MIN_FIST_BEND_RATIO, MAX_FIST_BEND_RATIO)
        fistBendRatio = v
        saveFloat(KEY_FIST_BEND_RATIO, v)
    }

    fun updatePalmExtendRatio(value: Float) {
        val v = value.coerceIn(MIN_PALM_EXTEND_RATIO, MAX_PALM_EXTEND_RATIO)
        palmExtendRatio = v
        saveFloat(KEY_PALM_EXTEND_RATIO, v)
    }

    fun updateWaveMinDistance(value: Float) {
        val v = value.coerceIn(MIN_WAVE_MIN_DISTANCE, MAX_WAVE_MIN_DISTANCE)
        waveMinDistance = v
        saveFloat(KEY_WAVE_MIN_DISTANCE, v)
    }

    fun updateWaveMinSpeed(value: Float) {
        val v = value.coerceIn(MIN_WAVE_MIN_SPEED, MAX_WAVE_MIN_SPEED)
        waveMinSpeed = v
        saveFloat(KEY_WAVE_MIN_SPEED, v)
    }

    fun updatePinchThreshold(value: Float) {
        val v = value.coerceIn(MIN_PINCH_THRESHOLD, MAX_PINCH_THRESHOLD)
        pinchThreshold = v
        saveFloat(KEY_PINCH_THRESHOLD, v)
    }

    fun updateRightWaveAction(action: Int) {
        val value = action.coerceIn(0, 3)
        rightWaveAction = value
        saveInt(KEY_RIGHT_WAVE_ACTION, value)
    }

    fun updateLeftWaveAction(action: Int) {
        val value = action.coerceIn(0, 3)
        leftWaveAction = value
        saveInt(KEY_LEFT_WAVE_ACTION, value)
    }

    @Synchronized fun updateClickXPx(s: GestureSource, px: Int) {
        val value = px.coerceIn(0, screenWidthPx())
        clickXPxArr[s.ordinal] = value
        saveInt(KEY_CLICK_X_PX + s.suffix, value)
    }

    @Synchronized fun updateClickYPx(s: GestureSource, px: Int) {
        val value = px.coerceIn(0, screenHeightPx())
        clickYPxArr[s.ordinal] = value
        saveInt(KEY_CLICK_Y_PX + s.suffix, value)
    }

    @Synchronized fun updateLongPressXPx(s: GestureSource, px: Int) {
        val value = px.coerceIn(0, screenWidthPx())
        longPressXPxArr[s.ordinal] = value
        saveInt(KEY_LONGPRESS_X_PX + s.suffix, value)
    }

    @Synchronized fun updateLongPressYPx(s: GestureSource, px: Int) {
        val value = px.coerceIn(0, screenHeightPx())
        longPressYPxArr[s.ordinal] = value
        saveInt(KEY_LONGPRESS_Y_PX + s.suffix, value)
    }

    @Synchronized fun updatePositionUnit(s: GestureSource, unit: Int) {
        val value = unit.coerceIn(0, 1)
        positionUnitArr[s.ordinal] = value
        saveInt(KEY_POSITION_UNIT + s.suffix, value)
    }

    @Synchronized fun updateLongPressDurationMs(s: GestureSource, ms: Long) {
        val value = ms.coerceIn(
            MIN_LONGPRESS_DURATION_MS, MAX_LONGPRESS_DURATION_MS
        )
        longPressDurationMsArr[s.ordinal] = value
        saveLong(KEY_LONGPRESS_DURATION_MS + s.suffix, value)
    }

    /** 全量保存所有参数（主要用于跨版本迁移或全量重置） */
    fun save() {
        val edit = appContext
            ?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?: return
        edit.putBoolean(KEY_GESTURE_ENABLED, gestureEnabled)
            .putBoolean(KEY_ACTION_ENABLED, actionEnabled)
            .putLong(KEY_SWIPE_COOLDOWN_MS, swipeCooldownMs)
            .putBoolean(KEY_SHOW_HINT, showHint)
            .putBoolean(KEY_HINT_IN_BACKGROUND, hintInBackground)
            .putLong(KEY_HINT_DURATION_MS, hintDurationMs)
            .putBoolean(KEY_FLOATING_WINDOW, floatingWindowEnabled)
            .putBoolean(KEY_VIBRATION, vibrationEnabled)
            .putInt(KEY_THEME_MODE, themeMode)
            .putBoolean(KEY_CAMERA_PREVIEW, cameraPreviewEnabled)
            .putBoolean(KEY_SHOW_DEBUG_ON_MAIN, showDebugOnMain)
            .putInt(KEY_HUD_OPACITY_PERCENT, hudOpacityPercent)
            .putBoolean(KEY_RIGHT_WAVE_ENABLED, rightWaveEnabled)
            .putBoolean(KEY_LEFT_WAVE_ENABLED, leftWaveEnabled)
            .putBoolean(KEY_PINCH_ENABLED, pinchEnabled)
            .putInt(KEY_PINCH_ACTION, pinchAction)
            .putBoolean(KEY_FIST_ENABLED, fistEnabled)
            .putInt(KEY_FIST_ACTION, fistAction)
            .putBoolean(KEY_PALM_ENABLED, palmEnabled)
            .putInt(KEY_PALM_ACTION, palmAction)
            .putFloat(KEY_FIST_BEND_RATIO, fistBendRatio)
            .putFloat(KEY_PALM_EXTEND_RATIO, palmExtendRatio)
            .putFloat(KEY_WAVE_MIN_DISTANCE, waveMinDistance)
            .putFloat(KEY_WAVE_MIN_SPEED, waveMinSpeed)
            .putFloat(KEY_PINCH_THRESHOLD, pinchThreshold)
            .putInt(KEY_PERFORMANCE_MODE, performanceMode)
            .putInt(KEY_RIGHT_WAVE_ACTION, rightWaveAction)
            .putInt(KEY_LEFT_WAVE_ACTION, leftWaveAction)
        // 每个手势独立参数（带后缀 key）
        GestureSource.values().forEach { src ->
            val sfx = src.suffix
            edit.putInt(KEY_SWIPE_X_PERCENT + sfx, swipeXPercentArr[src.ordinal])
                .putInt(KEY_SWIPE_START_Y_PERCENT + sfx, swipeStartYPercentArr[src.ordinal])
                .putInt(KEY_SWIPE_END_Y_PERCENT + sfx, swipeEndYPercentArr[src.ordinal])
                .putLong(KEY_SWIPE_DURATION_MS + sfx, swipeDurationMsArr[src.ordinal])
                .putInt(KEY_CLICK_X_PX + sfx, clickXPxArr[src.ordinal])
                .putInt(KEY_CLICK_Y_PX + sfx, clickYPxArr[src.ordinal])
                .putInt(KEY_LONGPRESS_X_PX + sfx, longPressXPxArr[src.ordinal])
                .putInt(KEY_LONGPRESS_Y_PX + sfx, longPressYPxArr[src.ordinal])
                .putInt(KEY_POSITION_UNIT + sfx, positionUnitArr[src.ordinal])
                .putLong(KEY_LONGPRESS_DURATION_MS + sfx, longPressDurationMsArr[src.ordinal])
        }
        edit.apply()
    }
}

/** 手势来源：每个手势持有独立的一套滑动/点击/长按参数 */
enum class GestureSource(val suffix: String) {
    RIGHT_WAVE("_r"), LEFT_WAVE("_l"), PINCH("_p"), FIST("_f"), PALM("_m")
}
