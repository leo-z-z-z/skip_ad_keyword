package com.example.dramaassist

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.view.animation.AnimationSet
import android.view.animation.DecelerateInterpolator
import android.view.animation.ScaleAnimation
import android.view.animation.TranslateAnimation
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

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
    private lateinit var ivAccessibilityIcon: ImageView
    private lateinit var btnOpenAccessibility: Button
    private lateinit var tvAccessibilityEnabled: TextView
    private lateinit var tvAccessibilityHint: TextView
    private lateinit var btnLanguage: TextView
    private lateinit var layoutGuideToggle: View
    private lateinit var layoutGuideContent: View
    private lateinit var tvGuideToggleHint: TextView
    private var guideExpanded = false

    // 多 App 标签栏
    private lateinit var tvNoAppsHint: TextView
    private lateinit var containerAppTabs: FlowLayout
    private lateinit var tvSelectedPackage: TextView
    private lateinit var btnAddTargetApp: ImageButton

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
        // 在 setContentView 之前应用保存的语言设置（含 locale 对应的 theme）
        applySavedLocale()
        // 必须在 super.onCreate() 之前设置 theme，否则不生效
        setTheme(getThemeResForCurrentLocale())
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        updateLanguageButtonText()
        loadInstalledApps()
        setupRuleEditors()
        setupButtons()
        setupTouchToClearFocus()
        setupEdgeToEdgeInsets()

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

        // 静默检查应用更新（GitHub Releases）
        checkAppUpdateSilent()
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
        ivAccessibilityIcon = findViewById(R.id.ivAccessibilityIcon)
        btnOpenAccessibility = findViewById(R.id.btnOpenAccessibility)
        tvAccessibilityEnabled = findViewById(R.id.tvAccessibilityEnabled)
        tvAccessibilityHint = findViewById(R.id.tvAccessibilityHint)
        btnLanguage = findViewById(R.id.btnLanguage)
        layoutGuideToggle = findViewById(R.id.layoutGuideToggle)
        layoutGuideContent = findViewById(R.id.layoutGuideContent)
        tvGuideToggleHint = findViewById(R.id.tvGuideToggleHint)
        tvNoAppsHint = findViewById(R.id.tvNoAppsHint)
        containerAppTabs = findViewById(R.id.containerAppTabs)
        tvSelectedPackage = findViewById(R.id.tvSelectedPackage)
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

        // 目标应用卡片右上角新增按钮
        btnAddTargetApp = findViewById(R.id.btnAddTargetApp)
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
        btnLanguage.setOnClickListener { showLanguageSelector() }
        btnAddTargetApp.setOnClickListener { showAddAppDialog() }
    }

    /**
     * 顶部安全区适配。
     *
     * 应用未声明 fitsSystemWindows，targetSdk 37 下内容默认会画到状态栏/刘海底下，
     * 导致标题紧贴屏幕顶端。这里读取系统栏 inset，把顶部安全区高度加到 contentRoot
     * 的 padding 上，再额外留一点呼吸空间，让标题既不被刘海遮挡、也不贴顶。
     * 底部同样处理，避免内容被导航栏/手势条压住。
     */
    private fun setupEdgeToEdgeInsets() {
        val basePaddingTop = contentRoot.paddingTop
        val basePaddingBottom = contentRoot.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(contentRoot) { view, windowInsets ->
            val bars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(
                top = basePaddingTop + bars.top,
                bottom = basePaddingBottom + bars.bottom
            )
            windowInsets
        }
        ViewCompat.requestApplyInsets(contentRoot)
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

    /** 渲染已管理 App 的标签栏（FlowLayout 芯片流式布局） */
    private fun renderTabs() {
        containerAppTabs.removeAllViews()
        val managed = ConfigManager.getManagedPackages(this)
        tvNoAppsHint.visibility = if (managed.isEmpty()) View.VISIBLE else View.GONE
        containerAppTabs.visibility = if (managed.isEmpty()) View.GONE else View.VISIBLE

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
            // 小叉跟随选中态反色：选中时白叉压在主色底上，未选中时用次级灰，避免深底灰叉看不清
            btnDelete.imageTintList = ColorStateList.valueOf(
                ContextCompat.getColor(
                    this,
                    if (selected) R.color.colorTextOnPrimary else R.color.colorTextSecondary
                )
            )

            // 点击标签：切换到该 App
            tabRoot.setOnClickListener { selectPackage(pkg) }
            // 点击小叉：删除该 App（带确认）
            btnDelete.setOnClickListener { confirmDeleteApp(pkg) }

            containerAppTabs.addView(tabView)
        }

        // 当前选中 App 指示
        if (currentPackage.isNotBlank() && managed.contains(currentPackage)) {
            tvSelectedPackage.text = getString(R.string.selected_package_format, labelForPackage(currentPackage))
            tvSelectedPackage.visibility = View.VISIBLE
        } else {
            tvSelectedPackage.visibility = View.GONE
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

        // 选中标签脉冲高亮：放大 1.08× + 主色描边闪烁 3 次，1.5s
        animateTabPulse()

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

    /**
     * 选中标签轻微弹跳：放大 1.05× → 还原，一次，200ms。
     * 在 selectPackage() 后调用，给用户一个极简的切换反馈。
     */
    private fun animateTabPulse() {
        val managed = ConfigManager.getManagedPackages(this)
        val selectedIndex = managed.indexOf(currentPackage)
        if (selectedIndex < 0 || selectedIndex >= containerAppTabs.childCount) return

        val selectedTab = containerAppTabs.getChildAt(selectedIndex)
        if (selectedTab == null) return

        val pulseAnim = ScaleAnimation(
            1.0f, 1.05f, 1.0f, 1.05f,
            Animation.RELATIVE_TO_SELF, 0.5f,
            Animation.RELATIVE_TO_SELF, 0.5f
        ).apply {
            duration = 200
            repeatCount = 1
            repeatMode = Animation.REVERSE
            interpolator = DecelerateInterpolator()
            fillAfter = false
        }

        selectedTab.startAnimation(pulseAnim)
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
            // FlowLayout 自动换行，无需滚动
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
        // 修复：始终保存配置（关键词、开关状态等），不再因无障碍未开而拒绝写入。
        // 无障碍未开时仅在 applyAccessState() 里把 Switch 视觉置灰、总开关关闭，
        // 但配置必须持久化，否则用户「先配规则、后开无障碍」会导致规则丢失。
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

    /** 补滑相关控件的联动：未勾选「跳过失败再滑」或倒计时场景关闭或无障碍未开时，补滑延时输入框与说明置灰不可编辑 */
    private fun applyRetryDelayState(retryEnabled: Boolean) {
        val accessible = PermissionGuideHelper.isAccessibilityEnabled(this)
        val countdownSceneEnabled = swCountdownEnabled.isChecked
        val trulyEnabled = retryEnabled && countdownSceneEnabled && accessible
        etRetryDelaySeconds.isEnabled = trulyEnabled
        val alpha = if (retryEnabled && countdownSceneEnabled) 1f else 0.45f
        etRetryDelaySeconds.alpha = alpha
        tvRetryDelayLabel.alpha = alpha
        tvRetryDelayUnit.alpha = alpha
        tvRetryHelper.alpha = alpha
    }

    /** 场景关闭时，表单区降低透明度并禁用编辑；无障碍未开时整体再加一层守卫 */
    private fun applyEnabledDim(body: View, enabled: Boolean) {
        val accessible = PermissionGuideHelper.isAccessibilityEnabled(this)
        val trulyEnabled = enabled && accessible
        body.isEnabled = trulyEnabled
        body.alpha = if (enabled) 1f else 0.45f
        // 递归禁用内部 EditText/CheckBox/Switch 等可编辑控件
        if (body is ViewGroup) {
            for (i in 0 until body.childCount) {
                val child = body.getChildAt(i)
                if (child is EditText || child is CheckBox || child is SwitchCompat) {
                    child.isEnabled = trulyEnabled
                } else if (child is ViewGroup) {
                    disableEditableChildren(child, trulyEnabled)
                }
            }
        }
    }

    private fun disableEditableChildren(group: ViewGroup, enabled: Boolean) {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child is EditText || child is CheckBox || child is SwitchCompat) {
                child.isEnabled = enabled
            } else if (child is ViewGroup) {
                disableEditableChildren(child, enabled)
            }
        }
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

        // 顶部状态栏：图标 + 文本
        tvAccessibilityStatus.text = getString(
            if (enabled) R.string.accessibility_enabled_status
            else R.string.accessibility_disabled_status
        )
        tvAccessibilityStatus.setTextColor(
            ContextCompat.getColor(this, if (enabled) R.color.colorSuccess else R.color.colorWarningHintText)
        )
        ivAccessibilityIcon.setImageResource(
            if (enabled) R.drawable.ic_check_circle else R.drawable.ic_warning
        )
        ivAccessibilityIcon.setColorFilter(
            ContextCompat.getColor(this, if (enabled) R.color.colorSuccess else R.color.colorWarning)
        )

        // 主按钮 / 已开启态切换
        btnOpenAccessibility.visibility = if (enabled) View.GONE else View.VISIBLE
        tvAccessibilityEnabled.visibility = if (enabled) View.VISIBLE else View.GONE

        // 关键提示：仅未开启时显示
        tvAccessibilityHint.visibility = if (enabled) View.GONE else View.VISIBLE

        // 整页背景 + 警示提示条
        contentRoot.setBackgroundColor(
            ContextCompat.getColor(
                this,
                if (enabled) R.color.colorBackground else R.color.colorWarningPageBg
            )
        )
        tvRulesDisabledHint.visibility = if (enabled) View.GONE else View.VISIBLE

        // 规则区控件可操作性（EditText 等，Switch 单独处理）
        setRulesInteractiveExceptSwitches(enabled)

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

        // 两个规则开关：仅受无障碍授权状态控制
        updateAdSkipSwitchesEnabled()

        // 总开关：无障碍开启且已选中 App 才打开，确保授权前服务绝不动作
        ConfigManager.setMasterEnabled(this, enabled && currentPackage.isNotBlank())
    }

    /** 更新两个规则开关的 enabled 状态（仅受无障碍授权状态控制） */
    private fun updateAdSkipSwitchesEnabled() {
        val switchesEnabled = PermissionGuideHelper.isAccessibilityEnabled(this)
        listOf(swInstantEnabled, swCountdownEnabled).forEach { sw ->
            sw.isEnabled = switchesEnabled
            if (!switchesEnabled) sw.isChecked = false
        }
    }

    /** 无障碍未开时禁用规则区控件（除两个主 Switch），保留内容可见但不可编辑 */
    private fun setRulesInteractiveExceptSwitches(enabled: Boolean) {
        val ruleViews: List<View> = listOf(
            etInstantKeyword,
            etCountdownKeyword, etWaitSeconds, cbCountdownRetry,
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

    /** 显示语言选择弹窗 */
    private fun showLanguageSelector() {
        // 支持的语言列表（与 build.gradle.kts 中 resourceConfigurations 一致，按 locale code 字母序排序）
        val languages = listOf(
            LanguageOption("en", "English"),
            LanguageOption("es", "Español"),
            LanguageOption("in", "Bahasa Indonesia"),
            LanguageOption("ja", "日本語"),
            LanguageOption("ko", "한국어"),
            LanguageOption("pt", "Português"),
            LanguageOption("pt-rBR", "Português (Brasil)"),
            LanguageOption("th", "ไทย"),
            LanguageOption("vi", "Tiếng Việt"),
            LanguageOption("zh", "简体中文"),
            LanguageOption("zh-rTW", "繁體")
        )

        // 透明锚点：位于按钮下方 8dp，让弹窗与按钮之间留出间距，保持美观
        val anchor = View(this).apply { alpha = 0f }
        val decor = window.decorView.findViewById<ViewGroup>(android.R.id.content)
        val btnLoc = IntArray(2).also { btnLanguage.getLocationOnScreen(it) }
        val decorLoc = IntArray(2).also { decor.getLocationOnScreen(it) }
        val lp = FrameLayout.LayoutParams(btnLanguage.width, 1)
        lp.leftMargin = btnLoc[0] - decorLoc[0]
        lp.topMargin = btnLoc[1] - decorLoc[1] + btnLanguage.height + (8 * resources.displayMetrics.density).toInt()
        decor.addView(anchor, lp)

        val popup = PopupMenu(this, anchor)
        popup.setOnDismissListener { decor.removeView(anchor) }
        val menu = popup.menu

        // 当前语言标记
        val currentLang = resources.configuration.locales.get(0).toLanguageTag()
        var currentIndex = -1

        for ((index, lang) in languages.withIndex()) {
            val menuItem = menu.add(0, index, index, lang.displayName)
            // 标记当前语言：统一用 localeTag 做宽松匹配，兼容 toLanguageTag() 返回格式差异
            val matches = when (lang.localeTag) {
                "zh" -> currentLang.startsWith("zh") && !currentLang.contains("-r") && !currentLang.contains("-rTW") && !currentLang.contains("-rHK")
                "zh-rTW" -> currentLang.startsWith("zh") && (currentLang.contains("-rTW") || currentLang.contains("-rHK") || currentLang.contains("-rTW"))
                "en" -> currentLang.startsWith("en") && !currentLang.contains("-")
                "es" -> currentLang.startsWith("es")
                "in" -> currentLang.startsWith("in") || currentLang.startsWith("id")
                "ja" -> currentLang.startsWith("ja")
                "ko" -> currentLang.startsWith("ko")
                "pt" -> currentLang.startsWith("pt") && !currentLang.contains("-BR") && !currentLang.contains("-rBR")
                "pt-rBR" -> currentLang.startsWith("pt") && (currentLang.contains("-BR") || currentLang.contains("-rBR"))
                "th" -> currentLang.startsWith("th")
                "vi" -> currentLang.startsWith("vi")
                else -> lang.localeTag == currentLang
            }
            if (matches) currentIndex = index
        }

        popup.setOnMenuItemClickListener { item ->
            val selected = languages[item.itemId]
            if (selected.localeTag != currentLang) {
                setAppLocale(selected.localeTag)
                recreate()
            }
            true
        }

        popup.show()
    }

    /** 更新语言切换按钮文本：固定显示 "L" */
    private fun updateLanguageButtonText() {
        btnLanguage.text = "L"
    }

    /** 启动时应用保存的语言设置 */
    private fun applySavedLocale() {
        val savedLocale = getSharedPreferences("app_settings", MODE_PRIVATE)
            .getString("app_locale", null)
        if (savedLocale != null) {
            setAppLocale(savedLocale)
        }
    }

    /** 设置应用语言并持久化 */
    private fun setAppLocale(localeTag: String) {
        val locale = if (localeTag.contains("-r")) {
            // 处理 zh-rTW, zh-rHK, pt-rBR 等格式
            val parts = localeTag.split("-r")
            java.util.Locale(parts[0], parts[1])
        } else {
            java.util.Locale(localeTag)
        }

        val config = resources.configuration
        config.setLocale(locale)
        // 关键：把新 locale 真正写入 Resources，否则 recreate() 后仍是旧语言
        resources.updateConfiguration(config, resources.displayMetrics)

        // 持久化到 SharedPreferences
        getSharedPreferences("app_settings", MODE_PRIVATE)
            .edit()
            .putString("app_locale", localeTag)
            .apply()
    }

    /** 根据当前 locale 返回对应的 theme 资源 ID */
    private fun getThemeResForCurrentLocale(): Int {
        val localeTag = getSharedPreferences("app_settings", MODE_PRIVATE)
            .getString("app_locale", "") ?: resources.configuration.locales[0].toLanguageTag()
        return when {
            localeTag.startsWith("zh") && (localeTag.contains("-rTW") || localeTag.contains("-rHK") || localeTag.contains("-rTW")) ->
                R.style.Theme_DramaAssist_ChineseTraditional
            localeTag.startsWith("zh") && !localeTag.contains("-r") ->
                R.style.Theme_DramaAssist_ChineseSimplified
            localeTag.startsWith("th") ->
                R.style.Theme_DramaAssist_Thai
            else ->
                R.style.Theme_DramaAssist
        }
    }

    /** 语言选项数据类 */
    private data class LanguageOption(
        val localeTag: String,
        val displayName: String
    )

    /** 静默检查应用更新 */
    private fun checkAppUpdateSilent() {
        // 延迟 5 秒检查，避免影响启动速度
        findViewById<View>(android.R.id.content).postDelayed({
            AppUpdateChecker.checkSilent(this, "OWNER/REPO") { updateInfo ->
                updateInfo?.let { info ->
                    runOnUiThread {
                        AppUpdateChecker.showUpdateDialog(this, info)
                    }
                }
            }
        }, 5000)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_settings -> { showSettingsDialog(); true }
            R.id.action_privacy -> { showPrivacySettingsDialog(); true }
            R.id.action_about -> { showAboutDialog(); true }
            else -> super.onOptionsItemSelected(item)
        }
    }

    /** 设置弹窗（常规/隐私 两个标签） */
    private fun showSettingsDialog() {
        val tabs = arrayOf(
            getString(R.string.settings_general),
            getString(R.string.settings_privacy)
        )
        val tabViews = tabs.map { title ->
            LayoutInflater.from(this).inflate(R.layout.item_settings_tab, null).apply {
                findViewById<TextView>(R.id.tvTabTitle).text = title
            }
        }

        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_settings, null)
        val tabLayout = dialogView.findViewById<LinearLayout>(R.id.tabLayout)
        val contentContainer = dialogView.findViewById<ViewGroup>(R.id.contentContainer)

        val contentViews = listOf(
            createGeneralSettingsContent(),
            createPrivacySettingsContent(contentContainer)
        )

        tabViews.forEachIndexed { index, tabView ->
            tabLayout.addView(tabView)
            tabView.setOnClickListener {
                tabViews.forEach { it.findViewById<TextView>(R.id.tvTabTitle).setTextColor(ContextCompat.getColor(this, R.color.colorTextSecondary)) }
                tabView.findViewById<TextView>(R.id.tvTabTitle).setTextColor(ContextCompat.getColor(this, R.color.colorPrimary))
                contentContainer.removeAllViews()
                contentContainer.addView(contentViews[index])
            }
        }
        // 默认选中第一个
        if (tabViews.isNotEmpty()) {
            tabViews[0].performClick()
        }

        AlertDialog.Builder(this)
            .setView(dialogView)
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** 常规设置内容 */
    private fun createGeneralSettingsContent(): View {
        return LayoutInflater.from(this).inflate(R.layout.content_general_settings, null).apply {
            // 语言切换
            findViewById<TextView>(R.id.tvLanguage).setOnClickListener { showLanguageSelector() }
            // 版本信息
            val versionName = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "未知" }
            val versionCode = try { packageManager.getPackageInfo(packageName, 0).versionCode } catch (e: Exception) { 0 }
            findViewById<TextView>(R.id.tvVersion).text = getString(R.string.about_version, versionName, versionCode)
        }
    }

    /** 隐私设置内容（仅展示协议文档链接，不涉及广告授权） */
    private fun createPrivacySettingsContent(contentContainer: ViewGroup? = null): View {
        return LayoutInflater.from(this).inflate(R.layout.content_privacy_settings, null).apply {
            findViewById<TextView>(R.id.tvPrivacyPolicy).setOnClickListener {
                openUrl(getString(R.string.url_privacy_policy))
            }
            findViewById<TextView>(R.id.tvUserAgreement).setOnClickListener {
                openUrl(getString(R.string.url_user_agreement))
            }
        }
    }

    /** 隐私设置单独弹窗（菜单直接入口，仅展示协议文档链接） */
    private fun showPrivacySettingsDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_privacy_settings, null)

        view.findViewById<TextView>(R.id.tvPrivacyPolicy).setOnClickListener { openUrl(getString(R.string.url_privacy_policy)) }
        view.findViewById<TextView>(R.id.tvUserAgreement).setOnClickListener { openUrl(getString(R.string.url_user_agreement)) }

        AlertDialog.Builder(this)
            .setTitle(R.string.privacy_settings)
            .setView(view)
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** 关于弹窗 */
    private fun showAboutDialog() {
        val versionName = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "未知" }
        val versionCode = try { packageManager.getPackageInfo(packageName, 0).versionCode } catch (e: Exception) { 0 }

        val view = LayoutInflater.from(this).inflate(R.layout.dialog_about, null)
        view.findViewById<TextView>(R.id.tvVersion).text = getString(R.string.about_version, versionName, versionCode)
        view.findViewById<TextView>(R.id.tvDesc).text = getString(R.string.about_desc)
        view.findViewById<TextView>(R.id.tvGithub).setOnClickListener { openUrl("https://github.com/OWNER/REPO") }
        view.findViewById<TextView>(R.id.tvPrivacyPolicy).setOnClickListener { openUrl(getString(R.string.url_privacy_policy)) }
        view.findViewById<TextView>(R.id.tvUserAgreement).setOnClickListener { openUrl(getString(R.string.url_user_agreement)) }

        AlertDialog.Builder(this)
            .setTitle(R.string.about_title)
            .setView(view)
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** 打开网页链接 */
    private fun openUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { startActivity(intent) } catch (e: Exception) { Toast.makeText(this, "无法打开链接", Toast.LENGTH_SHORT).show() }
    }
}
