package com.example.dramaassist

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log

/**
 * 厂商自启动/后台弹窗/电池优化白名单 跳转工具类
 *
 * 解决国产 ROM（小米/OPPO/vivo/华为/魅族/三星/一加/真我/联想等）默认限制应用自启动、
 * 后台运行、悬浮窗、电池优化导致无障碍服务被杀、通知不显示、手势不执行的问题。
 *
 * 使用方式：
 * ```kotlin
 * // 在需要引导用户开启自启动/白名单时调用
 * AutoStartHelper.gotoAutoStartSetting(this)
 *
 * // 或在无障碍服务卡片的“电池优化/自启动”提示行点击时
 * tvAccessibilityHint.setOnClickListener { AutoStartHelper.gotoAutoStartSetting(this) }
 * ```
 *
 * 参考项目：
 * - https://github.com/zhengcx/AutoStarter
 * - https://github.com/Doikki/AutoStartPermissionHelper
 */
object AutoStartHelper {

    private const val TAG = "AutoStartHelper"

    /**
     * 统一入口：根据设备品牌跳转对应设置页
     * 建议在无障碍卡片的 hint 文本点击、或首次引导弹窗“去设置”按钮调用
     */
    fun gotoAutoStartSetting(context: Context) {
        val manufacturer = Build.MANUFACTURER.lowercase()
        Log.d(TAG, "设备厂商: $manufacturer, 型号: ${Build.MODEL}")

        val intent = when {
            manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco") ->
                xiaomiIntent(context)
            manufacturer.contains("oppo") || manufacturer.contains("realme") || manufacturer.contains("oneplus") ->
                oppoIntent(context)
            manufacturer.contains("vivo") || manufacturer.contains("iqoo") ->
                vivoIntent(context)
            manufacturer.contains("huawei") || manufacturer.contains("honor") ->
                huaweiIntent(context)
            manufacturer.contains("meizu") ->
                meizuIntent(context)
            manufacturer.contains("samsung") ->
                samsungIntent(context)
            manufacturer.contains("sony") ->
                sonyIntent(context)
            manufacturer.contains("lg") ->
                lgIntent(context)
            manufacturer.contains("nokia") ->
                nokiaIntent(context)
            manufacturer.contains("letv") || manufacturer.contains("leeco") ->
                letvIntent(context)
            manufacturer.contains("zte") || manufacturer.contains("nubia") ->
                zteIntent(context)
            manufacturer.contains("lenovo") ->
                lenovoIntent(context)
            manufacturer.contains("asus") ->
                asusIntent(context)
            manufacturer.contains("google") || manufacturer.contains("pixel") ->
                stockAndroidIntent(context)
            else ->
                stockAndroidIntent(context)
        }

        try {
            context.startActivity(intent)
            Log.d(TAG, "成功跳转至: ${intent.component?.flattenToString() ?? intent.action}")
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "目标设置页不存在，回退到通用电池优化页", e)
            // 兜底：通用电池优化白名单页（Android 6.0+）
            try {
                val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(fallback)
            } catch (e2: Exception) {
                Log.e(TAG, "兜底也失败，无法跳转", e2)
            }
        } catch (e: Exception) {
            Log.e(TAG, "跳转异常", e)
        }
    }

    // ==================== 各厂商 Intent 定义 ====================

    private fun xiaomiIntent(context: Context): Intent {
        // MIUI / HyperOS：自启动管理 + 电池优化 + 悬浮窗
        // 优先尝试“自启动管理”页
        return Intent().apply {
            component = ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun oppoIntent(context: Context): Intent {
        // ColorOS：应用自启动 + 后台冻结 + 悬浮窗
        return Intent().apply {
            component = ComponentName(
                "com.coloros.safecenter",
                "com.coloros.safecenter.permission.startup.StartupAppListActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun vivoIntent(context: Context): Intent {
        // OriginOS / FuntouchOS：i管家 - 后台高耗电/自启动管理
        return Intent().apply {
            component = ComponentName(
                "com.vivo.permissionmanager",
                "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun huaweiIntent(context: Context): Intent {
        // EMUI / HarmonyOS：电池优化 + 自启动管理
        return Intent().apply {
            component = ComponentName(
                "com.huawei.systemmanager",
                "com.huawei.systemmanager.optimize.process.ProtectActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun meizuIntent(context: Context): Intent {
        // Flyme：安全中心 - 权限管理 - 自启动
        return Intent().apply {
            component = ComponentName(
                "com.meizu.safe",
                "com.meizu.safe.permission.PermissionMainActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun samsungIntent(context: Context): Intent {
        // One UI：电池 - 后台使用限制 / 自动优化
        return Intent().apply {
            component = ComponentName(
                "com.samsung.android.sm_cn",
                "com.samsung.android.sm_cn.AppManagementActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun sonyIntent(context: Context): Intent {
        return Intent().apply {
            component = ComponentName(
                "com.sonymobile.cta",
                "com.sonymobile.cta.SomcStartUpManager"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun lgIntent(context: Context): Intent {
        return Intent().apply {
            component = ComponentName(
                "com.lge.launcher",
                "com.lge.launcher.settings.LGSettingActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun nokiaIntent(context: Context): Intent {
        return Intent().apply {
            component = ComponentName(
                "com.evenwell.powersaving.g3",
                "com.evenwell.powersaving.g3.PackageListActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun letvIntent(context: Context): Intent {
        return Intent().apply {
            component = ComponentName(
                "com.letv.android.letvsafe",
                "com.letv.android.letvsafe.AutobootManageActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun zteIntent(context: Context): Intent {
        return Intent().apply {
            component = ComponentName(
                "com.zte.heartyservice",
                "com.zte.heartyservice.autorun.AutoRunActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun lenovoIntent(context: Context): Intent {
        return Intent().apply {
            component = ComponentName(
                "com.lenovo.security",
                "com.lenovo.security.purebackground.PureBackgroundActivity"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun asusIntent(context: Context): Intent {
        return Intent().apply {
            component = ComponentName(
                "com.asus.mobilemanager",
                "com.asus.mobilemanager.entry.FunctionActivity"
            ).also { it.putExtra("function_type", "autostart") }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun stockAndroidIntent(context: Context): Intent {
        // 原生 Android / Pixel / Android One：电池优化白名单
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    // ==================== 细分功能跳转（可选，按需调用） ====================

    /** 跳转“电池优化白名单”页（所有 Android 6.0+ 通用） */
    fun gotoBatteryOptimization(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "跳转电池优化页失败", e)
        }
    }

    /** 跳转“应用通知设置”页（Android 8.0+） */
    fun gotoNotificationSetting(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "跳转通知设置失败", e)
        }
    }

    /** 跳转“悬浮窗权限”页（部分厂商需要单独授权） */
    fun gotoOverlayPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    data = android.net.Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                Log.e(TAG, "跳转悬浮窗权限页失败", e)
            }
        }
    }

    /** 跳转“无障碍设置”页（复用 PermissionGuideHelper，此处备用） */
    fun gotoAccessibilitySetting(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "跳转无障碍设置失败", e)
        }
    }

    /** 检查是否已在电池优化白名单（Android 6.0+） */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            return pm.isIgnoringBatteryOptimizations(context.packageName)
        }
        return true // 6.0 以下无此限制
    }

    /** 检查是否有通知权限（Android 13+） */
    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            return nm.areNotificationsEnabled()
        }
        return true // 13 以下安装时自动授予
    }

    /** 检查是否有悬浮窗权限（Android 6.0+） */
    fun hasOverlayPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return Settings.canDrawOverlays(context)
        }
        return true
    }

    /** 一键检查核心权限状态，返回未通过的项目列表（用于引导页逐项展示） */
    data class PermissionStatus(
        val autoStart: Boolean = false,
        val batteryOptimization: Boolean = false,
        val notification: Boolean = false,
        val overlay: Boolean = false,
        val accessibility: Boolean = false
    )

    fun checkAllPermissions(context: Context): PermissionStatus {
        return PermissionStatus(
            autoStart = false, // 无通用 API 检测，默认 false 引导用户去开
            batteryOptimization = isIgnoringBatteryOptimizations(context),
            notification = hasNotificationPermission(context),
            overlay = hasOverlayPermission(context),
            accessibility = PermissionGuideHelper.isAccessibilityEnabled(context)
        )
    }
}

/**
 * 在 MainActivity 中集成示例：
 *
 * ```kotlin
 * // 1. 无障碍卡片的 hint 文本点击
 * tvAccessibilityHint.setOnClickListener {
 *     AutoStartHelper.gotoAutoStartSetting(this)
 * }
 *
 * // 2. 首次启动引导弹窗（可在 onCreate 后延迟弹出）
 * private fun showPermissionGuideIfNeeded() {
 *     val prefs = getSharedPreferences("guide_prefs", MODE_PRIVATE)
 *     if (prefs.getBoolean("guide_shown", false)) return
 *
 *     val status = AutoStartHelper.checkAllPermissions(this)
 *     val missing = mutableListOf<String>()
 *     if (!status.accessibility) missing.add("无障碍服务")
 *     if (!status.batteryOptimization) missing.add("电池优化白名单")
 *     if (!status.notification) missing.add("通知权限")
 *     if (!status.overlay) missing.add("悬浮窗权限")
 *
 *     if (missing.isNotEmpty()) {
 *         AlertDialog.Builder(this)
 *             .setTitle("为保证自动跳过稳定运行，请授权以下权限")
 *             .setMessage(missing.joinToString("、"))
 *             .setPositiveButton("去设置") { _, _ ->
 *                 AutoStartHelper.gotoAutoStartSetting(this)
 *             }
 *             .setNegativeButton("暂不") { _, _ ->
 *                 prefs.edit().putBoolean("guide_shown", true).apply()
 *             }
 *             .show()
 *     }
 * }
 *
 * // 3. 规则区“无障碍未开启”提示点击
 * tvRulesDisabledHint.setOnClickListener {
 *     AutoStartHelper.gotoAutoStartSetting(this)
 * }
 * ```
 */