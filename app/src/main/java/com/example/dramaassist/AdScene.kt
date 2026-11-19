package com.example.dramaassist

/**
 * 广告场景类型
 *
 * 工具只服务两类广告场景，界面上对应两张固定卡片：
 * - [INSTANT]：提示型广告，出现文字后立即上滑（如「上滑继续观看短剧」）
 * - [COUNTDOWN]：倒计时型广告，出现文字后等待若干秒再上滑，可选补滑（如「s后可继续」）
 */
object SceneType {
    const val INSTANT = "instant"
    const val COUNTDOWN = "countdown"
}

/**
 * 单个广告场景配置（对应界面上的一张卡片）
 *
 * @param keyword 识别文字，多个文字用斜杠 / 分隔，命中任意一个即触发
 * @param enabled 该场景是否启用
 * @param waitSeconds 仅倒计时型使用：命中后等待多少秒再上滑
 * @param retryEnabled 仅倒计时型使用：到点后若仍在广告，再补滑一次
 * @param retryDelaySeconds 仅倒计时型使用：首滑之后过多少秒检查一次，若广告仍在则补滑
 */
data class AdScene(
    val keyword: String = "",
    val enabled: Boolean = true,
    val waitSeconds: Float = 4.5f,
    val retryEnabled: Boolean = true,
    val retryDelaySeconds: Float = DEFAULT_RETRY_DELAY_SECONDS
) {
    /**
     * 把 keyword 拆成多个关键词，去除空白与空项。
     *
     * 现行分隔符是斜杠 /；同时兼容旧的竖线 |，
     * 让升级前保存的存量配置继续可用，不会因分隔符变化而失效。
     */
    fun keywords(): List<String> =
        keyword.split('/', '|')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    companion object {
        /** 提示型默认识别文字 */
        const val DEFAULT_INSTANT_KEYWORD = "上滑继续观看短剧"

        /** 倒计时型默认识别文字 */
        const val DEFAULT_COUNTDOWN_KEYWORD = "s后可继续"

        /** 倒计时型默认等待秒数 */
        const val DEFAULT_WAIT_SECONDS = 4.5f

        /** 倒计时型默认补滑延迟秒数：首滑后 1.5 秒检查一次 */
        const val DEFAULT_RETRY_DELAY_SECONDS = 1.5f

        fun default(type: String): AdScene = when (type) {
            SceneType.COUNTDOWN -> AdScene(
                keyword = DEFAULT_COUNTDOWN_KEYWORD,
                enabled = false,
                waitSeconds = DEFAULT_WAIT_SECONDS,
                retryEnabled = true,
                retryDelaySeconds = DEFAULT_RETRY_DELAY_SECONDS
            )
            else -> AdScene(keyword = DEFAULT_INSTANT_KEYWORD, enabled = false)
        }
    }
}
