package com.example.dramaassist

import android.content.Context
import android.content.SharedPreferences

/**
 * 配置持久化管理器（纯本地，无任何联网行为）
 *
 * 规则按「包名 + 场景」存储：每个 App 有两类固定场景（提示型 / 倒计时型），
 * 每类场景的识别文字支持用 / 分隔多个关键词。
 * 所有参数修改后立即写入 SharedPreferences（私有模式），重启应用不丢失。
 */
object ConfigManager {

    private const val PREFS_NAME = "drama_assist_prefs"

    // 键名
    const val KEY_MASTER_SWITCH = "master_switch"
    private const val KEY_WAIT_TIME = "wait_time"
    const val KEY_TARGET_PACKAGES = "target_packages"

    /** 当前在首页选中的 App 包名 */
    const val KEY_SELECTED_PACKAGE = "selected_package"

    /** 用户主动添加的 App 管理列表（按添加顺序，包名英文逗号分隔） */
    private const val KEY_MANAGED_PACKAGES = "managed_packages"

    /** 规则版本号：规则变更后自增，服务监听它来刷新订阅包名范围 */
    const val KEY_RULES_REVISION = "rules_revision"

    // ===== 新存储格式：scene_<包名>_<场景>_<字段> =====
    private const val SCENE_PREFIX = "scene_"
    private const val F_KEYWORD = "_keyword"
    private const val F_ENABLED = "_enabled"
    private const val F_WAIT = "_wait"
    private const val F_RETRY = "_retry"
    private const val F_RETRY_DELAY = "_retry_delay"
    private const val F_INITIALIZED = "_initialized"

    // ===== 旧存储格式：rules_<包名>_... （仅用于迁移，只读） =====
    private const val LEGACY_PREFIX = "rules_"
    private const val LEGACY_INITIALIZED = "_initialized"
    private const val LEGACY_COUNT = "_count"
    private const val LEGACY_FIELD_PREFIX = "_"
    private const val LEGACY_MIGRATED_FLAG = "legacy_rules_migrated_v2"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    // ==================== 配置变更监听 ====================

    fun registerListener(
        context: Context,
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        getPrefs(context).registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(
        context: Context,
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        getPrefs(context).unregisterOnSharedPreferenceChangeListener(listener)
    }

    // ==================== 总开关 ====================

    fun isMasterEnabled(context: Context): Boolean =
        getPrefs(context).getBoolean(KEY_MASTER_SWITCH, false)

    fun setMasterEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_MASTER_SWITCH, enabled).apply()
    }

    // ==================== 上滑后点击跳过的等待时间（秒，兼容旧逻辑） ====================

    fun getWaitTimeSeconds(context: Context): Float =
        getPrefs(context).getFloat(KEY_WAIT_TIME, 0.8f)

    fun setWaitTimeSeconds(context: Context, seconds: Float) {
        getPrefs(context).edit().putFloat(KEY_WAIT_TIME, seconds).apply()
    }

    // ==================== 当前选中的 App ====================

    fun getSelectedPackage(context: Context): String =
        getPrefs(context).getString(KEY_SELECTED_PACKAGE, "") ?: ""

    fun setSelectedPackage(context: Context, packageName: String) {
        getPrefs(context).edit().putString(KEY_SELECTED_PACKAGE, packageName).apply()
    }

    // ==================== 用户添加的 App 管理列表（有序） ====================

    /**
     * 返回用户主动添加管理的 App 包名列表（按添加顺序）。
     * 兼容旧数据：若管理列表为空，则从历史配置过的包名初始化一份，避免升级后列表空白。
     */
    fun getManagedPackages(context: Context): List<String> {
        val prefs = getPrefs(context)
        val raw = prefs.getString(KEY_MANAGED_PACKAGES, null)
        // 只有 key 从未写过（null）时才做旧版本兼容迁移；
        // 若 key 已存在（哪怕是空串，代表用户主动删空），尊重用户的空列表，
        // 绝不再从残留的 scene_ 配置恢复，否则删到最后一个会被"复活"。
        if (raw == null) {
            val legacy = getConfiguredPackages(context)
            prefs.edit().putString(KEY_MANAGED_PACKAGES, legacy.joinToString(",")).apply()
            return legacy
        }
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    /** 添加一个 App 到管理列表（已存在则不变），并初始化其默认两类场景 */
    fun addManagedPackage(context: Context, packageName: String) {
        if (packageName.isBlank()) return
        val list = getManagedPackages(context).toMutableList()
        if (!list.contains(packageName)) list.add(packageName)
        getPrefs(context).edit().putString(KEY_MANAGED_PACKAGES, list.joinToString(",")).apply()
        // 若该 App 从未保存过场景，写入默认场景，使其立即生效并出现在订阅范围
        if (!isPackageConfigured(context, packageName)) {
            saveScene(context, packageName, SceneType.INSTANT, AdScene.default(SceneType.INSTANT))
            saveScene(context, packageName, SceneType.COUNTDOWN, AdScene.default(SceneType.COUNTDOWN))
        }
        bumpRulesRevision(context)
    }

    /** 从管理列表移除 App，并清除其所有场景配置；若移除的是当前选中项则清空选中并关闭总开关 */
    fun removeManagedPackage(context: Context, packageName: String) {
        val list = getManagedPackages(context).filter { it != packageName }
        val prefs = getPrefs(context)
        val editor = prefs.edit()
        editor.putString(KEY_MANAGED_PACKAGES, list.joinToString(","))

        // 清除该包名下所有 scene_ 前缀的配置键
        val prefix = SCENE_PREFIX + packageName
        val toRemove = prefs.all.keys.filter { it.startsWith(prefix) }
        for (key in toRemove) editor.remove(key)

        // 若删除的是当前选中的 App，清空选中状态并关闭总开关
        if (getSelectedPackage(context) == packageName) {
            editor.putString(KEY_SELECTED_PACKAGE, "")
            editor.putBoolean(KEY_MASTER_SWITCH, false)
        }
        editor.putLong(KEY_RULES_REVISION, System.currentTimeMillis())
        editor.apply()
    }

    /** 某 App 是否已保存过场景配置 */
    private fun isPackageConfigured(context: Context, packageName: String): Boolean =
        getConfiguredPackages(context).contains(packageName)

    // ==================== 目标应用包名（兼容旧调用） ====================

    fun getTargetPackages(context: Context): List<String> = getConfiguredPackages(context)

    fun setTargetPackages(context: Context, packages: List<String>) {
        // 保留以兼容旧调用；新版本目标 App 由场景配置自动决定
        bumpRulesRevision(context)
    }

    fun isTargetPackage(context: Context, packageName: String): Boolean =
        getConfiguredPackages(context).contains(packageName)

    // ==================== 按包名 + 场景存取 ====================

    /** 返回所有「配置过场景」的包名（服务据此订阅事件，仅目标 App 生效） */
    fun getConfiguredPackages(context: Context): List<String> {
        migrateLegacyRulesOnce(context)
        val prefs = getPrefs(context)
        val result = mutableSetOf<String>()
        for ((key, value) in prefs.all) {
            if (key.startsWith(SCENE_PREFIX) && key.endsWith(F_INITIALIZED) && value == true) {
                val rest = key.removePrefix(SCENE_PREFIX).removeSuffix(F_INITIALIZED)
                // 形如 <包名>_<场景>，取最后一个下划线之前的部分为包名
                val cut = rest.lastIndexOf('_')
                if (cut > 0) result.add(rest.substring(0, cut))
            }
        }
        return result.toList()
    }

    /**
     * 获取某 App 某场景的配置。
     * 若从未保存过，返回默认场景（不落盘），界面编辑保存后才持久化。
     */
    fun getScene(context: Context, packageName: String, sceneType: String): AdScene {
        if (packageName.isBlank()) return AdScene.default(sceneType)
        migrateLegacyRulesOnce(context)
        val prefs = getPrefs(context)
        if (!prefs.getBoolean(sceneInitializedKey(packageName, sceneType), false)) {
            return AdScene.default(sceneType)
        }
        return AdScene(
            keyword = prefs.getString(sceneKey(packageName, sceneType, F_KEYWORD), "") ?: "",
            enabled = prefs.getBoolean(sceneKey(packageName, sceneType, F_ENABLED), true),
            waitSeconds = prefs.getFloat(sceneKey(packageName, sceneType, F_WAIT), AdScene.DEFAULT_WAIT_SECONDS),
            retryEnabled = prefs.getBoolean(sceneKey(packageName, sceneType, F_RETRY), true),
            retryDelaySeconds = prefs.getFloat(
                sceneKey(packageName, sceneType, F_RETRY_DELAY),
                AdScene.DEFAULT_RETRY_DELAY_SECONDS
            )
        )
    }

    /** 保存某 App 某场景的配置 */
    fun saveScene(context: Context, packageName: String, sceneType: String, scene: AdScene) {
        if (packageName.isBlank()) return
        migrateLegacyRulesOnce(context)
        val editor = getPrefs(context).edit()
        editor.putString(sceneKey(packageName, sceneType, F_KEYWORD), scene.keyword)
        editor.putBoolean(sceneKey(packageName, sceneType, F_ENABLED), scene.enabled)
        editor.putFloat(sceneKey(packageName, sceneType, F_WAIT), scene.waitSeconds)
        editor.putBoolean(sceneKey(packageName, sceneType, F_RETRY), scene.retryEnabled)
        editor.putFloat(sceneKey(packageName, sceneType, F_RETRY_DELAY), scene.retryDelaySeconds)
        editor.putBoolean(sceneInitializedKey(packageName, sceneType), true)
        editor.putLong(KEY_RULES_REVISION, System.currentTimeMillis())
        editor.apply()
    }

    fun bumpRulesRevision(context: Context) {
        getPrefs(context).edit().putLong(KEY_RULES_REVISION, System.currentTimeMillis()).apply()
    }

    private fun sceneKey(pkg: String, type: String, field: String) = "${SCENE_PREFIX}${pkg}_${type}${field}"

    private fun sceneInitializedKey(pkg: String, type: String) = "${SCENE_PREFIX}${pkg}_${type}${F_INITIALIZED}"

    // ==================== 旧数据一次性迁移 ====================

    /**
     * 把旧版 List<AdMatchRule> 规则迁移为两类场景，仅执行一次：
     * - 第 1 条规则 → 提示型（立即上滑）
     * - 第 2 条规则 → 倒计时型（等待秒数 = 首次延时 / 1000；若配置了补滑延时则补滑开启）
     * 迁移后不删除旧键，避免回滚时丢数据。
     */
    private fun migrateLegacyRulesOnce(context: Context) {
        val prefs = getPrefs(context)
        if (prefs.getBoolean(LEGACY_MIGRATED_FLAG, false)) return
        val editor = prefs.edit()
        val legacyPrefixes = mutableSetOf<String>()
        for ((key, value) in prefs.all) {
            if (key.startsWith(LEGACY_PREFIX) && key.endsWith(LEGACY_INITIALIZED) && value == true) {
                legacyPrefixes.add(key.removePrefix(LEGACY_PREFIX).removeSuffix(LEGACY_INITIALIZED))
            }
        }
        for (pkg in legacyPrefixes) {
            val count = prefs.getInt("${LEGACY_PREFIX}${pkg}${LEGACY_COUNT}", 0)
            val old = mutableListOf<Triple<String, Long, Long>>()
            for (i in 0 until count) {
                val fp = "${LEGACY_PREFIX}${pkg}${LEGACY_FIELD_PREFIX}${i}_"
                val kw = prefs.getString("${fp}keyword", "") ?: ""
                val first = prefs.getLong("${fp}firstDelay", 0)
                val second = prefs.getLong("${fp}secondDelay", 0)
                if (kw.isNotBlank()) old.add(Triple(kw, first, second))
            }
            // 提示型
            old.getOrNull(0)?.let { (kw, _, _) ->
                editor.putString(sceneKey(pkg, SceneType.INSTANT, F_KEYWORD), kw)
                editor.putBoolean(sceneKey(pkg, SceneType.INSTANT, F_ENABLED), false)
                editor.putBoolean(sceneInitializedKey(pkg, SceneType.INSTANT), true)
            }
            // 倒计时型
            old.getOrNull(1)?.let { (kw, first, second) ->
                editor.putString(sceneKey(pkg, SceneType.COUNTDOWN, F_KEYWORD), kw)
                editor.putBoolean(sceneKey(pkg, SceneType.COUNTDOWN, F_ENABLED), false)
                editor.putFloat(sceneKey(pkg, SceneType.COUNTDOWN, F_WAIT), (first / 1000f).coerceAtLeast(0.1f))
                editor.putBoolean(sceneKey(pkg, SceneType.COUNTDOWN, F_RETRY), second > first)
                editor.putBoolean(sceneInitializedKey(pkg, SceneType.COUNTDOWN), true)
            }
        }
        editor.putBoolean(LEGACY_MIGRATED_FLAG, true)
        editor.apply()
    }
}
