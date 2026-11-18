package com.example.dramaassist

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

/**
 * 统一获取 App 的显示名称。
 *
 * 之前用 ResolveInfo.loadLabel() 取到的是「启动 Activity 的标签」，
 * 部分 App 会显示成奇怪的名字，或者退化成一长串包名，看着像写错。
 * 这里统一改用 getApplicationLabel() 取真正的应用名，Activity 与 Service 共用，
 * 保证标签栏、日志里的名字完全一致。
 */
object AppLabelHelper {

    /** 取应用名；找不到应用时退化为包名最后一段，比整串包名可读 */
    fun getLabel(context: Context, packageName: String): String {
        if (packageName.isBlank()) return ""
        return try {
            val pm = context.packageManager
            val appInfo: ApplicationInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString().ifBlank { packageName.substringAfterLast('.') }
        } catch (_: PackageManager.NameNotFoundException) {
            packageName.substringAfterLast('.')
        }
    }
}
