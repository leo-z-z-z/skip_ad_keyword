package com.example.dramaassist

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * 手势构建与分发工具
 *
 * 完全通过系统 dispatchGesture 原生 API 实现，模拟真人手指操作轨迹。
 *
 * 拟人化要点（避免被识别为机器脚本）：
 * 1. 轨迹是二次贝塞尔曲线而非直线——真人手指滑动带弧度
 * 2. 整条轨迹用**单笔画多点采样**一次画完（不使用 continueStroke）。
 *    部分厂商 ROM（如 vivo OriginOS）对 continueStroke 的连续笔画支持不完整，
 *    会出现"只走完第一段、手指中途抬起"导致滑动只完成一半的问题。
 * 3. 叠加一条低频正弦**横向漂移**，模拟手腕的自然摆动（两端衰减，不影响起终点）
 * 4. 起点、终点在一定范围内随机偏移，每次操作落点都不相同
 * 5. 时长、行程均带随机浮动
 */
object GestureHelper {

    /** 单次滑动的最小时长（毫秒），真人快速滑动约 260ms */
    private const val MIN_DURATION_MS = 280L

    /** 单次滑动的最大时长（毫秒），真人慢速滑动约 520ms */
    private const val MAX_DURATION_MS = 520L

    /** 起点按压停顿时长（毫秒）区间：手指按下后并非立刻移动 */
    private val PRESS_PAUSE_RANGE = 30L..90L

    /** 起点横向抖动范围（屏幕宽度占比） */
    private const val START_JITTER_RATIO = 0.06f

    /** 终点横向抖动范围（屏幕宽度占比） */
    private const val END_JITTER_RATIO = 0.06f

    /** 贝塞尔控制点横向抖动范围（屏幕宽度占比） */
    private const val CONTROL_JITTER_RATIO = 0.04f

    /** 轨迹采样点数量：点越多曲线越平滑，但单点步进越小 */
    private const val SAMPLE_COUNT = 48

    /**
     * 执行一次拟人化的全屏上滑手势
     *
     * 轨迹：从屏幕下方约 78% 高度处，经一条弧线滑到约 24% 高度处，
     * 行程约 54% 屏高。抖音/红果等短剧 App 靠惯性判定"翻页"，
     * 位移不足会被识别为"拖动"而非"翻页"，因此行程要给足。
     *
     * @param width 屏幕宽度（像素）
     * @param height 屏幕高度（像素）
     */
    fun performSwipeUp(service: AccessibilityService, width: Int, height: Int) {
        val random = Random(System.nanoTime())

        // ---- 起点：屏幕中下部，带随机横向偏移 ----
        val startX = width * 0.5f + (random.nextFloat() * 2f - 1f) * width * START_JITTER_RATIO
        val startY = height * 0.80f

        // ---- 终点：屏幕上部，带随机横向偏移 ----
        val endX = width * 0.5f + (random.nextFloat() * 2f - 1f) * width * END_JITTER_RATIO
        val endY = height * 0.24f

        // 总时长带随机浮动
        val totalDuration = MIN_DURATION_MS +
            random.nextLong(MAX_DURATION_MS - MIN_DURATION_MS + 1)

        // 按下停顿：真人不会一碰就滑，留出极短的"按住"时间
        val pressPause = PRESS_PAUSE_RANGE.random(random)

        // 贝塞尔控制点：把直线拉成弧线，形成自然的抛物弧
        val controlOffset = (endY - startY) * (0.08f + random.nextFloat() * 0.08f)
        val controlX = (startX + endX) / 2f +
            (random.nextFloat() * 2f - 1f) * width * CONTROL_JITTER_RATIO
        val controlY = (startY + endY) / 2f - controlOffset

        // 手腕摆动：一条低频正弦横向漂移，叠加在主轨迹上
        val driftAmplitude = 10f * (0.4f + random.nextFloat())
        val driftPhase = random.nextFloat() * (2 * Math.PI).toFloat()

        // ---- 构建单笔画轨迹：多点采样，起止段密、中段疏（模拟慢起快收） ----
        val path = Path()
        for (i in 0..SAMPLE_COUNT) {
            val t = i / SAMPLE_COUNT.toFloat()
            val x = quadPoint(startX, controlX, endX, t)
            val y = quadPoint(startY, controlY, endY, t)
            // 横向漂移：正弦波，两端衰减避免起终点偏移过大
            val envelope = sin(t * Math.PI).toFloat()
            val drift = driftAmplitude * envelope * sin(driftPhase + t * 2 * Math.PI).toFloat()
            val px = x + drift
            val py = y
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }

        val gestureBuilder = GestureDescription.Builder()
        val stroke = GestureDescription.StrokeDescription(path, pressPause, totalDuration)
        gestureBuilder.addStroke(stroke)

        service.dispatchGesture(
            gestureBuilder.build(),
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    super.onCompleted(gestureDescription)
                    LogCollector.add("上滑手势执行完成（拟人轨迹 ${totalDuration}ms）")
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    super.onCancelled(gestureDescription)
                    LogCollector.add("上滑手势被取消")
                }
            },
            null
        )
    }

    /** 二次贝塞尔曲线在参数 t 处的坐标 */
    private fun quadPoint(p0: Float, p1: Float, p2: Float, t: Float): Float {
        val inv = 1f - t
        return inv * inv * p0 + 2f * inv * t * p1 + t * t * p2
    }
}
