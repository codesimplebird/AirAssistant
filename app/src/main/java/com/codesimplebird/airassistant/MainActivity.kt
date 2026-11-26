/*
 * Copyright 2022 The TensorFlow Authors. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *             http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.codesimplebird.airassistant

import android.os.Bundle
import android.util.Log
import android.content.Context
import android.widget.TextView
import android.widget.ImageView
import android.view.animation.OvershootInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.AdapterView
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.navigation.fragment.NavHostFragment
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.codesimplebird.airassistant.databinding.ActivityMainBinding
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import android.net.Uri
import java.io.File
import android.provider.Settings
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import java.util.Locale

class MainActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "MainActivity"
    }

    private lateinit var activityMainBinding: ActivityMainBinding
    private val viewModel : MainViewModel by viewModels()
    private val successFeedbackHandler = Handler(Looper.getMainLooper())
    private val failureFeedbackHandler = Handler(Looper.getMainLooper())
    private val statusHandler = Handler(Looper.getMainLooper())
    /** 设置面板预加载专用 Handler：onResume 会清空 statusHandler，预加载不能与其共用 */
    private val settingsPreloadHandler = Handler(Looper.getMainLooper())
    private var lastAccessibilityConnected: Boolean? = null
    var onDebugModeChanged: ((Boolean) -> Unit)? = null
    var onHudOpacityChanged: (() -> Unit)? = null

    /** 设置面板分区 Tab（0=手势 1=高级 2=通用）；会话内保持，重开面板不重置 */
    private var settingsTab = 0

    /** 手势操作 / 高级设置折叠状态；会话内保持，重开面板不重置 */
    private var gestureActionsExpanded = true
    private var advancedSettingsExpanded = true

    /** 五个手势 Params 折叠状态；会话内保持，重开面板不重置（必须为字段，局部变量会在重开时复位） */
    private var rightParamsExpanded = true
    private var leftParamsExpanded = true
    private var pinchParamsExpanded = true
    private var fistParamsExpanded = true
    private var palmParamsExpanded = true

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 崩溃防护：全局异常捕获 + 本地日志（在最早阶段初始化）
        AppLog.init(applicationContext)
        CrashHandler.init(applicationContext)

        // 加载手势设置（开关 / 滑动间隔）
        GestureSettings.load(applicationContext)

        // 应用界面主题（Light/Dark 走系统夜间模式，Cyber 叠加青色强调）
        ThemeStyler.applyMode(this, GestureSettings.themeMode)

        activityMainBinding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(activityMainBinding.root)
        if (GestureSettings.themeMode == GestureSettings.THEME_CYBER) {
            ThemeStyler.applyCyberAccent(activityMainBinding.root)
        }
        // 工具栏下移避开状态栏（沉浸模式下内容延伸到状态栏后，标题会被系统图标遮挡）
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(
            activityMainBinding.toolbar
        ) { v, insets ->
            val top = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars()).top
            v.setPadding(v.paddingLeft, top, v.paddingRight, v.paddingBottom)
            insets
        }
        applyBrandTitleColor()
        enterImmersiveMode()

        // 右上角设置入口（滑动参数 + 高级设置）
        activityMainBinding.btnSettings.setOnClickListener { showSettingsDialog() }
        attachPressScale(activityMainBinding.btnSettings)

        // 主界面快捷开关：手势识别 / 相机画面（无需展开面板）
        bindQuickControls()
        applyHudOpacity()
        onHudOpacityChanged?.invoke()

        // 启动前台服务（必须已授予 CAMERA 权限，否则 Android 14+ camera 类型前台服务会抛 SecurityException）
        HandGestureService.appInForeground = true
        HandGestureService.userSessionActive = true
        startHandGestureServiceIfPermitted()

        // 上次异常退出提示（崩溃恢复告知）
        if (CrashHandler.wasAbnormalExit()) {
            android.widget.Toast.makeText(
                this, R.string.crash_recovered, android.widget.Toast.LENGTH_LONG
            ).show()
        }

        // 通知权限延后至相机权限授予后再请求，避免与 PermissionsFragment 的相机弹窗并发冲突
        requestNotificationPermissionIfNeeded()
        // 悬浮窗权限只在用户开启"后台预览"功能时才需要引导，
        // 避免默认关闭时每次启动都打断用户
        if (GestureSettings.floatingWindowEnabled && !Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
        // 设置面板是大布局（3000+ 行 XML），提前在主线程空闲时建好缓存，
        // 避免用户点击齿轮时现场 inflate 造成卡顿
        settingsPreloadHandler.postDelayed({ ensureSettingsView() }, 600L)
    }

    /** 设置面板视图缓存（inflate 一次，之后点击直接复用） */
    private var cachedSettingsView: View? = null

    /** getIdentifier 结果缓存（反射查询慢，按名字只查一次） */
    private val settingsIdCache = HashMap<String, Int>()

    private fun ensureSettingsView(): View {
        cachedSettingsView?.let { return it }
        val v = layoutInflater.inflate(R.layout.dialog_settings, null)
        if (GestureSettings.themeMode == GestureSettings.THEME_CYBER) {
            ThemeStyler.applyCyberAccent(v)
        }
        cachedSettingsView = v
        return v
    }

    /**
     * APP 回到前台时：
     * 1. Service 释放摄像头（避免和 CameraFragment 竞争）
     * 2. CameraFragment.onResume() 会自动重新绑定摄像头
     */
    override fun onResume() {
        super.onResume()
        HandGestureService.appInForeground = true
        HandGestureService.onActionToggle = { refreshQuickSwitches() }
        startHandGestureServiceIfPermitted()
        updateAccessibilityStatus()
        // 无障碍服务连接是异步的，延迟再刷一次
        statusHandler.removeCallbacksAndMessages(null)
        statusHandler.postDelayed({ updateAccessibilityStatus() }, 800L)
        Log.d(TAG, "Activity onResume -> 通知 Service 释放摄像头")
        HandGestureService.instance?.hideFloatingWindow()
        statusHandler.postDelayed({
            if (HandGestureService.appInForeground) {
                HandGestureService.instance?.hideFloatingWindow()
            }
        }, 500L)
        // 相机画面关闭时：让后台服务保持相机（前台显示占位）
        if (GestureSettings.cameraPreviewEnabled) {
            HandGestureService.instance?.releaseCamera()
        }
    }

    override fun onPause() {
        HandGestureService.onActionToggle = null
        super.onPause()
    }

    private var notificationPromptedThisSession = false

    /** 仅在已取得相机权限、且已展示过无障碍引导后再请求通知权限，避免首次启动多个弹窗重叠 */
    fun requestNotificationPermissionIfNeeded() {
        if (notificationPromptedThisSession) return
        if (!com.codesimplebird.airassistant.fragment.PermissionsFragment.hasPermissions(this)) return
        if (onboardingDialogShowing) return
        val prefs = getSharedPreferences("app_session", Context.MODE_PRIVATE)
        if (GestureAccessibilityService.instance == null &&
            !prefs.getBoolean("accessibility_guide_shown", false)
        ) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPromptedThisSession = true
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101
            )
        }
    }

    /** 仅在拥有 CAMERA 权限时启动前台相机服务，防止 Android 14+ 首次冷启动崩溃 */
    fun startHandGestureServiceIfPermitted() {
        if (!com.codesimplebird.airassistant.fragment.PermissionsFragment.hasPermissions(this)) {
            return
        }
        requestNotificationPermissionIfNeeded()
        if (HandGestureService.instance != null) return
        try {
            val serviceIntent = Intent(this, HandGestureService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start HandGestureService", e)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            updateAccessibilityStatus()
        }
    }

    /**
     * APP 进入后台时：
     * 1. CameraFragment.onStop() 会释放摄像头（随 Activity 生命周期）
     * 2. Service 绑定摄像头（后台持续检测手势）
     */
    override fun onStop() {
        super.onStop()
        HandGestureService.appInForeground = false
        Log.d(TAG, "Activity onStop -> 通知 Service 保持摄像头")
        HandGestureService.instance?.keepCameraAlive()
    }

    override fun onBackPressed() {
        exitApp()
    }

    /** 顶部品牌标题：深色纯色（极简风） */
    private fun applyBrandTitleColor() {
        val title = activityMainBinding.logoTitle
        title.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        title.invalidate()
    }

    /** 主界面快捷开关：手势识别 / 相机画面（与底部面板开关双向同步） */
    private fun bindQuickControls() {
        refreshQuickSwitches()

        activityMainBinding.quickGestureSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked && !GestureSettings.gestureEnabled) {
                GestureSettings.updateGestureEnabled(true)
            }
            GestureSettings.updateActionEnabled(checked)
            HandGestureService.onGestureToggle?.invoke()
        }

        activityMainBinding.quickCameraSwitch.setOnCheckedChangeListener { _, checked ->
            GestureSettings.updateCameraPreviewEnabled(checked)
            HandGestureService.onPreviewToggle?.invoke()
        }
    }

    /** 从设置刷新主界面快捷开关（面板/通知栏切换后同步调用） */
    fun refreshQuickSwitches() {
        if (!this::activityMainBinding.isInitialized) return
        activityMainBinding.quickGestureSwitch.setOnCheckedChangeListener(null)
        activityMainBinding.quickGestureSwitch.isChecked = GestureSettings.actionEnabled
        activityMainBinding.quickGestureSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked && !GestureSettings.gestureEnabled) {
                GestureSettings.updateGestureEnabled(true)
            }
            GestureSettings.updateActionEnabled(checked)
            HandGestureService.onGestureToggle?.invoke()
        }
        activityMainBinding.quickCameraSwitch.setOnCheckedChangeListener(null)
        activityMainBinding.quickCameraSwitch.isChecked = GestureSettings.cameraPreviewEnabled
        activityMainBinding.quickCameraSwitch.setOnCheckedChangeListener { _, checked ->
            GestureSettings.updateCameraPreviewEnabled(checked)
            HandGestureService.onPreviewToggle?.invoke()
        }
    }

    /**
     * 沉浸式（浅色极简版）：
     * - 状态栏：透明 + 图标颜色随主题（浅色主题深色图标，深色/赛博主题浅色图标）
     * - 导航栏：透明，导航键悬浮在相机画面上
     * 内容延伸到系统栏区域（状态栏/导航栏后均显示内容）。
     */
    @Suppress("DEPRECATION")
    private fun enterImmersiveMode() {
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        // 深色/赛博主题背景为深色，必须用浅色系统栏图标，否则图标融入背景不可见
        val lightBars = GestureSettings.themeMode == GestureSettings.THEME_LIGHT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightStatusBars = lightBars
            controller.isAppearanceLightNavigationBars = lightBars
        } else {
            val navBarFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            } else {
                0
            }
            val lightFlags = if (lightBars) {
                (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or navBarFlag)
            } else {
                0
            }
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or lightFlags
                )
        }
    }

    /**
     * 挥手反馈：生效走顶部绿色槽（短停留），未生效走底部彩色槽（长停留）。
     * 两个槽互不覆盖，颜色按原因区分（冷却橙 / 已关闭灰 / 其余红）。
     */
    fun showGestureFeedback(effective: Boolean, text: String, reason: String) {
        if (!this::activityMainBinding.isInitialized) return
        val baseDuration = GestureSettings.hintDurationMs
        if (effective) {
            showFeedbackSlot(
                activityMainBinding.gestureFeedbackSuccess,
                successFeedbackHandler,
                text,
                R.drawable.bg_feedback_success,
                minOf(baseDuration, 2000L)
            )
        } else {
            showFeedbackSlot(
                activityMainBinding.gestureFeedbackFailure,
                failureFeedbackHandler,
                text,
                failureBackgroundRes(reason),
                maxOf(baseDuration, 3000L)
            )
        }
    }

    private fun failureBackgroundRes(reason: String): Int = when (reason) {
        "cooldown" -> R.drawable.bg_feedback_cooldown
        "disabled" -> R.drawable.bg_feedback_disabled
        "action_disabled" -> R.drawable.bg_feedback_disabled
        else -> R.drawable.bg_feedback_error
    }

    /**
     * 反馈槽：弹性缩放 + 淡入出现，停留后淡出上移。
     */
    private fun showFeedbackSlot(
        view: TextView,
        handler: Handler,
        text: String,
        backgroundRes: Int,
        durationMs: Long
    ) {
        view.text = text
        view.setBackgroundResource(backgroundRes)
        view.alpha = 0f
        view.scaleX = 0.6f
        view.scaleY = 0.6f
        view.translationY = 16f
        view.visibility = View.VISIBLE
        view.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
            .setDuration(200L).setInterpolator(OvershootInterpolator(2f)).start()
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            view.animate().alpha(0f).translationY(-12f).setDuration(220L)
                .withEndAction {
                    view.visibility = View.GONE
                    view.translationY = 0f
                }.start()
        }, durationMs)
    }

    /** 无障碍服务状态点（胶囊条内，绿=已开启 / 红=未开启），状态变化时脉冲缩放 */
    private fun updateAccessibilityStatus() {
        if (!this::activityMainBinding.isInitialized) return
        val connected = GestureAccessibilityService.instance != null
        val dot = activityMainBinding.accessibilityDot
        val dotHit = activityMainBinding.accessibilityDotHit
        val dotDesc = getString(
            if (connected) R.string.accessibility_status_on else R.string.accessibility_status_off
        )
        dot.contentDescription = dotDesc
        dotHit.contentDescription = dotDesc
        val willShowOnboarding = !connected &&
            !onboardingDialogShowing &&
            com.codesimplebird.airassistant.fragment.PermissionsFragment.hasPermissions(this) &&
            !getSharedPreferences("app_session", Context.MODE_PRIVATE)
                .getBoolean("accessibility_guide_shown", false)

        if (lastAccessibilityConnected != connected) {
            lastAccessibilityConnected = connected
            dot.animate().scaleX(0.6f).scaleY(0.6f).setDuration(120L).withEndAction {
                dot.setBackgroundResource(
                    if (connected) R.drawable.bg_dot_ok else R.drawable.bg_dot_bad
                )
                dot.animate().scaleX(1f).scaleY(1f)
                    .setDuration(240L).setInterpolator(OvershootInterpolator(2f)).start()
            }.start()
            // 仅在已有相机权限且不会立即弹出引导弹窗时弹 Toast，避免弹窗与 Toast 重叠
            if (!connected &&
                !willShowOnboarding &&
                com.codesimplebird.airassistant.fragment.PermissionsFragment.hasPermissions(this)
            ) {
                showAccessibilityOffPrompt()
            }
        } else {
            dot.setBackgroundResource(
                if (connected) R.drawable.bg_dot_ok else R.drawable.bg_dot_bad
            )
        }
        // 点击左侧状态胶囊或红点：未开启直达无障碍设置，已开启给予轻提示
        val statusClick = View.OnClickListener {
            if (!connected) {
                try {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            } else {
                android.widget.Toast.makeText(
                    this, R.string.accessibility_status_on_toast, android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
        dotHit.setOnClickListener(statusClick)
        activityMainBinding.topBrandPill.setOnClickListener(statusClick)
        maybeShowAccessibilityOnboarding(connected)
    }

    private var accessibilityPromptShown = false
    private var onboardingDialogShowing = false

    /** 首次安装且已有相机权限但未开启无障碍时，弹窗清晰引导两步开启 */
    private fun maybeShowAccessibilityOnboarding(connected: Boolean) {
        if (connected || onboardingDialogShowing) return
        if (!com.codesimplebird.airassistant.fragment.PermissionsFragment.hasPermissions(this)) return
        val prefs = getSharedPreferences("app_session", Context.MODE_PRIVATE)
        if (prefs.getBoolean("accessibility_guide_shown", false)) return
        prefs.edit().putBoolean("accessibility_guide_shown", true).apply()
        onboardingDialogShowing = true
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.onboarding_accessibility_title)
            .setMessage(R.string.onboarding_accessibility_msg)
            .setPositiveButton(R.string.onboarding_go_enable) { _, _ ->
                onboardingDialogShowing = false
                try {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
            .setNegativeButton(R.string.onboarding_later) { _, _ ->
                onboardingDialogShowing = false
                requestNotificationPermissionIfNeeded()
            }
            .setOnDismissListener { onboardingDialogShowing = false }
            .show()
    }

    /** 服务断开提示（每次会话最多提示一次，避免打扰） */
    private fun showAccessibilityOffPrompt() {
        if (accessibilityPromptShown) return
        accessibilityPromptShown = true
        android.widget.Toast.makeText(
            this, R.string.accessibility_off_prompt, android.widget.Toast.LENGTH_LONG
        ).show()
    }

    /**
     * 右上角"设置"对话框：滑动参数（坐标/速度/方向）+ 高级设置（提示/悬浮窗/震动/语言）。
     * 形态：全高右侧面板，从右往左滑入（iOS 风格），宽约 85%，点击外部/返回键关闭。
     */
    /** 将主界面悬浮 HUD 胶囊应用用户设置的透明度，并通知底部状态卡同步 */
    private fun applyHudOpacity() {
        val alpha = GestureSettings.hudOpacityPercent / 100f
        activityMainBinding.topBrandPill.alpha = alpha
        activityMainBinding.quickControls.alpha = alpha
        onHudOpacityChanged?.invoke()
    }

    private fun showSettingsDialog() {
        val view = ensureSettingsView()
        // 复用缓存视图：上次弹窗关闭后 view 仍挂在旧弹窗容器上，先解除父容器
        (view.parent as? ViewGroup)?.removeView(view)
        // 无系统标题/按钮面板：标题与关闭按钮在自定义布局内，
        // 保证弹窗四角大圆角不被系统面板矩形覆盖
        val dialog = MaterialAlertDialogBuilder(this)
            .setView(view)
            .create()
        dialog.window?.setWindowAnimations(R.style.DialogAnimStyle)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
        // 独立圆角弹窗：居中对称留边距，四角大圆角清晰可见且横向空间充足
        dialog.window?.attributes = dialog.window?.attributes?.apply {
            width = (resources.displayMetrics.widthPixels * 0.92f).toInt()
            height = (resources.displayMetrics.heightPixels * 0.86f).toInt()
            gravity = android.view.Gravity.CENTER
        }
        bindSettingsDialog(view, dialog)
    }

    private fun bindSettingsDialog(view: View, dialog: AlertDialog) {

        // 独立圆角弹窗：窗口内容与系统栏隔离，无需沉浸处理
        view.findViewById<View>(R.id.btn_close_settings).setOnClickListener {
            dialog.dismiss()
        }

        // 带后缀的 id 查找（右挥 _r / 左挥 _l 两套参数区共用）；
        // getIdentifier 走反射较慢，结果按名字缓存
        fun idOf(name: String, s: String = ""): Int =
            settingsIdCache.getOrPut(name + s) {
                view.resources.getIdentifier(name + s, "id", view.context.packageName)
            }

        // 后缀 → 手势来源（每套参数区对应独立配置；suffix 形如 "_r"）
        fun sourceOf(suffix: String): GestureSource =
            GestureSource.values().first { it.suffix == suffix }

        fun refreshThresholdValues() {
            view.findViewById<TextView>(R.id.wave_distance_value).text =
                String.format(Locale.US, "%.2f", GestureSettings.waveMinDistance)
            view.findViewById<TextView>(R.id.wave_speed_value).text =
                String.format(Locale.US, "%.4f", GestureSettings.waveMinSpeed)
            view.findViewById<TextView>(R.id.pinch_threshold_value).text =
                String.format(Locale.US, "%.2f", GestureSettings.pinchThreshold)
            view.findViewById<TextView>(R.id.fist_bend_value).text =
                String.format(Locale.US, "%.2f", GestureSettings.fistBendRatio)
            view.findViewById<TextView>(R.id.palm_extend_value).text =
                String.format(Locale.US, "%.2f", GestureSettings.palmExtendRatio)
        }

        fun refresh() {
            listOf("_r", "_l", "_p", "_f", "_m").forEach { s ->
                val src = sourceOf(s)
                view.findViewById<TextView>(idOf("swipe_x_value", s)).text =
                    String.format(Locale.US, "%d%%", GestureSettings.swipeXPercent(src))
                view.findViewById<TextView>(idOf("swipe_start_y_value", s)).text =
                    String.format(Locale.US, "%d%%", GestureSettings.swipeStartYPercent(src))
                view.findViewById<TextView>(idOf("swipe_end_y_value", s)).text =
                    String.format(Locale.US, "%d%%", GestureSettings.swipeEndYPercent(src))
                view.findViewById<TextView>(idOf("swipe_duration_value", s)).text =
                    String.format(Locale.US, "%dms", GestureSettings.swipeDurationMs(src))
            }
            view.findViewById<TextView>(R.id.hint_duration_value).text =
                String.format(Locale.US, "%.1fs", GestureSettings.hintDurationMs / 1000f)
            view.findViewById<TextView>(R.id.swipe_interval_value).text =
                String.format(Locale.US, "%.1fs", GestureSettings.swipeCooldownMs / 1000f)
            refreshThresholdValues()
        }

        fun bindStepper(
            minusId: Int, plusId: Int, valueId: Int,
            minusChange: (() -> Unit), plusChange: (() -> Unit)
        ) {
            val valueView = view.findViewById<TextView>(valueId)
            fun pulse() {
                valueView.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                valueView.scaleX = 0.5f
                valueView.scaleY = 0.5f
                valueView.animate().scaleX(1f).scaleY(1f)
                    .setDuration(300L).setInterpolator(OvershootInterpolator(3f)).start()
            }
            view.findViewById<View>(minusId).setOnClickListener { minusChange(); refresh(); pulse() }
            view.findViewById<View>(plusId).setOnClickListener { plusChange(); refresh(); pulse() }
        }

        // ── 后台保活（电池优化白名单 + MIUI 自启动引导） ──
        fun refreshKeepAlive() {
            val pm = getSystemService(android.os.PowerManager::class.java)
            val ignored = pm.isIgnoringBatteryOptimizations(packageName)
            view.findViewById<TextView>(R.id.keep_battery_status).text = getString(
                if (ignored) R.string.keep_battery_ok else R.string.keep_battery_off
            )
            view.findViewById<TextView>(R.id.keep_battery_status).setTextColor(
                ContextCompat.getColor(
                    this, if (ignored) R.color.status_ok else R.color.status_bad
                )
            )
            view.findViewById<View>(R.id.btn_keep_battery).setOnClickListener {
                try {
                    startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:$packageName")
                        )
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Open battery settings failed", e)
                }
            }
            view.findViewById<View>(R.id.btn_keep_miui).setOnClickListener {
                try {
                    // MIUI 自启动管理页（不同版本路径可能不同，失败时回退应用详情页）
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:$packageName")
                        )
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Open app details failed", e)
                }
            }
        }
        refreshKeepAlive()

        // ── 诊断信息（版本 / 模型 / 相机 / 崩溃记录 + 导出日志） ──
        view.findViewById<TextView>(R.id.diag_version).text = try {
            val info = packageManager.getPackageInfo(packageName, 0)
            getString(R.string.diag_version, info.versionName, PackageInfoCompat.getLongVersionCode(info))
        } catch (e: Exception) {
            ""
        }
        view.findViewById<TextView>(R.id.diag_model_status).text = getString(
            if (LandmarkerManager.initFailed) R.string.diag_model_failed
            else R.string.diag_model_ok
        )
        val hasCamera = com.codesimplebird.airassistant.fragment.PermissionsFragment.hasPermissions(this) &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        view.findViewById<TextView>(R.id.diag_camera_status).text = getString(
            if (hasCamera) R.string.diag_camera_ok else R.string.diag_camera_failed
        )
        view.findViewById<TextView>(R.id.diag_crash_count).text = getString(
            R.string.diag_crash_count, AppLog.crashLogs().size
        )
        view.findViewById<View>(R.id.btn_export_logs).setOnClickListener {
            exportLogs()
        }

        // ── 滑动设置（右挥/左挥/捏合/握拳/张掌参数区内各一套，各自独立配置） ──
        listOf("_r", "_l", "_p", "_f", "_m").forEach { s ->
            val src = sourceOf(s)
            bindStepper(
                idOf("swipe_x_minus", s), idOf("swipe_x_plus", s), idOf("swipe_x_value", s),
                {
                    GestureSettings.updateSwipeXPercent(
                        src, GestureSettings.swipeXPercent(src) - GestureSettings.SWIPE_POSITION_STEP
                    )
                },
                {
                    GestureSettings.updateSwipeXPercent(
                        src, GestureSettings.swipeXPercent(src) + GestureSettings.SWIPE_POSITION_STEP
                    )
                }
            )
            bindStepper(
                idOf("swipe_start_y_minus", s), idOf("swipe_start_y_plus", s), idOf("swipe_start_y_value", s),
                {
                    GestureSettings.updateSwipeStartYPercent(
                        src, GestureSettings.swipeStartYPercent(src) - GestureSettings.SWIPE_POSITION_STEP
                    )
                },
                {
                    GestureSettings.updateSwipeStartYPercent(
                        src, GestureSettings.swipeStartYPercent(src) + GestureSettings.SWIPE_POSITION_STEP
                    )
                }
            )
            bindStepper(
                idOf("swipe_end_y_minus", s), idOf("swipe_end_y_plus", s), idOf("swipe_end_y_value", s),
                {
                    GestureSettings.updateSwipeEndYPercent(
                        src, GestureSettings.swipeEndYPercent(src) - GestureSettings.SWIPE_POSITION_STEP
                    )
                },
                {
                    GestureSettings.updateSwipeEndYPercent(
                        src, GestureSettings.swipeEndYPercent(src) + GestureSettings.SWIPE_POSITION_STEP
                    )
                }
            )
            bindStepper(
                idOf("swipe_duration_minus", s), idOf("swipe_duration_plus", s), idOf("swipe_duration_value", s),
                {
                    GestureSettings.updateSwipeDurationMs(
                        src, GestureSettings.swipeDurationMs(src) - GestureSettings.SWIPE_DURATION_STEP_MS
                    )
                },
                {
                    GestureSettings.updateSwipeDurationMs(
                        src, GestureSettings.swipeDurationMs(src) + GestureSettings.SWIPE_DURATION_STEP_MS
                    )
                }
            )
        }

        // ── 检测阈值（挥手幅度 / 挥手速度 / 捏合识别阈值，实时生效） ──
        bindStepper(
            R.id.wave_distance_minus,
            R.id.wave_distance_plus,
            R.id.wave_distance_value,
            {
                GestureSettings.updateWaveMinDistance(
                    GestureSettings.waveMinDistance - GestureSettings.WAVE_MIN_DISTANCE_STEP
                )
                refresh()
            },
            {
                GestureSettings.updateWaveMinDistance(
                    GestureSettings.waveMinDistance + GestureSettings.WAVE_MIN_DISTANCE_STEP
                )
                refresh()
            }
        )
        bindStepper(
            R.id.wave_speed_minus,
            R.id.wave_speed_plus,
            R.id.wave_speed_value,
            {
                GestureSettings.updateWaveMinSpeed(
                    GestureSettings.waveMinSpeed - GestureSettings.WAVE_MIN_SPEED_STEP
                )
                refresh()
            },
            {
                GestureSettings.updateWaveMinSpeed(
                    GestureSettings.waveMinSpeed + GestureSettings.WAVE_MIN_SPEED_STEP
                )
                refresh()
            }
        )
        bindStepper(
            R.id.pinch_threshold_minus,
            R.id.pinch_threshold_plus,
            R.id.pinch_threshold_value,
            {
                GestureSettings.updatePinchThreshold(
                    GestureSettings.pinchThreshold - GestureSettings.PINCH_THRESHOLD_STEP
                )
                refresh()
            },
            {
                GestureSettings.updatePinchThreshold(
                    GestureSettings.pinchThreshold + GestureSettings.PINCH_THRESHOLD_STEP
                )
                refresh()
            }
        )
        bindStepper(
            R.id.fist_bend_minus,
            R.id.fist_bend_plus,
            R.id.fist_bend_value,
            {
                GestureSettings.updateFistBendRatio(
                    GestureSettings.fistBendRatio - GestureSettings.FIST_BEND_RATIO_STEP
                )
                refresh()
            },
            {
                GestureSettings.updateFistBendRatio(
                    GestureSettings.fistBendRatio + GestureSettings.FIST_BEND_RATIO_STEP
                )
                refresh()
            }
        )
        bindStepper(
            R.id.palm_extend_minus,
            R.id.palm_extend_plus,
            R.id.palm_extend_value,
            {
                GestureSettings.updatePalmExtendRatio(
                    GestureSettings.palmExtendRatio - GestureSettings.PALM_EXTEND_RATIO_STEP
                )
                refresh()
            },
            {
                GestureSettings.updatePalmExtendRatio(
                    GestureSettings.palmExtendRatio + GestureSettings.PALM_EXTEND_RATIO_STEP
                )
                refresh()
            }
        )
        bindStepper(
            R.id.swipe_interval_minus,
            R.id.swipe_interval_plus,
            R.id.swipe_interval_value,
            {
                GestureSettings.updateSwipeCooldownMs(
                    GestureSettings.swipeCooldownMs - GestureSettings.COOLDOWN_STEP_MS
                )
                refresh()
            },
            {
                GestureSettings.updateSwipeCooldownMs(
                    GestureSettings.swipeCooldownMs + GestureSettings.COOLDOWN_STEP_MS
                )
                refresh()
            }
        )

        // ── 问号帮助（重要设置项说明） ──
        fun bindHelp(helpId: Int, titleRes: Int, messageRes: Int) {
            view.findViewById<View>(helpId).setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                MaterialAlertDialogBuilder(this@MainActivity)
                    .setTitle(titleRes)
                    .setMessage(messageRes)
                    .setPositiveButton(R.string.button_close, null)
                    .show()
            }
        }
        bindHelp(R.id.help_right_wave, R.string.label_right_wave, R.string.help_right_wave)
        bindHelp(R.id.help_left_wave, R.string.label_left_wave, R.string.help_left_wave)
        bindHelp(R.id.help_pinch, R.string.label_pinch, R.string.help_pinch)
        bindHelp(R.id.help_fist, R.string.label_fist, R.string.help_fist)
        bindHelp(R.id.help_palm, R.string.label_palm, R.string.help_palm)
        bindHelp(
            R.id.help_wave_distance,
            R.string.label_wave_displacement,
            R.string.help_wave_distance
        )
        bindHelp(R.id.help_wave_speed, R.string.label_wave_speed, R.string.help_wave_speed)
        bindHelp(
            R.id.help_pinch_threshold,
            R.string.label_pinch_threshold,
            R.string.help_pinch_threshold
        )
        bindHelp(
            R.id.help_fist_sensitivity,
            R.string.label_fist_sensitivity,
            R.string.help_fist_sensitivity
        )
        bindHelp(
            R.id.help_palm_sensitivity,
            R.string.label_palm_sensitivity,
            R.string.help_palm_sensitivity
        )
        bindHelp(
            R.id.help_performance_mode,
            R.string.label_performance_mode,
            R.string.help_performance_mode
        )
        bindHelp(
            R.id.help_swipe_interval,
            R.string.label_swipe_interval,
            R.string.help_swipe_interval
        )
        bindHelp(
            R.id.help_floating_window,
            R.string.label_floating_window,
            R.string.help_floating_window
        )
        bindHelp(
            R.id.help_hint_background,
            R.string.label_hint_background,
            R.string.help_hint_background
        )
        bindHelp(
            R.id.help_show_debug_on_main,
            R.string.label_show_debug_on_main,
            R.string.help_show_debug_on_main
        )

        // ── 手势操作（右挥/左挥开关 + 各自绑定操作方式） ──
        view.findViewById<SwitchCompat>(R.id.switch_right_wave).isChecked =
            GestureSettings.rightWaveEnabled
        view.findViewById<SwitchCompat>(R.id.switch_left_wave).isChecked =
            GestureSettings.leftWaveEnabled

        // 点击/长按位置与时长设置（位置支持百分比/像素单位，内部按像素存储；每个手势独立一套）
        fun refreshPositionValues() {
            val w = GestureSettings.screenWidthPx()
            val h = GestureSettings.screenHeightPx()
            listOf("_r", "_l", "_p", "_f", "_m").forEach { s ->
                val src = sourceOf(s)
                view.findViewById<TextView>(idOf("click_x_value", s)).text =
                    GestureSettings.displayValue(src, GestureSettings.clickXPx(src), w)
                view.findViewById<TextView>(idOf("click_y_value", s)).text =
                    GestureSettings.displayValue(src, GestureSettings.clickYPx(src), h)
                view.findViewById<TextView>(idOf("longpress_x_value", s)).text =
                    GestureSettings.displayValue(src, GestureSettings.longPressXPx(src), w)
                view.findViewById<TextView>(idOf("longpress_y_value", s)).text =
                    GestureSettings.displayValue(src, GestureSettings.longPressYPx(src), h)
                view.findViewById<TextView>(idOf("longpress_duration_value", s)).text =
                    String.format(Locale.US, "%dms", GestureSettings.longPressDurationMs(src))
            }
        }
        listOf("_r", "_l", "_p", "_f", "_m").forEach { s ->
            val src = sourceOf(s)
            bindStepper(
                idOf("click_x_minus", s), idOf("click_x_plus", s), idOf("click_x_value", s),
                {
                    GestureSettings.updateClickXPx(
                        src, GestureSettings.stepPosition(src, GestureSettings.clickXPx(src), GestureSettings.screenWidthPx(), -1)
                    )
                    refreshPositionValues()
                },
                {
                    GestureSettings.updateClickXPx(
                        src, GestureSettings.stepPosition(src, GestureSettings.clickXPx(src), GestureSettings.screenWidthPx(), 1)
                    )
                    refreshPositionValues()
                }
            )
            bindStepper(
                idOf("click_y_minus", s), idOf("click_y_plus", s), idOf("click_y_value", s),
                {
                    GestureSettings.updateClickYPx(
                        src, GestureSettings.stepPosition(src, GestureSettings.clickYPx(src), GestureSettings.screenHeightPx(), -1)
                    )
                    refreshPositionValues()
                },
                {
                    GestureSettings.updateClickYPx(
                        src, GestureSettings.stepPosition(src, GestureSettings.clickYPx(src), GestureSettings.screenHeightPx(), 1)
                    )
                    refreshPositionValues()
                }
            )
            bindStepper(
                idOf("longpress_x_minus", s), idOf("longpress_x_plus", s), idOf("longpress_x_value", s),
                {
                    GestureSettings.updateLongPressXPx(
                        src, GestureSettings.stepPosition(src, GestureSettings.longPressXPx(src), GestureSettings.screenWidthPx(), -1)
                    )
                    refreshPositionValues()
                },
                {
                    GestureSettings.updateLongPressXPx(
                        src, GestureSettings.stepPosition(src, GestureSettings.longPressXPx(src), GestureSettings.screenWidthPx(), 1)
                    )
                    refreshPositionValues()
                }
            )
            bindStepper(
                idOf("longpress_y_minus", s), idOf("longpress_y_plus", s), idOf("longpress_y_value", s),
                {
                    GestureSettings.updateLongPressYPx(
                        src, GestureSettings.stepPosition(src, GestureSettings.longPressYPx(src), GestureSettings.screenHeightPx(), -1)
                    )
                    refreshPositionValues()
                },
                {
                    GestureSettings.updateLongPressYPx(
                        src, GestureSettings.stepPosition(src, GestureSettings.longPressYPx(src), GestureSettings.screenHeightPx(), 1)
                    )
                    refreshPositionValues()
                }
            )
            bindStepper(
                idOf("longpress_duration_minus", s), idOf("longpress_duration_plus", s),
                idOf("longpress_duration_value", s),
                {
                    GestureSettings.updateLongPressDurationMs(
                        src, GestureSettings.longPressDurationMs(src) - GestureSettings.LONGPRESS_DURATION_STEP_MS
                    )
                    refreshPositionValues()
                },
                {
                    GestureSettings.updateLongPressDurationMs(
                        src, GestureSettings.longPressDurationMs(src) + GestureSettings.LONGPRESS_DURATION_STEP_MS
                    )
                    refreshPositionValues()
                }
            )
        }

        // 值刷新动效：所有位置值小缩放脉冲
        fun pulseRowValues() {
            val names = listOf(
                "click_x_value", "click_y_value",
                "longpress_x_value", "longpress_y_value"
            )
            listOf("_r", "_l", "_p", "_f", "_m").forEach { s ->
                names.forEach { name ->
                    val tv = view.findViewById<TextView>(idOf(name, s))
                    tv.animate().cancel()
                    tv.scaleX = 0.6f
                    tv.scaleY = 0.6f
                    tv.animate().scaleX(1f).scaleY(1f)
                        .setDuration(250L).setInterpolator(OvershootInterpolator(2f)).start()
                }
            }
        }

        // 位置单位切换：百分比 / 像素坐标（每个手势独立，互不影响）
        fun bindUnitSpinner(spinnerId: Int, src: GestureSource) {
            val spinner = view.findViewById<androidx.appcompat.widget.AppCompatSpinner>(spinnerId)
            spinner.setSelection(GestureSettings.positionUnit(src))
            spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    GestureSettings.updatePositionUnit(src, pos)
                    pulseRowValues()
                    refreshPositionValues()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
        bindUnitSpinner(R.id.spinner_unit_r, GestureSource.RIGHT_WAVE)
        bindUnitSpinner(R.id.spinner_unit_l, GestureSource.LEFT_WAVE)
        bindUnitSpinner(R.id.spinner_unit_p, GestureSource.PINCH)
        bindUnitSpinner(R.id.spinner_unit_f, GestureSource.FIST)
        bindUnitSpinner(R.id.spinner_unit_m, GestureSource.PALM)
        refreshPositionValues()

        // 方向/动作分段：支持 4 段或 5 段（捏合含第 5 段「拖动」）互锁刷新
        fun bindDirectionSegment(
            segUp: TextView, segDown: TextView, segClick: TextView, segLongPress: TextView,
            current: () -> Int, update: (Int) -> Unit, refreshAll: () -> Unit,
            segDrag: TextView? = null
        ) {
            fun refresh() {
                val cur = current()
                segUp.isSelected = cur == GestureSettings.ACTION_SWIPE_UP
                segDown.isSelected = cur == GestureSettings.ACTION_SWIPE_DOWN
                segClick.isSelected = cur == GestureSettings.ACTION_CLICK
                segLongPress.isSelected = cur == GestureSettings.ACTION_LONG_PRESS
                segDrag?.isSelected = cur == GestureSettings.ACTION_DRAG
            }
            refresh()
            segUp.setOnClickListener { update(GestureSettings.ACTION_SWIPE_UP); refresh(); refreshAll(); it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }
            segDown.setOnClickListener { update(GestureSettings.ACTION_SWIPE_DOWN); refresh(); refreshAll(); it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }
            segClick.setOnClickListener { update(GestureSettings.ACTION_CLICK); refresh(); refreshAll(); it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }
            segLongPress.setOnClickListener { update(GestureSettings.ACTION_LONG_PRESS); refresh(); refreshAll(); it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }
            segDrag?.setOnClickListener { update(GestureSettings.ACTION_DRAG); refresh(); refreshAll(); it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK) }
        }

        // 右挥/左挥参数区折叠：点击标题展开/收起（箭头旋转 + 参数区渐变动效）
        // 展开状态为类字段，重开面板时保持上次折叠状态

        fun applyParamsExpanded(containerId: Int, chevronId: Int, expanded: Boolean) {
            val container = view.findViewById<View>(containerId)
            val chevron = view.findViewById<ImageView>(chevronId)
            if (expanded == (container.visibility == View.VISIBLE)) {
                chevron.rotation = if (expanded) 0f else 180f
                return
            }
            if (expanded) {
                container.visibility = View.VISIBLE
                container.alpha = 0f
                container.translationY = 10f
                container.animate().alpha(1f).translationY(0f).setDuration(200L)
                    .setInterpolator(DecelerateInterpolator()).start()
            } else {
                container.animate().alpha(0f).translationY(-8f).setDuration(160L)
                    .withEndAction {
                        container.visibility = View.GONE
                        container.alpha = 1f
                        container.translationY = 0f
                    }.start()
            }
            chevron.animate().rotation(if (expanded) 0f else 180f).setDuration(200L).start()
        }

        view.findViewById<View>(R.id.row_toggle_right_params).setOnClickListener {
            rightParamsExpanded = !rightParamsExpanded
            applyParamsExpanded(R.id.container_right_params, R.id.chevron_right_params, rightParamsExpanded)
        }
        view.findViewById<View>(R.id.row_toggle_left_params).setOnClickListener {
            leftParamsExpanded = !leftParamsExpanded
            applyParamsExpanded(R.id.container_left_params, R.id.chevron_left_params, leftParamsExpanded)
        }
        view.findViewById<View>(R.id.row_toggle_pinch_params).setOnClickListener {
            pinchParamsExpanded = !pinchParamsExpanded
            applyParamsExpanded(R.id.container_pinch_params, R.id.chevron_pinch_params, pinchParamsExpanded)
        }
        view.findViewById<View>(R.id.row_toggle_fist_params).setOnClickListener {
            fistParamsExpanded = !fistParamsExpanded
            applyParamsExpanded(R.id.container_fist_params, R.id.chevron_fist_params, fistParamsExpanded)
        }
        view.findViewById<View>(R.id.row_toggle_palm_params).setOnClickListener {
            palmParamsExpanded = !palmParamsExpanded
            applyParamsExpanded(R.id.container_palm_params, R.id.chevron_palm_params, palmParamsExpanded)
        }
        view.findViewById<View>(R.id.row_toggle_gesture_actions).setOnClickListener {
            gestureActionsExpanded = !gestureActionsExpanded
            applyParamsExpanded(
                R.id.container_gesture_actions,
                R.id.chevron_gesture_actions,
                gestureActionsExpanded
            )
        }
        applyParamsExpanded(
            R.id.container_gesture_actions,
            R.id.chevron_gesture_actions,
            gestureActionsExpanded
        )
        applyParamsExpanded(
            R.id.container_right_params,
            R.id.chevron_right_params,
            rightParamsExpanded
        )
        applyParamsExpanded(
            R.id.container_left_params,
            R.id.chevron_left_params,
            leftParamsExpanded
        )
        applyParamsExpanded(
            R.id.container_pinch_params,
            R.id.chevron_pinch_params,
            pinchParamsExpanded
        )
        applyParamsExpanded(
            R.id.container_fist_params,
            R.id.chevron_fist_params,
            fistParamsExpanded
        )
        applyParamsExpanded(
            R.id.container_palm_params,
            R.id.chevron_palm_params,
            palmParamsExpanded
        )
        applyParamsExpanded(
            R.id.container_advanced_settings,
            R.id.chevron_advanced_settings,
            advancedSettingsExpanded
        )

        // ── 设置分区 Tab：手势 / 高级 / 通用 ──
        val tabGesture = view.findViewById<TextView>(R.id.tab_gesture)
        val tabAdvanced = view.findViewById<TextView>(R.id.tab_advanced)
        val tabGeneral = view.findViewById<TextView>(R.id.tab_general)
        val tabGestureHeader = view.findViewById<View>(R.id.tab_gesture_header)
        val tabGestureLl = view.findViewById<View>(R.id.tab_gesture_ll)
        val tabAdvancedLl = view.findViewById<View>(R.id.advanced_settings_card)
        val tabGeneralLl = view.findViewById<View>(R.id.tab_general_ll)

        // 行显隐带淡入淡出动效
        fun animateVisibility(v: View, visible: Boolean) {
            v.animate().cancel()
            if (visible) {
                if (v.visibility == View.VISIBLE) return
                v.visibility = View.VISIBLE
                v.alpha = 0f
                v.translationY = 14f
                v.animate().alpha(1f).translationY(0f).setDuration(220L)
                    .setInterpolator(DecelerateInterpolator()).start()
            } else {
                if (v.visibility != View.VISIBLE) return
                v.animate().alpha(0f).translationY(-10f).setDuration(160L)
                    .withEndAction {
                        v.visibility = View.GONE
                        v.alpha = 1f
                        v.translationY = 0f
                    }.start()
            }
        }

        // ── 设置分区 Tab 切换（立即切换 + 新内容浮入淡入） ──
        fun switchSettingsTab(tab: Int) {
            settingsTab = tab
            tabGesture.isSelected = tab == 0
            tabAdvanced.isSelected = tab == 1
            tabGeneral.isSelected = tab == 2
            // 先完成可见性切换（布局立即重排），避免"旧内容先淡出再出现"的断层感
            tabGestureHeader.visibility = if (tab == 0) View.VISIBLE else View.GONE
            tabGestureLl.visibility = if (tab == 0) View.VISIBLE else View.GONE
            tabAdvancedLl.visibility = if (tab == 1) View.VISIBLE else View.GONE
            tabGeneralLl.visibility = if (tab == 2) View.VISIBLE else View.GONE
            // 切换分区后回到面板顶部，避免停留在上一个分区的滚动位置
            view.scrollTo(0, 0)
            // 新内容从下方浮入 + 淡入（柔和收尾）
            val active = when (tab) {
                0 -> tabGestureLl
                1 -> tabAdvancedLl
                else -> tabGeneralLl
            }
            active.animate().cancel()
            active.alpha = 0f
            active.translationY = 26f
            active.animate().alpha(1f).translationY(0f).setDuration(280L)
                .setInterpolator(DecelerateInterpolator()).start()
        }
        tabGesture.setOnClickListener {
            switchSettingsTab(0)
            it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
        tabAdvanced.setOnClickListener {
            switchSettingsTab(1)
            it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
        tabGeneral.setOnClickListener {
            switchSettingsTab(2)
            it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
        switchSettingsTab(settingsTab)

        // 各方向参数区：内容随该方向选择的操作联动，同时更新折叠态动作摘要胶囊
        fun actionLabelRes(action: Int): Int = when (action) {
            GestureSettings.ACTION_SWIPE_DOWN -> R.string.segment_down
            GestureSettings.ACTION_CLICK -> R.string.action_click
            GestureSettings.ACTION_LONG_PRESS -> R.string.action_longpress
            GestureSettings.ACTION_DRAG -> R.string.segment_drag
            else -> R.string.segment_up
        }

        fun refreshSectionVisibility(suffix: String, action: Int) {
            val s = "_$suffix"
            view.findViewById<TextView>(idOf("badge_action", s))?.setText(actionLabelRes(action))
            val needSwipe = action == GestureSettings.ACTION_SWIPE_UP ||
                action == GestureSettings.ACTION_SWIPE_DOWN
            val needClick = action == GestureSettings.ACTION_CLICK
            val needLongPress = action == GestureSettings.ACTION_LONG_PRESS
            val needPosition = needClick || needLongPress
            animateVisibility(view.findViewById(idOf("row_swipe_x", s)), needSwipe)
            animateVisibility(view.findViewById(idOf("divider_swipe_x", s)), needSwipe)
            animateVisibility(view.findViewById(idOf("row_swipe_start_y", s)), needSwipe)
            animateVisibility(view.findViewById(idOf("divider_swipe_y", s)), needSwipe)
            animateVisibility(view.findViewById(idOf("row_swipe_end_y", s)), needSwipe)
            animateVisibility(view.findViewById(idOf("divider_swipe_end", s)), needSwipe)
            animateVisibility(view.findViewById(idOf("row_swipe_duration", s)), needSwipe)
            animateVisibility(view.findViewById(idOf("divider_swipe_dur", s)), needPosition)
            animateVisibility(view.findViewById(idOf("row_unit", s)), needPosition)
            animateVisibility(view.findViewById(idOf("divider_unit", s)), needPosition)
            animateVisibility(view.findViewById(idOf("row_click_x", s)), needClick)
            animateVisibility(view.findViewById(idOf("divider_click", s)), needClick)
            animateVisibility(view.findViewById(idOf("row_click_y", s)), needClick)
            animateVisibility(view.findViewById(idOf("divider_longpress", s)), needPosition)
            animateVisibility(view.findViewById(idOf("row_longpress_x", s)), needLongPress)
            animateVisibility(view.findViewById(idOf("divider_longpress_xy", s)), needLongPress)
            animateVisibility(view.findViewById(idOf("row_longpress_y", s)), needLongPress)
            animateVisibility(view.findViewById(idOf("divider_longpress_dur", s)), needLongPress)
            animateVisibility(view.findViewById(idOf("row_longpress_duration", s)), needLongPress)
        }

        fun refreshActionVisibility() {
            refreshSectionVisibility("r", GestureSettings.rightWaveAction)
            refreshSectionVisibility("l", GestureSettings.leftWaveAction)
            refreshSectionVisibility("p", GestureSettings.pinchAction)
            refreshSectionVisibility("f", GestureSettings.fistAction)
            refreshSectionVisibility("m", GestureSettings.palmAction)
        }

        // 手势未开启时隐藏其操作与参数区（带淡入淡出动效）
        fun refreshGestureSections() {
            animateVisibility(
                view.findViewById(R.id.container_right_gesture),
                GestureSettings.rightWaveEnabled
            )
            animateVisibility(
                view.findViewById(R.id.container_left_gesture),
                GestureSettings.leftWaveEnabled
            )
            animateVisibility(
                view.findViewById(R.id.container_fist_gesture),
                GestureSettings.fistEnabled
            )
            animateVisibility(
                view.findViewById(R.id.container_palm_gesture),
                GestureSettings.palmEnabled
            )
            animateVisibility(
                view.findViewById(R.id.container_pinch_gesture),
                GestureSettings.pinchEnabled
            )
            view.findViewById<View>(R.id.badge_action_r)?.alpha =
                if (GestureSettings.rightWaveEnabled) 1f else 0.45f
            view.findViewById<View>(R.id.badge_action_l)?.alpha =
                if (GestureSettings.leftWaveEnabled) 1f else 0.45f
            view.findViewById<View>(R.id.badge_action_p)?.alpha =
                if (GestureSettings.pinchEnabled) 1f else 0.45f
            view.findViewById<View>(R.id.badge_action_f)?.alpha =
                if (GestureSettings.fistEnabled) 1f else 0.45f
            view.findViewById<View>(R.id.badge_action_m)?.alpha =
                if (GestureSettings.palmEnabled) 1f else 0.45f
        }

        view.findViewById<SwitchCompat>(R.id.switch_right_wave)
            .setOnCheckedChangeListener { _, checked ->
                GestureSettings.updateRightWaveEnabled(checked)
                refreshGestureSections()
            }
        view.findViewById<SwitchCompat>(R.id.switch_left_wave)
            .setOnCheckedChangeListener { _, checked ->
                GestureSettings.updateLeftWaveEnabled(checked)
                refreshGestureSections()
            }
        view.findViewById<SwitchCompat>(R.id.switch_pinch).isChecked =
            GestureSettings.pinchEnabled
        view.findViewById<SwitchCompat>(R.id.switch_pinch)
            .setOnCheckedChangeListener { _, checked ->
                GestureSettings.updatePinchEnabled(checked)
                refreshGestureSections()
            }
        view.findViewById<SwitchCompat>(R.id.switch_fist).isChecked =
            GestureSettings.fistEnabled
        view.findViewById<SwitchCompat>(R.id.switch_fist)
            .setOnCheckedChangeListener { _, checked ->
                GestureSettings.updateFistEnabled(checked)
                refreshGestureSections()
            }
        view.findViewById<SwitchCompat>(R.id.switch_palm).isChecked =
            GestureSettings.palmEnabled
        view.findViewById<SwitchCompat>(R.id.switch_palm)
            .setOnCheckedChangeListener { _, checked ->
                GestureSettings.updatePalmEnabled(checked)
                refreshGestureSections()
            }
        refreshGestureSections()

        bindDirectionSegment(
            view.findViewById(R.id.seg_right_up),
            view.findViewById(R.id.seg_right_down),
            view.findViewById(R.id.seg_right_click),
            view.findViewById(R.id.seg_right_longpress),
            { GestureSettings.rightWaveAction },
            { GestureSettings.updateRightWaveAction(it) },
            { refreshActionVisibility() }
        )
        bindDirectionSegment(
            view.findViewById(R.id.seg_left_up),
            view.findViewById(R.id.seg_left_down),
            view.findViewById(R.id.seg_left_click),
            view.findViewById(R.id.seg_left_longpress),
            { GestureSettings.leftWaveAction },
            { GestureSettings.updateLeftWaveAction(it) },
            { refreshActionVisibility() }
        )
        bindDirectionSegment(
            view.findViewById(R.id.seg_pinch_up),
            view.findViewById(R.id.seg_pinch_down),
            view.findViewById(R.id.seg_pinch_click),
            view.findViewById(R.id.seg_pinch_longpress),
            { GestureSettings.pinchAction },
            { GestureSettings.updatePinchAction(it) },
            { refreshActionVisibility() },
            segDrag = view.findViewById(R.id.seg_pinch_drag)
        )
        bindDirectionSegment(
            view.findViewById(R.id.seg_fist_up),
            view.findViewById(R.id.seg_fist_down),
            view.findViewById(R.id.seg_fist_click),
            view.findViewById(R.id.seg_fist_longpress),
            { GestureSettings.fistAction },
            { GestureSettings.updateFistAction(it) },
            { refreshActionVisibility() }
        )
        bindDirectionSegment(
            view.findViewById(R.id.seg_palm_up),
            view.findViewById(R.id.seg_palm_down),
            view.findViewById(R.id.seg_palm_click),
            view.findViewById(R.id.seg_palm_longpress),
            { GestureSettings.palmAction },
            { GestureSettings.updatePalmAction(it) },
            { refreshActionVisibility() }
        )
        refreshActionVisibility()

        // ── 提示与反馈 ──
        view.findViewById<SwitchCompat>(R.id.switch_show_hint).isChecked =
            GestureSettings.showHint
        view.findViewById<SwitchCompat>(R.id.switch_show_hint)
            .setOnCheckedChangeListener { _, checked ->
                GestureSettings.updateShowHint(checked)
            }

        view.findViewById<SwitchCompat>(R.id.switch_hint_background).isChecked =
            GestureSettings.hintInBackground
        view.findViewById<SwitchCompat>(R.id.switch_hint_background)
            .setOnCheckedChangeListener { _, checked ->
                GestureSettings.updateHintInBackground(checked)
            }

        bindStepper(
            R.id.hint_duration_minus, R.id.hint_duration_plus, R.id.hint_duration_value,
            {
                GestureSettings.updateHintDurationMs(
                    GestureSettings.hintDurationMs - GestureSettings.HINT_DURATION_STEP_MS
                )
            },
            {
                GestureSettings.updateHintDurationMs(
                    GestureSettings.hintDurationMs + GestureSettings.HINT_DURATION_STEP_MS
                )
            }
        )

        view.findViewById<SwitchCompat>(R.id.switch_floating_window).isChecked =
            GestureSettings.floatingWindowEnabled
        view.findViewById<SwitchCompat>(R.id.switch_floating_window)
            .setOnCheckedChangeListener { _, checked ->
                GestureSettings.updateFloatingWindowEnabled(checked)
                // 开启悬浮窗时按需引导"显示在其他应用上层"授权
                if (checked && !Settings.canDrawOverlays(this)) {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            }

        view.findViewById<SwitchCompat>(R.id.switch_vibration).isChecked =
            GestureSettings.vibrationEnabled
        view.findViewById<SwitchCompat>(R.id.switch_vibration)
            .setOnCheckedChangeListener { _, checked ->
                GestureSettings.updateVibrationEnabled(checked)
            }

        view.findViewById<SwitchCompat>(R.id.switch_show_debug_on_main)?.let { sw ->
            sw.isChecked = GestureSettings.showDebugOnMain
            sw.setOnCheckedChangeListener { _, checked ->
                GestureSettings.updateShowDebugOnMain(checked)
                onDebugModeChanged?.invoke(checked)
            }
        }

        val performanceSpinner =
            view.findViewById<androidx.appcompat.widget.AppCompatSpinner>(R.id.spinner_performance_mode)
        performanceSpinner.setSelection(GestureSettings.performanceMode)
        performanceSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (pos == GestureSettings.performanceMode) return
                GestureSettings.updatePerformanceMode(pos)
                HandGestureService.onPerformanceModeToggle?.invoke()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // 界面风格：浅色 / 深色 / 赛博，选择后立即重建页面并持久化
        val themeSpinner =
            view.findViewById<androidx.appcompat.widget.AppCompatSpinner>(R.id.spinner_theme)
        themeSpinner.setSelection(GestureSettings.themeMode)
        themeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (pos == GestureSettings.themeMode) return
                v?.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                GestureSettings.updateThemeMode(pos)
                dialog.dismiss()
                recreate()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // 语言下拉框：选择后立即生效并记住选择（选项固定「中文 / English」）
        val hudOpacityValue = view.findViewById<TextView>(R.id.hud_opacity_value)
        val hudOpacityMinus = view.findViewById<View>(R.id.hud_opacity_minus)
        val hudOpacityPlus = view.findViewById<View>(R.id.hud_opacity_plus)
        if (hudOpacityValue != null && hudOpacityMinus != null && hudOpacityPlus != null) {
            fun renderHudOpacity() {
                hudOpacityValue.text = String.format(Locale.US, "%d%%", GestureSettings.hudOpacityPercent)
            }
            fun pulseOpacity() {
                hudOpacityValue.animate().cancel()
                hudOpacityValue.scaleX = 1.15f
                hudOpacityValue.scaleY = 1.15f
                hudOpacityValue.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
            }
            renderHudOpacity()
            attachPressScale(hudOpacityMinus)
            attachPressScale(hudOpacityPlus)
            hudOpacityMinus.setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                GestureSettings.updateHudOpacityPercent(
                    GestureSettings.hudOpacityPercent - GestureSettings.STEP_HUD_OPACITY_PERCENT
                )
                renderHudOpacity()
                pulseOpacity()
                applyHudOpacity()
            }
            hudOpacityPlus.setOnClickListener {
                it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                GestureSettings.updateHudOpacityPercent(
                    GestureSettings.hudOpacityPercent + GestureSettings.STEP_HUD_OPACITY_PERCENT
                )
                renderHudOpacity()
                pulseOpacity()
                applyHudOpacity()
            }
        }

        val languageSpinner =
            view.findViewById<androidx.appcompat.widget.AppCompatSpinner>(R.id.spinner_language)
        languageSpinner.setSelection(
            if (LocaleHelper.getLanguage(this@MainActivity) == "zh") 0 else 1
        )
        languageSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                val current = if (LocaleHelper.getLanguage(this@MainActivity) == "zh") 0 else 1
                if (pos == current) return
                v?.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                LocaleHelper.setLanguage(this@MainActivity, if (pos == 0) "zh" else "en")
                dialog.dismiss()
                recreate()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // 无障碍设置快捷入口
        view.findViewById<View>(R.id.btn_accessibility_settings).setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            dialog.dismiss()
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }

        // 完全退出
        view.findViewById<View>(R.id.btn_exit).setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            dialog.dismiss()
            exitApp()
        }
        attachPressScale(view.findViewById(R.id.btn_accessibility_settings))
        attachPressScale(view.findViewById(R.id.btn_exit))

        refresh()
    }

    /** iOS 风格按压缩放反馈（按下缩小、松开弹性回弹，带轻震） */
    private fun attachPressScale(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(90L).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160L)
                        .setInterpolator(OvershootInterpolator(2f)).start()
                }
            }
            false
        }
    }

    override fun onDestroy() {
        successFeedbackHandler.removeCallbacksAndMessages(null)
        failureFeedbackHandler.removeCallbacksAndMessages(null)
        statusHandler.removeCallbacksAndMessages(null)
        settingsPreloadHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /**
     * 完全退出：停止前台服务（释放摄像头、移除悬浮窗、释放模型）并关闭界面。
     * 避免只 finish() 导致服务与悬浮窗继续在后台运行。
     */
    fun exitApp() {
        Log.d(TAG, "Exit requested -> stopping service and finishing")
        // 标记正常退出（崩溃检测用）
        CrashHandler.markNormalExit()
        // 清除会话标志：系统若随后重启服务（START_STICKY），服务会自行停止而非空转
        HandGestureService.userSessionActive = false
        HandGestureService.instance?.stopSelf()
        stopService(Intent(this, HandGestureService::class.java))
        // 释放共享模型（在推理线程上执行，避免与正在进行的推理竞争）
        LandmarkerManager.visionExecutor.execute { LandmarkerManager.release() }
        finish()
    }

    /** 导出诊断日志：打包日志文件并通过系统分享 */
    private fun exportLogs() {
        val logs = AppLog.crashLogs()
        if (logs.isEmpty()) {
            android.widget.Toast.makeText(this, R.string.no_logs, android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val zipTarget = File(cacheDir, "handlandmarker_logs.zip")
            java.util.zip.ZipOutputStream(zipTarget.outputStream()).use { zos ->
                logs.forEach { f ->
                    zos.putNextEntry(java.util.zip.ZipEntry(f.name))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            val uri = androidx.core.content.FileProvider.getUriForFile(
                this, "$packageName.fileprovider", zipTarget
            )
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(send, getString(R.string.button_export_logs)))
        } catch (e: Exception) {
            Log.e(TAG, "Export logs failed", e)
            android.widget.Toast.makeText(this, R.string.export_failed, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}
