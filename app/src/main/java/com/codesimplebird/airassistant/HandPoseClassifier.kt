package com.codesimplebird.airassistant

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import kotlin.math.hypot

/**
 * 基于 21 个手部关键点的静态姿态判定（无需额外模型）。
 *
 * 弯曲度 = 指尖到掌心(lm9)距离 / 掌宽(lm5-lm17)，归一化后跨机型稳定。
 * - 握拳：四指（食/中/无名/小指）全部明显弯曲
 * - 张掌：四指全部明显伸展
 * 捏合时拇指与食指弯曲、但其余手指通常伸展，不会误判为握拳。
 */
object HandPoseClassifier {

    /** 握拳判定：指尖-掌心距 / 掌宽 低于该值视为弯曲 */
    const val FIST_BEND_RATIO = 0.55f

    /** 张掌判定：指尖-掌心距 / 掌宽 高于该值视为伸展 */
    const val PALM_EXTEND_RATIO = 0.85f

    private const val MIN_PALM_WIDTH = 0.02f

    private val FINGER_TIPS = intArrayOf(8, 12, 16, 20)

    fun isFist(hand: List<NormalizedLandmark>, bendRatio: Float = FIST_BEND_RATIO): Boolean {
        if (hand.size < 21) return false
        val palmWidth = distance(hand[5], hand[17])
        if (palmWidth < MIN_PALM_WIDTH) return false
        return FINGER_TIPS.all { tip ->
            bendRatio(hand[tip], hand[9], palmWidth) < bendRatio
        }
    }

    fun isOpenPalm(hand: List<NormalizedLandmark>, extendRatio: Float = PALM_EXTEND_RATIO): Boolean {
        if (hand.size < 21) return false
        val palmWidth = distance(hand[5], hand[17])
        if (palmWidth < MIN_PALM_WIDTH) return false
        return FINGER_TIPS.all { tip ->
            bendRatio(hand[tip], hand[9], palmWidth) > extendRatio
        }
    }

    private fun bendRatio(
        tip: NormalizedLandmark,
        palmCenter: NormalizedLandmark,
        palmWidth: Float
    ): Float = distance(tip, palmCenter) / palmWidth

    private fun distance(a: NormalizedLandmark, b: NormalizedLandmark): Float =
        hypot(b.x() - a.x(), b.y() - a.y())
}
