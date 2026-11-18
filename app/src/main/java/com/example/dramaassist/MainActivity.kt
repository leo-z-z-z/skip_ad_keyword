package com.example.dramaassist

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.animation.AlphaAnimation
import android.view.animation.AnimationSet
import android.view.animation.DecelerateInterpolator
import android.view.animation.TranslateAnimation
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat

/**
 * 工具主界面（以「管理多个 App → 为每个 App 配两类广告场景」为中心）
 *
 * 核心流程：
 *   1. 无障碍授权状态与跳转入口
 *   2. 横向标签栏展示用户添加的 App，点击标签切换 / 点击小叉删除
 *   3. 右下角悬浮 + 按钮从已安装 App 中新增一个进行管理
 *   4. 为每个 App 配置两类固定场景：提示型（立即上滑）/ 倒计时型（等待 N 秒 + 补滑）
 *      每类场景的识别文字支持用 / 分隔多个关键词
 *
 * 选中 App 即视为启用该 App 的自动化，无需额外总开关。
 */
class MainActivity : AppCompatActivity() {

    // 整页根容器（用于无障碍状态背景切换）
    private lateinit var contentRoot: View

    // 顶部：无障碍授权
    private lateinit var tvAccessibilityStatus: TextView
    private lateinit var btnOpenAccessibility: Button
    private lateinit var btnCopyLogsIcon: ImageButton
    private lateinit var layoutGuideToggle: View
    private lateinit var layoutGuideContent: View
    private lateinit var tvGuideToggleHint: TextView
    private var guideExpanded = false

    // 多 App 标签栏
    private lateinit var tvNoAppsHint: TextView
    private lateinit var tabsScroll: HorizontalScrollView
    private lateinit var containerAppTabs: LinearLayout
    private lateinit var tvSelectedPackage: TextView
    private lateinit var fabAddApp: ImageButton

    // 规则区
    private lateinit var cardRules: View
    private lateinit var tvRulesDisabledHint: TextView
    private lateinit var tvNoAppHint: TextView
    private lateinit var cardInstant: View
    private lateinit var swInstantEnabled: SwitchCompat
    private lateinit var layoutInstantBody: View
    private lateinit var etInstantKeyword: EditText
    private lateinit var cardCountdown: View
    private lateinit var swCountdownEnabled: SwitchCompat
    private lateinit var layoutCountdownBody: View
    private lateinit var etCountdownKeyword: EditText
    private lateinit var etWaitSeconds: EditText
    private lateinit var cbCountdownRetry: CheckBox
    private lateinit var etRetryDelaySeconds: EditText
    private lateinit var tvRetryDelayLabel: TextView
    private lateinit var tvRetryDelayUnit: TextView
    private lateinit var tvRetryHelper: TextView

    /** 已安装 App 列表（供新增弹窗使用） */
    private val installedApps = mutableListOf<AppItem>()
    private var currentPackage = ""

    /** 抑制控件监听，避免程序化填充时误触发保存 */
    private var suppressSceneWatchers = false

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) LogCollector.add("用户未授予通知权限，状态栏常驻通知不可用")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        loadInstalledApps()
        setupRuleEditors()
        setupButtons()
        setupTouchToClearFocus()

        // 恢复上次选中的 App（若仍在管理列表中）
        val saved = ConfigManager.getSelectedPackage(this)
        val managed = ConfigManager.getManagedPackages(this)
        if (saved.isNotBlank() && managed.contains(saved)) {
            selectPackage(saved)
        } else if (managed.isNotEmpty()) {
            selectPackage(managed.first())
        }

        renderTabs()
        updateRuleVisibility()
        applyAccessState()
        requestNotificationPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        // 从系统设置返回时，无障碍状态可能已变化，统一刷新状态联动
        applyAccessState()
    }

    override fun onPause() {
        super.onPause()
        // 兜底：输入框仍持有焦点时页面退出（如直接切到短剧 App），也保存一次
        saveScenesForCurrentPackage()
    }

    private fun bindViews() {
        contentRoot = findViewById(R.id.contentRoot)
        tvAccessibilityStatus = findViewById(R.id.tvAccessibilityStatus)
        btnOpenAccessibility = findViewById(R.id.btnOpenAccessibility)
        btnCopyLogsIcon = findViewById(R.id.btnCopyLogsIcon)
        layoutGuideToggle = findViewById(R.id.layoutGuideToggle)
        layoutGuideContent = findViewById(R.id.layoutGuideContent)
        tvGuideToggleHint = findViewById(R.id.tvGuideToggleHint)
        tvNoAppsHint = findViewById(R.id.tvNoAppsHint)
        tabsScroll = findViewById(R.id.tabsScroll)
        containerAppTabs = findViewById(R.id.containerAppTabs)
        tvSelectedPackage = findViewById(R.id.tvSelectedPackage)
        fabAddApp = findViewById(R.id.fabAddApp)
        cardRules = findViewById(R.id.cardRules)
        tvRulesDisabledHint = findViewById(R.id.tvRulesDisabledHint)
        tvNoAppHint = findViewById(R.id.tvNoAppHint)
        cardInstant = findViewById(R.id.cardInstant)
        swInstantEnabled = findViewById(R.id.swInstantEnabled)
        layoutInstantBody = findViewById(R.id.layoutInstantBody)
        etInstantKeyword = findViewById(R.id.etInstantKeyword)
        cardCountdown = findViewById(R.id.cardCountdown)
        swCountdownEnabled = findViewById(R.id.swCountdownEnabled)
        layoutCountdownBody = findViewById(R.id.layoutCountdownBody)
        etCountdownKeyword = findViewById(R.id.etCountdownKeyword)
        etWaitSeconds = findViewById(R.id.etWaitSeconds)
        cbCountdownRetry = findViewById(R.id.cbCountdownRetry)
        etRetryDelaySeconds = findViewById(R.id.etRetryDelaySeconds)
        tvRetryDelayLabel = findViewById(R.id.tvRetryDelayLabel)
        tvRetryDelayUnit = findViewById(R.id.tvRetryDelayUnit)
        tvRetryHelper = findViewById(R.id.tvRetryHelper)
    }

    data class AppItem(val label: String, val packageName: String) {
        override fun toString(): String = label
    }

    /** 加载手机上已安装、且带启动入口的 App（供新增弹窗） */
    private fun loadInstalledApps() {
        installedApps.clear()
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(mainIntent, 0)
        val seen = mutableSetOf<String>()
        for (ri in resolved) {
            val pkg = ri.activityInfo.packageName
            if (pkg == packageName) continue // 排除本工具自身
            if (!seen.add(pkg)) continue
            // 用真正的应用名，而不是启动 Activity 的标签，避免显示成奇怪名字或退化成包名
            installedApps.add(AppItem(AppLabelHelper.getLabel(this, pkg), pkg))
        }
        installedApps.sortBy { it.label.lowercase() }
    }

    private fun labelForPackage(pkg: String): String =
        AppLabelHelper.getLabel(this, pkg)

    // ==================== 标签栏：渲染 / 切换 / 删除 ====================

    private fun setupButtons() {
        btnCopyLogsIcon.setOnClickListener {
            LogCollector.copyToClipboard(this)
            Toast.makeText(this, R.string.log_copied, Toast.LENGTH_SHORT).show()
        }
        btnOpenAccessibility.setOnClickListener {
            PermissionGuideHelper.openAccessibilitySettings(this)
        }
        tvRulesDisabledHint.setOnClickListener {
            PermissionGuideHelper.openAccessibilitySettings(this)
        }
        layoutGuideToggle.setOnClickListener {
            guideExpanded = !guideExpanded
            layoutGuideContent.visibility = if (guideExpanded) View.VISIBLE else View.GONE
            tvGuideToggleHint.text = getString(
                if (guideExpanded) R.string.guide_collapse else R.string.guide_expand
            )
        }
        fabAddApp.setOnClickListener { showAddAppDialog() }
    }

    /** 点击输入框以外的空白区域时，清除输入框焦点，触发失焦保存 */
    private fun setupTouchToClearFocus() {
        val scrollRoot = findViewById<ScrollView>(R.id.scrollRoot)
        scrollRoot.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN) {
                val focused = currentFocus
                if (focused is EditText && !isPointInsideView(focused, event.rawX, event.rawY)) {
                    focused.clearFocus()
                }
            }
            // 返回 false 不拦截事件，保证 ScrollView 正常滚动
            false
        }
    }

    /** 判断触点是否落在指定 View 的区域内 */
    private fun isPointInsideView(view: View, x: Float, y: Float): Boolean {
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        return x >= loc[0] && x <= loc[0] + view.width &&
                y >= loc[1] && y <= loc[1] + view.height
    }

    /** 渲染已管理 App 的标签栏 */
    private fun renderTabs() {
        containerAppTabs.removeAllViews()
        val managed = ConfigManager.getManagedPackages(this)
        tvNoAppsHint.visibility = if (managed.isEmpty()) View.VISIBLE else View.GONE
        tabsScroll.visibility = if (managed.isEmpty()) View.GONE else View.VISIBLE

        for (pkg in managed) {
            val tabView = LayoutInflater.from(this).inflate(R.layout.item_app_tab, containerAppTabs, false)
            val tabRoot = tabView.findViewById<View>(R.id.tabRoot)
            val tvTabName = tabView.findViewById<TextView>(R.id.tvTabName)
            val btnDelete = tabView.findViewById<ImageButton>(R.id.btnTabDelete)

            val selected = pkg == currentPackage
            tvTabName.text = labelForPackage(pkg)
            tabRoot.setBackgroundResource(
                if (selected) R.drawable.bg_tab_selected else R.drawable.bg_tab_normal
            )
            tvTabName.setTextColor(
                ContextCompat.getColor(this, if (selected) R.color.colorTextOnPrimary else R.color.colorTextPrimary)
            )

            // 点击标签：切换到该 App
            tabRoot.setOnClickListener { selectPackage(pkg) }
            // 点击小叉：删除该 App（带确认）
            btnDelete.setOnClickListener { confirmDeleteApp(pkg) }

            containerAppTabs.addView(tabView)
        }
    }

    /** 选中一个 App：更新状态、加载其场景、重绘标签 */
    private fun selectPackage(pkg: String) {
        val previousPackage = currentPackage
        // 切换前先落盘当前 App 的输入框内容，防止焦点还在框里时漏保存
        if (previousPackage.isNotBlank() && previousPackage != pkg) {
            saveScenesForCurrentPackage()
        }
        currentPackage = pkg
        ConfigManager.setSelectedPackage(this, pkg)
        // 用应用名而非包名显示，切换时一眼可见
        tvSelectedPackage.text = getString(R.string.selected_package_format, labelForPackage(pkg))
        loadScenesForCurrentPackage()

        // 切换日志：分隔段标明「当前配置」，再由旧到新指向，多个 App 的记录不再混成一团
        val currentLabel = labelForPackage(pkg)
        LogCollector.addSection("当前配置：$currentLabel")
        if (previousPackage.isBlank()) {
            LogCollector.add("初始选择 App：$currentLabel ($pkg)")
        } else if (previousPackage != pkg) {
            LogCollector.add("切换 App：${labelForPackage(previousPackage)} → $currentLabel ($pkg)")
        }
        renderTabs()
        updateRuleVisibility()
        applyAccessState()

        // 切换 App 时给规则区播放进场动画，让「规则随 App 切换」有一眼可见的反馈。
        // 首次进入（previousPackage 为空）也播一次，观感统一。
        if (previousPackage != pkg) {
            val managed = ConfigManager.getManagedPackages(this)
            val oldIndex = managed.indexOf(previousPackage)
            val newIndex = managed.indexOf(pkg)
            // 新标签在旧标签右侧 → 从右侧滑入；否则从左侧滑入；首次进入默认从右侧
            val slideFromRight = newIndex >= oldIndex
            animateRulesSwitch(slideFromRight)
        }
    }

    /**
     * 规则区进场动画：透明度 0→1 + 水平轻微位移（24dp），280ms 减速插值。
     * 两张场景卡错峰 60ms，形成层次感。纯系统补间动画，无额外依赖。
     */
    private fun animateRulesSwitch(fromRight: Boolean) {
        if (currentPackage.isBlank()) return
        // 固定 24dp 位移，与卡片宽度无关
        val distancePx = 24f * resources.displayMetrics.density
        val fromX = if (fromRight) distancePx else -distancePx
        val cards = listOf(cardInstant, cardCountdown)
        cards.forEachIndexed { index, card ->
            card.clearAnimation()
            val stagger = (index * 60).toLong()
            val alpha = AlphaAnimation(0f, 1f).apply { startOffset = stagger }
            val translate = TranslateAnimation(fromX, 0f, 0f, 0f).apply { startOffset = stagger }
            val anim = AnimationSet(true).apply {
                interpolator = DecelerateInterpolator()
                duration = 280
                addAnimation(alpha)
                // 绝对像素位移：从 fromX 滑到 0，垂直方向不动
                addAnimation(translate)
            }
            card.startAnimation(anim)
        }
    }

    /** 删除 App 确认弹窗 */
    private fun confirmDeleteApp(pkg: String) {
        val appLabel = labelForPackage(pkg)
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_app)
            .setMessage(getString(R.string.delete_app_message, appLabel))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                ConfigManager.removeManagedPackage(this, pkg)
                LogCollector.add("已删除 App 及其规则：$appLabel ($pkg)")
                Toast.makeText(this, R.string.app_deleted, Toast.LENGTH_SHORT).show()

                val managed = ConfigManager.getManagedPackages(this)
                if (managed.isEmpty()) {
                    currentPackage = ""
                    tvSelectedPackage.text = ""
                    ConfigManager.setSelectedPackage(this, "")
                    LogCollector.addSection("当前配置：无")
                } else if (pkg == currentPackage) {
                    // 若删的是当前项，切到第一个
                    selectPackage(managed.first())
                    return@setPositiveButton
                }
                renderTabs()
                updateRuleVisibility()
                applyAccessState()
            }
            .show()
    }

    /** 新增 App 弹窗：顶部搜索框实时过滤，点击列表项添加 */
    private fun showAddAppDialog() {
        val managed = ConfigManager.getManagedPackages(this).toSet()
        val allCandidates = installedApps.filter { it.packageName !in managed }

        if (allCandidates.isEmpty()) {
            Toast.makeText(this, R.string.no_more_apps, Toast.LENGTH_SHORT).show()
            return
        }

        val view = LayoutInflater.from(this).inflate(R.layout.dialog_add_app, null)
        val etSearch = view.findViewById<EditText>(R.id.etSearchApp)
        val lvApps = view.findViewById<ListView>(R.id.lvAppCandidates)
        val tvNoMatch = view.findViewById<TextView>(R.id.tvNoAppMatch)

        val adapter = ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, mutableListOf())
        lvApps.adapter = adapter
        var shownApps: List<AppItem> = allCandidates

        fun applyFilter(query: String) {
            val q = query.trim()
            shownApps = if (q.isEmpty()) {
                allCandidates
            } else {
                allCandidates.filter {
                    it.label.contains(q, ignoreCase = true) ||
                        it.packageName.contains(q, ignoreCase = true)
                }
            }
            adapter.clear()
            adapter.addAll(shownApps.map { it.label })
            adapter.notifyDataSetChanged()
            val empty = shownApps.isEmpty()
            lvApps.visibility = if (empty) View.GONE else View.VISIBLE
            tvNoMatch.visibility = if (empty) View.VISIBLE else View.GONE
        }

        applyFilter("")

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                applyFilter(s?.toString().orEmpty())
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.add_app)
            .setView(view)
            .setNegativeButton(R.string.cancel, null)
            .create()

        lvApps.setOnItemClickListener { _, _, position, _ ->
            val chosen = shownApps[position]
            ConfigManager.addManagedPackage(this, chosen.packageName)
            LogCollector.add("已添加 App：${chosen.label} (${chosen.packageName})")
            Toast.makeText(this, getString(R.string.app_added, chosen.label), Toast.LENGTH_SHORT).show()
            selectPackage(chosen.packageName)
            // 新增后让标签栏滚动到最右（新标签在末尾）
            containerAppTabs.post { tabsScroll.fullScroll(View.FOCUS_RIGHT) }
            dialog.dismiss()
        }

        dialog.show()
        etSearch.requestFocus()
    }

    // ==================== 规则区可见性 ====================

    private fun updateRuleVisibility() {
        val show = currentPackage.isNotBlank()
        tvNoAppHint.visibility = if (show) View.GONE else View.VISIBLE
        cardInstant.visibility = if (show) View.VISIBLE else View.GONE
        cardCountdown.visibility = if (show) View.VISIBLE else View.GONE
    }

    // ==================== 两类场景的加载 / 保存 ====================

    private fun setupRuleEditors() {
        val watcher = object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                if (!suppressSceneWatchers) saveScenesForCurrentPackage()
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        }
        // 等待秒数与补滑延时保持实时保存（数字短，改动即时生效更直观）
        etWaitSeconds.addTextChangedListener(watcher)
        etRetryDelaySeconds.addTextChangedListener(watcher)

        // 两个识别文字输入框：焦点离开时才保存，避免每敲一个字就写一次存储
        val saveOnFocusLost = View.OnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) saveScenesForCurrentPackage()
        }
        etInstantKeyword.onFocusChangeListener = saveOnFocusLost
        etCountdownKeyword.onFocusChangeListener = saveOnFocusLost

        swInstantEnabled.setOnCheckedChangeListener { _, isChecked ->
            applyEnabledDim(layoutInstantBody, isChecked)
            if (!suppressSceneWatchers) saveScenesForCurrentPackage()
        }
        swCountdownEnabled.setOnCheckedChangeListener { _, isChecked ->
            applyEnabledDim(layoutCountdownBody, isChecked)
            if (!suppressSceneWatchers) saveScenesForCurrentPackage()
        }
        cbCountdownRetry.setOnCheckedChangeListener { _, isChecked ->
            applyRetryDelayState(isChecked)
            if (!suppressSceneWatchers) saveScenesForCurrentPackage()
        }
    }

    /** 用当前选中 App 的场景配置填充两张卡片 */
    private fun loadScenesForCurrentPackage() {
        if (currentPackage.isBlank()) return
        suppressSceneWatchers = true

        val instant = ConfigManager.getScene(this, currentPackage, SceneType.INSTANT)
        swInstantEnabled.isChecked = instant.enabled
        etInstantKeyword.setText(instant.keyword)
        applyEnabledDim(layoutInstantBody, instant.enabled)

        val countdown = ConfigManager.getScene(this, currentPackage, SceneType.COUNTDOWN)
        swCountdownEnabled.isChecked = countdown.enabled
        etCountdownKeyword.setText(countdown.keyword)
        etWaitSeconds.setText(
            if (countdown.waitSeconds > 0f) formatSeconds(countdown.waitSeconds) else ""
        )
        cbCountdownRetry.isChecked = countdown.retryEnabled
        etRetryDelaySeconds.setText(
            if (countdown.retryDelaySeconds > 0f) formatSeconds(countdown.retryDelaySeconds) else ""
        )
        applyRetryDelayState(countdown.retryEnabled)
        applyEnabledDim(layoutCountdownBody, countdown.enabled)

        suppressSceneWatchers = false
    }

    /** 把两张卡片的内容保存到当前选中 App */
    private fun saveScenesForCurrentPackage() {
        if (currentPackage.isBlank() || suppressSceneWatchers) return
        // 无障碍未开时 Switch 只是视觉关闭，禁止保存，避免覆盖用户已配好的真实规则
        if (!PermissionGuideHelper.isAccessibilityEnabled(this)) return

        val waitSeconds = etWaitSeconds.text.toString().toFloatOrNull()
            ?.coerceIn(0.1f, 60f) ?: AdScene.DEFAULT_WAIT_SECONDS

        val retryDelaySeconds = etRetryDelaySeconds.text.toString().toFloatOrNull()
            ?.coerceIn(0.1f, 60f) ?: AdScene.DEFAULT_RETRY_DELAY_SECONDS

        ConfigManager.saveScene(
            this, currentPackage, SceneType.INSTANT,
            AdScene(
                keyword = etInstantKeyword.text.toString().trim(),
                enabled = swInstantEnabled.isChecked
            )
        )
        ConfigManager.saveScene(
            this, currentPackage, SceneType.COUNTDOWN,
            AdScene(
                keyword = etCountdownKeyword.text.toString().trim(),
                enabled = swCountdownEnabled.isChecked,
                waitSeconds = waitSeconds,
                retryEnabled = cbCountdownRetry.isChecked,
                retryDelaySeconds = retryDelaySeconds
            )
        )
    }

    /**
     * 补滑相关控件的联动：未勾选「跳过失败再滑」时，补滑延时输入框与说明置灰不可编辑，
     * 让用户一眼看出「不勾就不生效」，避免填了值却不起作用的困惑。
     *
     * 额外加一道无障碍守卫：无障碍未开启时整体规则区是禁用的，
     * 这里不能因为「勾选了补滑」就把输入框重新点亮，否则会与 setRulesInteractive 打架。
     */
    private fun applyRetryDelayState(retryEnabled: Boolean) {
        val accessible = PermissionGuideHelper.isAccessibilityEnabled(this)
        etRetryDelaySeconds.isEnabled = retryEnabled && accessible
        val alpha = if (retryEnabled) 1f else 0.45f
        etRetryDelaySeconds.alpha = alpha
        tvRetryDelayLabel.alpha = alpha
        tvRetryDelayUnit.alpha = alpha
        tvRetryHelper.alpha = alpha
    }

    /** 场景关闭时，表单区降低透明度但仍可编辑 */
    private fun applyEnabledDim(body: View, enabled: Boolean) {
        body.alpha = if (enabled) 1f else 0.45f
    }

    private fun formatSeconds(value: Float): String =
        if (value % 1f == 0f) value.toInt().toString() else value.toString()

    // ==================== 无障碍状态联动 ====================

    /**
     * 无障碍状态统一入口：状态栏、整页背景、规则可操作性、Switch 视觉、总开关。
     * 在 onCreate / onResume / 切换 App / 删除 App 后调用。
     *
     * 关键：无障碍未开时把 Switch 视觉置为关闭，但全程 suppress 监听，绝不写回存储——
     * 用户已配好的规则原样保留，等开启无障碍后自动恢复，不会因禁用而丢失配置。
     */
    private fun applyAccessState() {
        val enabled = PermissionGuideHelper.isAccessibilityEnabled(this)

        // 顶部状态栏
        tvAccessibilityStatus.text = getString(
            if (enabled) R.string.accessibility_enabled_status
            else R.string.accessibility_disabled_status
        )
        tvAccessibilityStatus.setTextColor(
            ContextCompat.getColor(this, if (enabled) R.color.colorSuccess else R.color.colorWarningHintText)
        )
        btnOpenAccessibility.visibility = if (enabled) View.GONE else View.VISIBLE

        // 整页背景 + 警示提示条
        contentRoot.setBackgroundColor(
            ContextCompat.getColor(
                this,
                if (enabled) R.color.colorBackground else R.color.colorWarningPageBg
            )
        )
        tvRulesDisabledHint.visibility = if (enabled) View.GONE else View.VISIBLE

        // 规则区控件可操作性
        setRulesInteractive(enabled)

        // Switch 视觉状态：开启时从存储恢复真实配置；未开启时一律视觉关闭（不写存储）
        suppressSceneWatchers = true
        if (enabled) {
            if (currentPackage.isNotBlank()) loadScenesForCurrentPackage()
        } else if (currentPackage.isNotBlank()) {
            swInstantEnabled.isChecked = false
            swCountdownEnabled.isChecked = false
            applyEnabledDim(layoutInstantBody, false)
            applyEnabledDim(layoutCountdownBody, false)
        }
        suppressSceneWatchers = false

        // 总开关：无障碍开启且已选中 App 才打开，确保授权前服务绝不动作
        ConfigManager.setMasterEnabled(this, enabled && currentPackage.isNotBlank())
    }

    /** 无障碍未开时禁用规则区控件，保留内容可见但不可编辑 */
    private fun setRulesInteractive(enabled: Boolean) {
        val ruleViews: List<View> = listOf(
            swInstantEnabled, etInstantKeyword,
            swCountdownEnabled, etCountdownKeyword, etWaitSeconds, cbCountdownRetry,
            etRetryDelaySeconds
        )
        ruleViews.forEach { it.isEnabled = enabled }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
