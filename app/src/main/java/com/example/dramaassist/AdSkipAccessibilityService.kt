package com.example.dramaassist

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Point
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 短剧自动辅助无障碍服务（核心模块）
 *
 * 功能说明：
 * 1. 仅在用户选中的目标 App 前台时执行自动化动作，其余应用完全静默
 * 2. 基于窗口节点树文本匹配用户自定义文字，不使用 OCR、不截图、不上传屏幕内容
 * 3. 支持两类固定场景：提示型（命中立即上滑）/ 倒计时型（等待 N 秒后上滑，可选补滑）
 * 4. 每类场景的识别文字支持用 / 分隔多个关键词，命中任意一个即触发
 * 5. 通过 dispatchGesture 原生 API 执行上滑手势，轨迹加入随机浮动模拟真人操作
 * 6. 防误触：切换应用或关闭总开关时，立即取消所有待执行的延时任务
 */
class AdSkipAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var swipeCount = 0

    /** 场景+关键词 -> 最近触发时间，用于冷却，避免同一广告被反复触发 */
    private val lastTriggerAt = mutableMapOf<String, Long>()

    /** 已接收的目标应用窗口事件计数，仅用于 logcat 调试 */
    private var eventCount = 0

    /** 最近一次记录的前台包名，用于识别 App 切换（开启总开关期间才追踪） */
    private var lastForegroundPackage: String? = null

    /** 诊断日志节流时间戳，避免每个窗口事件都写日志刷屏 */
    private var lastDiagAt = 0L
    private var lastMissDiagAt = 0L

    /** 监听配置变化：总开关关闭时立刻停止自动化，规则/选中项变化时刷新订阅范围 */
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            ConfigManager.KEY_MASTER_SWITCH -> {
                if (!ConfigManager.isMasterEnabled(this)) cancelPendingActions()
                NotificationHelper.show(this, ConfigManager.isMasterEnabled(this))
            }
            ConfigManager.KEY_TARGET_PACKAGES,
            ConfigManager.KEY_SELECTED_PACKAGE,
            ConfigManager.KEY_RULES_REVISION -> applyServiceInfo()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val masterEnabled = ConfigManager.isMasterEnabled(this)
        val targetPackages = ConfigManager.getConfiguredPackages(this)
        LogCollector.add("🔧 无障碍服务已连接 | masterSwitch=$masterEnabled | 受管包名=$targetPackages")
        NotificationHelper.init(this)
        NotificationHelper.show(this, masterEnabled)
        applyServiceInfo()
        ConfigManager.registerListener(this, prefsListener)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 检查总开关
        if (!ConfigManager.isMasterEnabled(this)) return

        val packageName = event?.packageName?.toString() ?: return

        // 前台 App 切换追踪：放在受管过滤之前，任意 App 进入前台都会记一条，
        // 用户切到 deepseek 等非受管 App 时日志也能即时反映「当前在哪个 App」。
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            packageName != lastForegroundPackage) {
            onForegroundAppChanged(packageName)
        }

        // 仅在前台为目标 App 时执行自动化，其余应用完全静默
        if (!ConfigManager.isTargetPackage(this, packageName)) return

        eventCount++
        if (eventCount % 20 == 1) {
            Log.d(TAG, "收到目标应用窗口事件，累计 $eventCount 次")
        }

        val root = rootInActiveWindow
        // 防止窗口切换竞态导致的误触发：若当前活动窗口是本工具自己（界面上有用户配置的
        // 关键词文字），绝不拿它去匹配，否则会把本软件输入框里的词误当成目标 App 触发。
        // 只排除本工具自身，不要求 root 必须等于目标包名——视频页常有多个窗口，
        // root 包名可能短暂不是目标 App，过度严格会挡掉正常触发。
        if (root != null && root.packageName?.toString() == this@AdSkipAccessibilityService.packageName) return
        val texts = if (root != null) collectNodeTexts(root) else mutableListOf()

        val now = System.currentTimeMillis()
        // 应用名在命中时取一次，随动作一路传递，保证延时后的日志归属也不错位
        val appLabel = AppLabelHelper.getLabel(this, packageName)

        // 诊断（节流 3s）：让用户复制日志时能看到「是否读到文字、读到哪些文字」
        // 这是不上滑排查的关键——若这里为空或不含目标词，说明节点树读不到，而非手势问题
        if (now - lastDiagAt >= DIAG_INTERVAL_MS) {
            lastDiagAt = now
            val sample = texts.take(12).joinToString(" ｜ ") { it.take(24) }
            LogCollector.add(
                "${appTag(appLabel)}诊断·窗口文字 ${texts.size} 条：${
                    sample.ifEmpty { "（未读到任何文字）" }
                }"
            )
            Log.d(TAG, "诊断 pkg=$packageName texts=$texts")
        }

        if (texts.isEmpty()) return

        // 依次检查两类固定场景：提示型、倒计时型
        val scenes = listOf(SceneType.INSTANT, SceneType.COUNTDOWN)
        for (sceneType in scenes) {
            val scene = ConfigManager.getScene(this, packageName, sceneType)
            if (!scene.enabled) continue

            val keywords = scene.keywords()
            if (keywords.isEmpty()) continue

            // 支持 / 分隔的多个关键词，命中任意一个即触发
            val hit = keywords.firstOrNull { kw ->
                texts.any { it.contains(kw, ignoreCase = true) }
            }
            if (hit == null) {
                // 诊断：场景已启用但没匹配到，列出配置的关键词便于核对
                if (now - lastMissDiagAt >= DIAG_INTERVAL_MS) {
                    lastMissDiagAt = now
                    LogCollector.add(
                        "${appTag(appLabel)}诊断·${sceneName(sceneType)}未命中，关键词=[${
                            keywords.joinToString(" / ")
                        }]"
                    )
                }
                continue
            }

            // 冷却：包名 + 场景 + 关键词，避免多 App 配相同关键词时共享冷却
            val coolKey = "$packageName|$sceneType|$hit"
            val last = lastTriggerAt[coolKey] ?: 0L
            if (now - last < TRIGGER_COOLDOWN_MS) {
                LogCollector.add("${appTag(appLabel)}冷却中，跳过 ${sceneName(sceneType)}「$hit」 (${now - last}ms < ${TRIGGER_COOLDOWN_MS}ms)")
                continue
            }
            lastTriggerAt[coolKey] = now

            LogCollector.add("${appTag(appLabel)}✅ 命中${sceneName(sceneType)}「$hit」，准备执行")
            LogCollector.add("${appTag(appLabel)}  场景配置: enabled=${scene.enabled}, waitSeconds=${scene.waitSeconds}, retryEnabled=${scene.retryEnabled}, retryDelaySeconds=${scene.retryDelaySeconds}")
            when (sceneType) {
                SceneType.COUNTDOWN -> scheduleSwipe(
                    firstDelayMs = (scene.waitSeconds * 1000).toLong().coerceAtLeast(0L),
                    retry = scene.retryEnabled,
                    retryDelayMs = (scene.retryDelaySeconds * 1000).toLong().coerceAtLeast(0L),
                    sceneLabel = sceneName(sceneType),
                    appLabel = appLabel,
                    checkKeywords = collectSceneKeywords(packageName),
                    scheduledPackage = packageName
                )
                else -> scheduleSwipe(
                    firstDelayMs = 0L,
                    retry = false,
                    retryDelayMs = 0L,
                    sceneLabel = sceneName(sceneType),
                    appLabel = appLabel,
                    scheduledPackage = packageName
                )
            }
            break // 一条命中即执行，避免多场景冲突
        }
    }

    /** 递归收集节点及其子节点的所有可见文本 */
    private fun collectNodeTexts(node: AccessibilityNodeInfo): MutableList<String> {
        val list = mutableListOf<String>()
        collectNodeText(node, list)
        return list
    }

    private fun collectNodeText(node: AccessibilityNodeInfo?, list: MutableList<String>) {
        if (node == null) return
        // 部分 App 的提示文字常放在 contentDescription 而非 text，两者都要收集，
        // 否则界面明明显示「上滑继续观看短视频」却永远匹配不到。
        val text = node.text?.toString()
        if (!text.isNullOrBlank()) list.add(text)
        val desc = node.contentDescription?.toString()
        if (!desc.isNullOrBlank()) list.add(desc)
        for (i in 0 until node.childCount) {
            collectNodeText(node.getChild(i), list)
        }
    }

    /**
     * 调度上滑动作
     * @param firstDelayMs 命中后等待多少毫秒执行首次上滑（提示型为 0 立即执行）
     * @param retry 是否开启补滑（仅倒计时型可用）
     * @param retryDelayMs 首滑之后过多少毫秒检查一次「广告是否还在」，还在才补滑
     * @param appLabel 当前目标 App 的显示名，仅用于给日志标注归属
     * @param checkKeywords 判断广告是否仍在页面上的关键词集合，为空则不做检查
     * @param scheduledPackage 触发本次调度的包名，补滑前用它核对用户是否已切走
     */
    private fun scheduleSwipe(
        firstDelayMs: Long,
        retry: Boolean,
        retryDelayMs: Long,
        sceneLabel: String,
        appLabel: String,
        checkKeywords: List<String> = emptyList(),
        scheduledPackage: String = ""
    ) {
        cancelPendingActions()

        handler.postDelayed({
            if (!ConfigManager.isMasterEnabled(this@AdSkipAccessibilityService)) return@postDelayed
            performSwipe(appLabel)
        }, firstDelayMs)

        if (retry) {
            val secondDelayMs = firstDelayMs + retryDelayMs
            handler.postDelayed({
                if (!ConfigManager.isMasterEnabled(this@AdSkipAccessibilityService)) return@postDelayed

                // 防跨 App 误补滑：用户已切到别的 App 就不再补
                val foreground = lastForegroundPackage
                if (foreground != null && scheduledPackage.isNotBlank() && foreground != scheduledPackage) {
                    LogCollector.add("${appTag(appLabel)}已切到其他 App，取消补滑")
                    return@postDelayed
                }
                // 用户回到本工具界面时也不能补滑（界面里有用户输入的关键词，会误判）
                val root = rootInActiveWindow
                if (root != null &&
                    root.packageName?.toString() == this@AdSkipAccessibilityService.packageName
                ) {
                    LogCollector.add("${appTag(appLabel)}已回到工具界面，取消补滑")
                    return@postDelayed
                }

                // 关键判断：广告还在页面上才补滑，说明首滑没成功；广告已消失则跳过，避免多滑一次
                if (isAdStillVisible(root, checkKeywords)) {
                    LogCollector.add("${appTag(appLabel)}广告仍在页面上，执行补滑")
                    performSwipe(appLabel)
                } else {
                    LogCollector.add("${appTag(appLabel)}广告已消失，无需补滑")
                }
            }, secondDelayMs)
            LogCollector.add(
                "${appTag(appLabel)}已安排$sceneLabel：首滑 ${firstDelayMs}ms，" +
                    "补滑 ${secondDelayMs}ms（+${retryDelayMs}ms 检查是否仍在广告）"
            )
        } else {
            LogCollector.add("${appTag(appLabel)}已安排$sceneLabel：延时 ${firstDelayMs}ms 上滑")
        }
    }

    /**
     * 判断当前窗口里是否还残留广告关键词，用于判断首滑是否真的跳过了广告。
     *
     * 读不到窗口或读不到任何文字时按「广告仍在」处理（保守补滑），
     * 因为宁可多滑一次，也不能让广告卡住不跳过。
     */
    private fun isAdStillVisible(root: AccessibilityNodeInfo?, keywords: List<String>): Boolean {
        if (keywords.isEmpty()) return false
        if (root == null) return true
        val texts = collectNodeTexts(root)
        if (texts.isEmpty()) return true
        return keywords.any { kw ->
            texts.any { it.contains(kw, ignoreCase = true) }
        }
    }

    /**
     * 汇总该 App 两类场景配置的全部关键词，作为「是否还在广告页」的判定依据。
     * 两类都取：广告页可能还停在倒计时文字，也可能已变成「上滑继续观看」这类提示文字。
     */
    private fun collectSceneKeywords(packageName: String): List<String> {
        val result = mutableListOf<String>()
        for (type in listOf(SceneType.INSTANT, SceneType.COUNTDOWN)) {
            val scene = ConfigManager.getScene(this, packageName, type)
            result.addAll(scene.keywords())
        }
        return result.distinct()
    }

    /** 执行上滑手势，并在等待页面稳定后尝试点击「跳过」按钮 */
    private fun performSwipe(appLabel: String) {
        if (!ConfigManager.isMasterEnabled(this)) {
            LogCollector.add("${appTag(appLabel)}performSwipe: 总开关已关闭，取消执行")
            return
        }

        // 必须用物理屏幕分辨率：display.getSize() 在全面屏上返回的是应用窗口尺寸
        // （不含导航栏/刘海区域），会导致滑动坐标整体偏移、手势落空。
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val point = Point()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealSize(point)
        LogCollector.add("${appTag(appLabel)}屏幕分辨率: ${point.x}x${point.y}，准备分发上滑手势")

        GestureHelper.performSwipeUp(this, point.x, point.y)
        swipeCount++
        LogCollector.add("${appTag(appLabel)}👉 执行第 $swipeCount 次上滑手势 (dispatchGesture 已分发)")

        // 上滑后等待页面渲染稳定，再尝试点击「跳过」
        val waitMs = (ConfigManager.getWaitTimeSeconds(this) * 1000).toLong().coerceAtLeast(200L)
        LogCollector.add("${appTag(appLabel)}上滑后等待 ${waitMs}ms 尝试点击「跳过」")
        handler.postDelayed({
            if (!ConfigManager.isMasterEnabled(this@AdSkipAccessibilityService)) {
                LogCollector.add("${appTag(appLabel)}点击跳过: 总开关已关闭，取消")
                return@postDelayed
            }
            val currentRoot = rootInActiveWindow
            if (currentRoot == null) {
                LogCollector.add("${appTag(appLabel)}点击跳过: 无法获取当前窗口根节点")
                return@postDelayed
            }
            clickByKeyword(SKIP_KEYWORD, currentRoot, appLabel)
        }, waitMs)
    }

    /** 在节点树中查找文本包含关键词的可点击节点并执行点击（节点不可点击时向上找父节点） */
    private fun clickByKeyword(keyword: String, root: AccessibilityNodeInfo?, appLabel: String) {
        if (root == null || !ConfigManager.isMasterEnabled(this)) {
            LogCollector.add("${appTag(appLabel)}clickByKeyword: 前置条件不满足 root=$root masterEnabled=${ConfigManager.isMasterEnabled(this)}")
            return
        }

        val target = findClickableNode(root, keyword, appLabel)
        if (target == null) {
            LogCollector.add("${appTag(appLabel)}❌ 未找到可点击的「$keyword」节点 (向上查找 5 层父节点均不可点击)")
            return
        }
        val bounds = android.graphics.Rect()
        target.getBoundsInScreen(bounds)
        val targetDesc = "id=${target.viewIdResourceName} text=${target.text} desc=${target.contentDescription} clickable=${target.isClickable} bounds=$bounds"
        LogCollector.add("${appTag(appLabel)}🎯 找到目标节点: $targetDesc")
        if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            LogCollector.add("${appTag(appLabel)}✅ 已点击「$keyword」")
        } else {
            LogCollector.add("${appTag(appLabel)}❌ 「$keyword」节点点击失败 (performAction 返回 false)")
        }
    }

    private fun findClickableNode(root: AccessibilityNodeInfo, keyword: String, appLabel: String): AccessibilityNodeInfo? {
        val matched = findNodeByTextContains(root, keyword)
        if (matched == null) {
            LogCollector.add("${appTag(appLabel)}findClickableNode: 节点树中未找到包含「$keyword」的节点")
            return null
        }
        var node: AccessibilityNodeInfo? = matched
        var depth = 0
        while (node != null && depth < 5) {
            if (node.isClickable) {
                LogCollector.add("${appTag(appLabel)}findClickableNode: 第 $depth 层父节点可点击，返回")
                return node
            }
            LogCollector.add("${appTag(appLabel)}findClickableNode: 第 $depth 层父节点不可点击 clickable=${node.isClickable}，继续向上")
            node = node.parent
            depth++
        }
        LogCollector.add("${appTag(appLabel)}findClickableNode: 向上 5 层均无可点击节点")
        return null
    }

    private fun findNodeByTextContains(node: AccessibilityNodeInfo?, target: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val text = node.text?.toString()
        if (!text.isNullOrEmpty() && text.contains(target, ignoreCase = true)) return node
        for (i in 0 until node.childCount) {
            val result = findNodeByTextContains(node.getChild(i), target)
            if (result != null) return result
        }
        return null
    }

    /** 刷新事件订阅范围：监听全部应用，自动化动作仍只对受管 App 生效 */
    private fun applyServiceInfo() {
        val packages = ConfigManager.getConfiguredPackages(this@AdSkipAccessibilityService).toMutableSet()
        val selected = ConfigManager.getSelectedPackage(this@AdSkipAccessibilityService)
        if (selected.isNotBlank()) packages.add(selected)

        val info = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            notificationTimeout = 100
            flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            // 监听全部应用（packageNames=null）：才能捕获用户切到任意 App 的前台事件，
            // 让日志实时反映当前在哪个 App。非受管 App 只记切换日志，绝不执行手势。
            packageNames = null
        }
        setServiceInfo(info)
        LogCollector.add("已更新监听范围：全部应用（监测 ${packages.size} 个受管 App）")
    }

    private fun cancelPendingActions() {
        handler.removeCallbacksAndMessages(null)
    }

    private fun sceneName(sceneType: String): String =
        if (sceneType == SceneType.COUNTDOWN) "倒计时场景" else "提示场景"

    /**
     * 前台 App 发生变化：
     * 1. 写一条带分隔线的日志，明确当前在哪个 App（受管/静默都记）
     * 2. 取消上一 App 排队的延时手势，避免 A 的补滑落到 B 上（防误触）
     */
    private fun onForegroundAppChanged(packageName: String) {
        lastForegroundPackage = packageName
        val label = AppLabelHelper.getLabel(this, packageName)
        if (ConfigManager.isTargetPackage(this, packageName)) {
            LogCollector.addSection("前台：$label（监测中）")
        } else {
            LogCollector.addSection("前台：$label（未管理 · 静默）")
            // 离开受管 App：清掉残留的延时上滑/补滑，防止动作跨 App 误执行
            cancelPendingActions()
        }
    }

    /** 日志的 App 归属前缀，切换 App 后多条日志也能一眼分清 */
    private fun appTag(appLabel: String): String =
        if (appLabel.isBlank()) "" else "[$appLabel] "

    override fun onInterrupt() {
        LogCollector.add("无障碍服务被系统中断")
        cancelPendingActions()
        swipeCount = 0
        NotificationHelper.cancel(this)
    }

    override fun onDestroy() {
        LogCollector.add("无障碍服务已销毁")
        ConfigManager.unregisterListener(this, prefsListener)
        cancelPendingActions()
        NotificationHelper.cancel(this)
        super.onDestroy()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        LogCollector.add("无障碍服务解绑")
        ConfigManager.unregisterListener(this, prefsListener)
        cancelPendingActions()
        swipeCount = 0
        NotificationHelper.cancel(this)
        return super.onUnbind(intent)
    }

    companion object {
        private const val TAG = "DramaAssist"

        /** 同一关键词的触发冷却时间，避免广告页频繁刷新导致重复操作 */
        private const val TRIGGER_COOLDOWN_MS = 8000L

        /** 上滑后自动尝试点击的跳过按钮关键词 */
        private const val SKIP_KEYWORD = "跳过"

        /** 节点文字诊断日志的最小间隔（毫秒） */
        private const val DIAG_INTERVAL_MS = 3000L
    }
}
