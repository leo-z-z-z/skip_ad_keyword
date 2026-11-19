package com.example.dramaassist.ad_reward

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.dramaassist.LogCollector

/**
 * AdMob + AppLovin MAX 聚合适配器（存根实现）
 * 正式接入时请取消注释 build.gradle.kts 中的 AdMob/MAX 依赖，
 * 并替换为完整实现版本（参见代码注释）
 */
class AdMobMaxAdapter(
    private val context: Context,
    private val config: AdConfig
) : AdProvider {

    private val TAG = "AdMobMaxAdapter"
    private var isInitialized = false

    override fun initialize(context: Context, config: AdConfig) {
        LogCollector.add("[AdMobMax] 存根初始化 - 请接入 AdMob + MAX SDK 依赖")
        Log.w(TAG, "AdMob/MAX SDK 未接入，使用存根实现。请在 build.gradle.kts 中添加对应依赖")
        isInitialized = true
    }

    override fun loadRewardedAd(listener: AdProvider.LoadListener) {
        LogCollector.add("[AdMobMax] 存根加载广告 - SDK 未接入")
        listener.onAdFailedToLoad(-1, "AdMob/MAX SDK 未接入，请添加依赖")
    }

    override fun showRewardedAd(activity: Activity, listener: AdProvider.ShowListener) {
        LogCollector.add("[AdMobMax] 存根展示广告 - SDK 未接入")
        listener.onAdFailedToShow(-1, "AdMob/MAX SDK 未接入，请添加依赖")
    }

    override fun isAdReady(): Boolean = false

    override fun getProviderName(): String = "ADMOB_MAX_STUB"

    override fun destroy() {
        LogCollector.add("[AdMobMax] 存根销毁")
    }

    /**
     * 完整实现参考（需接入 AdMob + MAX SDK 依赖后启用）：
     * 
     * private var maxRewardedAd: MaxRewardedAd? = null
     * private var loadListener: AdProvider.LoadListener? = null
     * private var showListener: AdProvider.ShowListener? = null
     * private var isAdLoaded = false
     * private var isLoading = false
     * 
     * override fun initialize(context: Context, config: AdConfig) {
     *     if (isInitialized) return
     * 
     *     LogCollector.add("[AdMobMax] 初始化 AdMob + MAX SDK")
     * 
     *     // 1. 初始化 AdMob
     *     MobileAds.initialize(context) { status: InitializationStatus ->
     *         LogCollector.add("[AdMobMax] AdMob 初始化完成: \${status.adapterStatusMap.size} 个适配器")
     *     }
     * 
     *     // 2. 初始化 MAX SDK
     *     val sdk = AppLovinSdk.getInstance(context)
     *     sdk.setMediationProvider("max")
     *     sdk.initializeSdk(object : AppLovinSdk.SdkInitializationListener {
     *         override fun onSdkInitialized(configuration: AppLovinSdkConfiguration) {
     *             isInitialized = true
     *             LogCollector.add("[AdMobMax] MAX SDK 初始化完成")
     *             createAndLoadRewardedAd()
     *         }
     *     })
     * }
     * 
     * private fun createAndLoadRewardedAd() {
     *     maxRewardedAd = MaxRewardedAd.getInstance(config.maxAdmobUnitId, context)
     *     maxRewardedAd?.setListener(object : MaxRewardedAdListener {
     *         override fun onRewardedAdLoaded(ad: MaxAd) {
     *             isLoading = false
     *             isAdLoaded = true
     *             loadListener?.onAdLoaded()
     *             loadListener = null
     *         }
     * 
     *         override fun onRewardedAdLoadFailed(adUnitId: String, errorCode: Int) {
     *             isLoading = false
     *             isAdLoaded = false
     *             loadListener?.onAdFailedToLoad(errorCode, "MAX load failed: \$errorCode")
     *             loadListener = null
     *         }
     * 
     *         override fun onRewardedAdDisplayed(ad: MaxAd) { showListener?.onAdShown() }
     *         override fun onRewardedAdClicked(ad: MaxAd) { showListener?.onAdClicked() }
     * 
     *         override fun onRewardedAdHidden(ad: MaxAd) {
     *             showListener?.onAdDismissed()
     *             isAdLoaded = false
     *             createAndLoadRewardedAd()
     *         }
     * 
     *         override fun onRewardedAdFailedToDisplay(ad: MaxAd, errorCode: Int, errorMessage: String) {
     *             showListener?.onAdFailedToShow(errorCode, errorMessage)
     *             isAdLoaded = false
     *             createAndLoadRewardedAd()
     *         }
     * 
     *         override fun onUserRewarded(ad: MaxAd, reward: MaxReward) {
     *             showListener?.onRewardEarned()
     *         }
     *     })
     * }
     * 
     * override fun loadRewardedAd(listener: AdProvider.LoadListener) {
     *     if (!isInitialized) { listener.onAdFailedToLoad(-1, "SDK not initialized"); return }
     *     if (isLoading || isAdLoaded) { if (isAdLoaded) listener.onAdLoaded(); return }
     * 
     *     this.loadListener = listener
     *     isLoading = true
     *     isAdLoaded = false
     *     maxRewardedAd?.loadAd()
     * }
     * 
     * override fun showRewardedAd(activity: Activity, listener: AdProvider.ShowListener) {
     *     this.showListener = listener
     *     if (isAdLoaded && maxRewardedAd?.isReady == true) { maxRewardedAd?.showAd() }
     *     else {
     *         loadRewardedAd(object : AdProvider.LoadListener {
     *             override fun onAdLoaded() { maxRewardedAd?.showAd() }
     *             override fun onAdFailedToLoad(errorCode: Int, errorMessage: String) {
     *                 listener.onAdFailedToShow(errorCode, "广告未就绪: \$errorMessage")
     *             }
     *         })
     *     }
     * }
     * 
     * override fun isAdReady(): Boolean = isAdLoaded && maxRewardedAd?.isReady == true
     * 
     * override fun getProviderName(): String = "ADMOB_MAX"
     * 
     * override fun destroy() {
     *     maxRewardedAd?.destroy()
     *     maxRewardedAd = null
     *     loadListener = null
     *     showListener = null
     *     isAdLoaded = false
     *     isLoading = false
     *     isInitialized = false
     * }
     */
}