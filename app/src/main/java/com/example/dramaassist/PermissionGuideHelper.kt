package com.example.dramaassist

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils

/**
 * 无障碍权限引导
 * 首次打开APP时检测无障碍服务是否开启，未开启则跳转系统无障碍设置页面
 * 全程不做强制弹窗诱导
 */
object PermissionGuideHelper {

    private const val SERVICE_CLASS = "com.example.dramaassist.AdSkipAccessibilityService"

    // 系统设置页用于定位到具体无障碍服务条目的 extra key（Android 官方约定）
    private const val EXTRA_FRAGMENT_ARG_KEY = ":settings:fragment_args_key"
    private const val EXTRA_SHOW_FRAGMENT_ARGS = ":settings:show_fragment_args"

    fun isAccessibilityEnabled(context: Context): Boolean {
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        // 系统返回的形如 "pkg/.Service" 或 "pkg/pkg.Service"，统一取类名后比较
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        for (entry in splitter) {
            val className = if (entry.contains('/')) entry.substringAfter('/') else entry
            val normalized = if (className.startsWith('.')) {
                context.packageName + className
            } else {
                className
            }
            if (normalized == SERVICE_CLASS) return true
        }
        return false
    }

    /**
     * 跳转系统无障碍设置页，并直接滚动定位到本应用的服务条目。
     *
     * 原理：AccessibilitySettings 页面会读取 ":settings:fragment_args_key" 这个 extra，
     * 其值为服务的 ComponentName（形如 包名/完整类名），页面加载后自动展开并高亮对应条目。
     * 这样用户打开设置后无需在长列表中手动寻找本应用。
     *
     * 兼容处理：部分国产 ROM 可能不识别该定位参数，此时会退化成打开无障碍设置总页面，
     * 仍能保证用户可手动找到本应用（不会跳错页面）。
     */
    fun openAccessibilitySettings(context: Context) {
        // 用 ComponentName 生成定位 key：包名/服务完整类名
        val componentName = ComponentName(context, SERVICE_CLASS)
        val key = componentName.flattenToString() // 例：com.example.dramaassist/com.example.dramaassist.AdSkipAccessibilityService

        // 构造 fragment 参数，供系统设置页定位使用
        val fragmentArgs = Bundle().apply {
            putString(EXTRA_FRAGMENT_ARG_KEY, key)
        }

        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            putExtra(EXTRA_FRAGMENT_ARG_KEY, key)
            putExtra(EXTRA_SHOW_FRAGMENT_ARGS, fragmentArgs)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            // 兜底：某些设备没有对应设置页时，退化为打开无障碍总设置
            val fallback = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }
}
