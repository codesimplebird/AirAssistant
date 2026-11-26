package com.codesimplebird.airassistant

import android.content.Context

/**
 * 挥手检测结果提示文案（前台 TextView 与后台 Toast 共用）。
 */
object GestureFeedbackText {

    fun build(
        context: Context,
        direction: WaveDetector.Direction,
        effective: Boolean,
        reason: String
    ): String {
        val (dirText, action) = when (direction) {
            WaveDetector.Direction.RIGHT ->
                context.getString(R.string.feedback_right_wave) to GestureSettings.rightWaveAction
            WaveDetector.Direction.LEFT ->
                context.getString(R.string.feedback_left_wave) to GestureSettings.leftWaveAction
            WaveDetector.Direction.NONE -> return ""
        }
        val actionLabel = when (action) {
            GestureSettings.ACTION_SWIPE_DOWN -> context.getString(R.string.segment_down)
            GestureSettings.ACTION_CLICK -> context.getString(R.string.action_click)
            GestureSettings.ACTION_LONG_PRESS -> context.getString(R.string.action_longpress)
            else -> context.getString(R.string.segment_up)
        }
        return buildString {
            append(if (effective) "✅ " else "⚠️ ")
            append(dirText).append(" → ").append(actionLabel)
            when {
                effective -> append("  ").append(context.getString(R.string.feedback_applied))
                reason == "cooldown" -> append("（")
                    .append(context.getString(R.string.feedback_not_applied_cooldown))
                    .append("）")
                reason == "disabled" -> append("（")
                    .append(context.getString(R.string.feedback_not_applied_disabled))
                    .append("）")
                reason == "action_disabled" -> append("（")
                    .append(context.getString(R.string.feedback_not_applied_action_off))
                    .append("）")
                reason == "accessibility_off" -> append("（")
                    .append(context.getString(R.string.feedback_not_applied_accessibility))
                    .append("）")
            }
        }
    }

    fun buildPinch(context: Context, effective: Boolean, reason: String): String {
        val actionText = when (GestureSettings.pinchAction) {
            GestureSettings.ACTION_SWIPE_UP -> context.getString(R.string.feedback_pinch_up)
            GestureSettings.ACTION_SWIPE_DOWN -> context.getString(R.string.feedback_pinch_down)
            GestureSettings.ACTION_LONG_PRESS -> context.getString(R.string.feedback_pinch_longpress)
            GestureSettings.ACTION_DRAG -> context.getString(R.string.feedback_pinch_drag)
            else -> context.getString(R.string.feedback_pinch_click)
        }
        return buildString {
            append(if (effective) "✅ " else "⚠️ ")
            append(actionText)
            when {
                effective -> append("  ").append(context.getString(R.string.feedback_applied))
                reason == "cooldown" -> append("（")
                    .append(context.getString(R.string.feedback_not_applied_cooldown))
                    .append("）")
                reason == "disabled" -> append("（")
                    .append(context.getString(R.string.feedback_not_applied_disabled))
                    .append("）")
                reason == "action_disabled" -> append("（")
                    .append(context.getString(R.string.feedback_not_applied_action_off))
                    .append("）")
                reason == "accessibility_off" -> append("（")
                    .append(context.getString(R.string.feedback_not_applied_accessibility))
                    .append("）")
            }
        }
    }

    fun buildStatic(
        context: Context,
        gesture: HandLandmarkerHelper.StaticGesture,
        action: Int,
        effective: Boolean,
        reason: String
    ): String {
        val actionText = when (action) {
            GestureSettings.ACTION_SWIPE_UP -> context.getString(
                if (gesture == HandLandmarkerHelper.StaticGesture.FIST) {
                    R.string.feedback_fist_up
                } else {
                    R.string.feedback_palm_up
                }
            )
            GestureSettings.ACTION_SWIPE_DOWN -> context.getString(
                if (gesture == HandLandmarkerHelper.StaticGesture.FIST) {
                    R.string.feedback_fist_down
                } else {
                    R.string.feedback_palm_down
                }
            )
            GestureSettings.ACTION_LONG_PRESS -> context.getString(
                if (gesture == HandLandmarkerHelper.StaticGesture.FIST) {
                    R.string.feedback_fist_longpress
                } else {
                    R.string.feedback_palm_longpress
                }
            )
            else -> context.getString(
                if (gesture == HandLandmarkerHelper.StaticGesture.FIST) {
                    R.string.feedback_fist_click
                } else {
                    R.string.feedback_palm_click
                }
            )
        }
        return buildString {
            append(if (effective) "✅ " else "⚠️ ")
            append(actionText)
            when {
                effective -> append("  ").append(context.getString(R.string.feedback_applied))
                reason == "cooldown" -> append("（")
                    .append(context.getString(R.string.feedback_not_applied_cooldown))
                    .append("）")
                reason == "disabled" -> append("（")
                    .append(context.getString(R.string.feedback_not_applied_disabled))
                    .append("）")
                reason == "action_disabled" -> append("（")
                    .append(context.getString(R.string.feedback_not_applied_action_off))
                    .append("）")
                reason == "accessibility_off" -> append("（")
                    .append(context.getString(R.string.feedback_not_applied_accessibility))
                    .append("）")
            }
        }
    }
}
