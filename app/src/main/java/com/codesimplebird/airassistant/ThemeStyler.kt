package com.codesimplebird.airassistant

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * 主题入口：
 * - Light/Dark 由 AppCompat 夜间模式 + values-night 色板渲染（系统级可靠对比度）
 * - Cyber 在 Dark 基础上，把强调色从品牌橙转向青色（开关/数值/帮助/状态高亮）
 */
object ThemeStyler {

    /** Cyber 主强调色（青色） */
    val CYBER_ACCENT: Int = Color.rgb(0, 240, 255)

    fun applyMode(activity: Activity, mode: Int) {
        AppCompatDelegate.setDefaultNightMode(
            if (mode == GestureSettings.THEME_LIGHT) {
                AppCompatDelegate.MODE_NIGHT_NO
            } else {
                AppCompatDelegate.MODE_NIGHT_YES
            }
        )
        val paletteLight = mode == GestureSettings.THEME_LIGHT
        WindowInsetsControllerCompat(
            activity.window, activity.window.decorView
        ).apply {
            isAppearanceLightStatusBars = paletteLight
            isAppearanceLightNavigationBars = paletteLight
        }
    }

    /** Cyber 青色强调：开关/数值/帮助图标/状态图标 */
    fun applyCyberAccent(root: View) {
        styleView(root)
    }

    /** 状态卡点亮色：Cyber 用青色，其余用品牌橙 */
    fun highlightColor(mode: Int): Int =
        if (mode == GestureSettings.THEME_CYBER) CYBER_ACCENT else Color.rgb(255, 122, 0)

    private fun styleView(view: View) {
        val name = resourceName(view)
        when (view) {
            is SwitchCompat -> {
                view.trackTintList = ColorStateList.valueOf(CYBER_ACCENT)
            }
            is TextView -> {
                if (name.contains("value") && view.currentTextColor != Color.rgb(242, 242, 247)) {
                    view.setTextColor(CYBER_ACCENT)
                }
            }
            is ImageView -> {
                if (name.contains("help") || name.contains("status_icon")) {
                    view.setColorFilter(CYBER_ACCENT)
                }
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                styleView(view.getChildAt(i))
            }
        }
    }

    private fun resourceName(view: View): String {
        if (view.id == View.NO_ID) return ""
        return runCatching { view.resources.getResourceEntryName(view.id) }.getOrDefault("")
    }
}
