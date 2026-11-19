package com.example.dramaassist.ad_reward

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import com.example.dramaassist.LogCollector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * 应用内更新检查器（基于 GitHub Releases API）
 * 无需 Google Play，适配国内/海外分发
 * API: https://api.github.com/repos/{owner}/{repo}/releases/latest
 */
class AppUpdateChecker(
    private val context: Context,
    private val githubRepo: String // 格式: "owner/repo"
) {

    private val TAG = "AppUpdateChecker"
    private val scope = CoroutineScope(Dispatchers.IO)

    data class UpdateInfo(
        val versionName: String,
        val versionCode: Int,
        val releaseNotes: String,
        val downloadUrl: String,
        val forceUpdate: Boolean
    )

    interface UpdateCallback {
        fun onUpdateAvailable(info: UpdateInfo)
        fun onNoUpdate()
        fun onError(error: String)
    }

    companion object {
        /** 启动检查（建议在 MainActivity.onResume 调用） */
        fun checkUpdate(context: Context, githubRepo: String, callback: UpdateCallback) {
            AppUpdateChecker(context, githubRepo).checkUpdate(callback)
        }

        /** 静默检查（仅记录日志，不弹窗） */
        fun checkSilent(context: Context, githubRepo: String, onResult: (UpdateInfo?) -> Unit) {
            AppUpdateChecker(context, githubRepo).checkUpdate(object : UpdateCallback {
                override fun onUpdateAvailable(info: UpdateInfo) = onResult(info)
                override fun onNoUpdate() = onResult(null)
                override fun onError(error: String) = onResult(null)
            })
        }

        /** 显示更新弹窗 */
        fun showUpdateDialog(activity: Activity, info: UpdateInfo) {
            val isForce = info.forceUpdate
            val builder = AlertDialog.Builder(activity)
                .setTitle("发现新版本 ${info.versionName}")
                .setMessage(info.releaseNotes.take(500))
                .setCancelable(!isForce)

            if (info.downloadUrl.isNotEmpty()) {
                builder.setPositiveButton("立即更新") { _, _ ->
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl))
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    activity.startActivity(intent)
                    LogCollector.add("[AppUpdateChecker] 打开下载页面: ${info.downloadUrl}")
                }
            }

            if (!isForce) {
                builder.setNegativeButton("稍后更新", null)
            }

            builder.show()
        }
    }

    private fun checkUpdate(callback: UpdateCallback) {
        scope.launch {
            try {
                val latestRelease = fetchLatestRelease()
                val currentVersionCode = getCurrentVersionCode()

                if (latestRelease.versionCode > currentVersionCode) {
                    LogCollector.add("[AppUpdateChecker] 发现新版本: ${latestRelease.versionName} (当前: $currentVersionCode)")
                    // 切回主线程回调
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        callback.onUpdateAvailable(latestRelease)
                    }
                } else {
                    LogCollector.add("[AppUpdateChecker] 已是最新版本")
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        callback.onNoUpdate()
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "检查更新失败", e)
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    callback.onError(e.message ?: "Unknown error")
                }
            }
        }
    }

    private fun fetchLatestRelease(): UpdateInfo {
        val url = URL("https://api.github.com/repos/$githubRepo/releases/latest")
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("User-Agent", "DramaAssist-UpdateChecker")
        connection.setRequestProperty("Accept", "application/vnd.github.v3+json")

        try {
            val responseCode = connection.responseCode
            if (responseCode != 200) {
                throw RuntimeException("HTTP $responseCode")
            }
            val reader = InputStreamReader(connection.inputStream)
            val json = JSONObject(reader.readText())
            reader.close()

            val tagName = json.getString("tag_name") // 如 "v1.2.3"
            val versionName = tagName.removePrefix("v")
            val body = json.getString("body") ?: ""
            val assets = json.getJSONArray("assets")

            // 查找 APK 资产（优先 .apk，其次 .aab 不可直接安装）
            var downloadUrl = ""
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.getString("name")
                if (name.endsWith(".apk")) {
                    downloadUrl = asset.getString("browser_download_url")
                    break
                }
            }
            if (downloadUrl.isEmpty() && assets.length() > 0) {
                downloadUrl = assets.getJSONObject(0).getString("browser_download_url")
            }

            // 解析 versionCode：从 tag_name 或 body 中提取，或用时间戳兜底
            val versionCode = extractVersionCode(tagName, body)

            val forceUpdate = body.contains("[FORCE]") || body.contains("#force")

            return UpdateInfo(versionName, versionCode, body, downloadUrl, forceUpdate)
        } finally {
            connection.disconnect()
        }
    }

    private fun getCurrentVersionCode(): Int {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        } catch (e: PackageManager.NameNotFoundException) {
            0
        }
    }

    private fun extractVersionCode(tagName: String, body: String): Int {
        // 尝试从 tag 解析: v1.2.3 -> 10203
        var code = parseVersionCode(tagName.removePrefix("v"))
        if (code > 0) return code
        // 尝试从 body 找 versionCode: 123
        val vcPattern = "versionCode\\s*[:=]\\s*(\\d+)".toRegex()
        val match = vcPattern.find(body)
        if (match != null) return match.groupValues[1].toIntOrNull() ?: 0
        // 兜底：用时间戳
        return (System.currentTimeMillis() / 1000).toInt()
    }

    private fun parseVersionCode(version: String): Int {
        return try {
            val parts = version.split(".").map { it.toInt() }
            when (parts.size) {
                3 -> parts[0] * 10000 + parts[1] * 100 + parts[2]
                2 -> parts[0] * 10000 + parts[1] * 100
                else -> 0
            }
        } catch (e: Exception) {
            0
        }
    }
}