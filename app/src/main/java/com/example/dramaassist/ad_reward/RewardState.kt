package com.example.dramaassist.ad_reward

import kotlinx.serialization.Serializable

/**
 * 广告奖励访问状态（Service 拦截判断依据）
 */
@Serializable
sealed class RewardState {

    /** 已解锁，剩余毫秒数 + 当前周期已观看广告数(0/1/2) */
    @Serializable
    data class Unlocked(val remainingMs: Long, val adWatchCount: Int = 0) : RewardState() {
        override fun toString(): String = "UNLOCKED(${formatRemaining(remainingMs)}, watched=$adWatchCount)"
    }

    /** 未解锁，需看广告 */
    @Serializable
    object Locked : RewardState() {
        override fun toString(): String = "LOCKED"
    }

    /** 广告加载/展示中 */
    @Serializable
    object Loading : RewardState() {
        override fun toString(): String = "LOADING"
    }

    /** 临时通行（广告失败降级），剩余毫秒数 */
    @Serializable
    data class TempPass(val remainingMs: Long) : RewardState() {
        override fun toString(): String = "TEMP_PASS(${formatRemaining(remainingMs)})"
    }

    /** 广告 SDK 初始化失败/不可用 */
    @Serializable
    object Unavailable : RewardState() {
        override fun toString(): String = "UNAVAILABLE"
    }

    companion object {
        private fun formatRemaining(ms: Long): String {
            val hours = ms / (1000 * 60 * 60)
            val minutes = (ms % (1000 * 60 * 60)) / (1000 * 60)
            return "${hours}h ${minutes}m"
        }
    }
}

/** Service 访问检查结果枚举 */
enum class AccessResult {
    GRANTED,       // 允许执行（UNLOCKED 或 TEMP_PASS）
    DENIED,        // 拒绝执行（LOCKED）
    SHOW_AD,       // 需弹窗引导看广告（LOCKED 且广告可用）
    TEMP_PASS_GRANTED // 临时通行生效
}