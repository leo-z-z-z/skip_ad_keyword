package com.example.dramaassist.ad_reward

import android.content.Context
import android.telephony.TelephonyManager
import android.util.Log
import com.example.dramaassist.LogCollector
import java.util.Locale
import java.util.TimeZone

/**
 * 广告提供商工厂：根据运行环境自动选择国内/海外广告 SDK
 * 判断优先级：SIM 卡 MCC (460) > 系统语言/时区 > IP 地理位置（可选联网）
 * 
 * 注：已配置 productFlavors 隔离依赖（domestic/overseas），
 * 正式接入私有 Maven 仓库后，可改用 BuildConfig.FLAVOR_market 编译期选择
 */
object AdProviderFactory {

    private const val TAG = "AdProviderFactory"

    /** 中国大陆 MCC (Mobile Country Code) */
    private const val MCC_CHINA = "460"

    /** 单例缓存 */
    private var cachedProvider: AdProvider? = null
    private var cachedConfig: AdConfig? = null
    private var cachedContext: Context? = null

    /**
     * 获取当前环境对应的广告提供商实例
     * 同一 Context + Config 组合复用实例
     */
    fun getProvider(context: Context, config: AdConfig): AdProvider {
        val appContext = context.applicationContext
        if (cachedProvider != null && cachedContext == appContext && cachedConfig == config) {
            return cachedProvider!!
        }

        val isMainland = isMainlandChina(appContext)
        val provider = if (isMainland) {
            LogCollector.add("[Factory] 判定为中国大陆环境，使用穿山甲")
            PangleAdapter(appContext, config)
        } else {
            LogCollector.add("[Factory] 判定为海外环境，使用 AdMob + MAX")
            AdMobMaxAdapter(appContext, config)
        }

        cachedProvider = provider
        cachedContext = appContext
        cachedConfig = config
        return provider
    }

    /**
     * 判断是否为中国大陆环境
     * 优先级：
     * 1. SIM 卡 MCC = 460（最准确，双卡任一为 460 即判定国内）
     * 2. 系统语言为 zh 且国家为 CN，或时区为 Asia/Shanghai
     * 3. （可选扩展）IP 地理位置联网检测
     */
    fun isMainlandChina(context: Context): Boolean {
        // 1. SIM 卡 MCC 检测（最高优先级）
        val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val simMcc1 = telephony.simOperator?.take(3)

        if (simMcc1 == MCC_CHINA) {
            Log.d(TAG, "SIM MCC 检测为中国大陆: sim1=$simMcc1")
            return true
        }

        // 2. 系统语言/时区兜底（离线，可被用户修改绕过）
        val locale = Locale.getDefault()
        val timeZoneId = TimeZone.getDefault().id
        val isChineseLocale = locale.language == "zh" && (locale.country == "CN" || locale.country == "")
        val isChinaTimeZone = timeZoneId == "Asia/Shanghai" || timeZoneId == "GMT+08:00"

        if (isChineseLocale || isChinaTimeZone) {
            Log.d(TAG, "语言/时区检测为中国大陆: locale=$locale, tz=$timeZoneId")
            return true
        }

        // 3. 默认按海外处理（更安全：海外用户误判为国内只会看不到广告，国内用户误判为海外会广告加载失败）
        Log.d(TAG, "默认判定为海外环境: locale=$locale, tz=$timeZoneId, sim1=$simMcc1")
        return false
    }

    /** 强制刷新缓存（配置变更、用户切换地区时调用） */
    fun refresh() {
        cachedProvider = null
        cachedConfig = null
        cachedContext = null
    }

    /** 获取当前提供商名称（用于调试/上报） */
    fun getCurrentProviderName(context: Context, config: AdConfig): String {
        return if (isMainlandChina(context)) "PANGLE" else "ADMOB_MAX"
    }
}