package com.example.dramaassist

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 本地诊断日志收集器
 * 仅在内存中维护最近 100 条日志，不写入磁盘，不联网上传
 */
object LogCollector {

    private const val MAX_LOGS = 100
    private const val TAG = "DramaAssist"
    private val logs = mutableListOf<String>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())

    @Synchronized
    fun add(message: String) {
        append("[${timeFormat.format(Date())}] $message")
    }

    /**
     * 添加一条分段标题，用于标明「当前配置」等上下文切换。
     * 例：[19:22:05.371] ════ 当前配置：某应用 ════
     */
    @Synchronized
    fun addSection(title: String) {
        append("[${timeFormat.format(Date())}] ════ $title ════")
    }

    @Synchronized
    private fun append(line: String) {
        logs.add(line)
        while (logs.size > MAX_LOGS) {
            logs.removeAt(0)
        }
        Log.i(TAG, line)
    }

    @Synchronized
    fun getAllLogs(): String = logs.joinToString("\n")

    @Synchronized
    fun clear() {
        logs.clear()
    }

    fun copyToClipboard(context: Context) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("drama_assist_logs", getAllLogs())
        clipboard.setPrimaryClip(clip)
    }
}
