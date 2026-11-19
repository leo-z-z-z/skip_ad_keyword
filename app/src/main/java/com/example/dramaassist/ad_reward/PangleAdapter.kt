package com.example.dramaassist.ad_reward

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.dramaassist.LogCollector

/**
 * 穿山甲（Pangle）激励视频广告适配器（存根实现）
 * 正式接入时请取消注释 build.gradle.kts 中的穿山甲依赖，
 * 并替换为完整实现版本（参见代码注释）
 */
class PangleAdapter(
    private val context: Context,
    private val config: AdConfig
) : AdProvider {

    private val TAG = "PangleAdapter"
    private var isInitialized = false

    override fun initialize(context: Context, config: AdConfig) {
        LogCollector.add("[Pangle] 存根初始化 - 请接入穿山甲 SDK 依赖")
        Log.w(TAG, "Pangle SDK 未接入，使用存根实现。请在 build.gradle.kts 中添加 implementation(\"com.pangle.cn:ads-sdk:6.5.0.7\")")
        isInitialized = true
    }

    override fun loadRewardedAd(listener: AdProvider.LoadListener) {
        LogCollector.add("[Pangle] 存根加载广告 - SDK 未接入")
        // 模拟加载失败，触发降级临时通行
        listener.onAdFailedToLoad(-1, "Pangle SDK 未接入，请添加依赖")
    }

    override fun showRewardedAd(activity: Activity, listener: AdProvider.ShowListener) {
        LogCollector.add("[Pangle] 存根展示广告 - SDK 未接入")
        listener.onAdFailedToShow(-1, "Pangle SDK 未接入，请添加依赖")
    }

    override fun isAdReady(): Boolean = false

    override fun getProviderName(): String = "PANGLE_STUB"

    override fun destroy() {
        LogCollector.add("[Pangle] 存根销毁")
    }

    /**
     * 完整实现参考（需接入穿山甲 SDK 依赖后启用）：
     * 
     * private var ttAdManager: TTAdManager? = null
     * private var ttAdNative: TTAdNative? = null
     * private var rewardedVideoAd: TTRewardVideoAd? = null
     * private var loadListener: AdProvider.LoadListener? = null
     * private var showListener: AdProvider.ShowListener? = null
     * private var isAdLoaded = false
     * private var isLoading = false
     * 
     * override fun initialize(context: Context, config: AdConfig) {
     *     if (ttAdManager == null) {
     *         // TTAdManager 在 Application 中初始化
     *         LogCollector.add("[Pangle] 初始化穿山甲 SDK")
     *     }
     *     ttAdNative = TTAdManager.getInstance()?.createAdNative(context)
     * }
     * 
     * override fun loadRewardedAd(listener: AdProvider.LoadListener) {
     *     if (isLoading || isAdLoaded) return
     *     this.loadListener = listener
     *     isLoading = true
     *     isAdLoaded = false
     * 
     *     val adSlot = AdSlot.Builder()
     *         .setCodeId(config.pangleRewardSlotId)
     *         .setSupportDeepLink(true)
     *         .setImageAcceptedSize(1080, 1920)
     *         .setRewardName("免费时长")
     *         .setRewardAmount(1)
     *         .setUserID("user_${System.currentTimeMillis()}")
     *         .setMediaExtra("reward_video", "true")
     *         .build()
     * 
     *     ttAdNative?.loadRewardVideoAd(adSlot, object : TTAdNative.RewardVideoAdListener {
     *         override fun onError(code: Int, message: String) {
     *             isLoading = false
     *             loadListener?.onAdFailedToLoad(code, message)
     *             loadListener = null
     *         }
     * 
     *         override fun onRewardVideoAdLoad(ad: TTRewardVideoAd) {
     *             isLoading = false
     *             isAdLoaded = true
     *             rewardedVideoAd = ad
     *             rewardedVideoAd?.setRewardAdInteractionListener(object : TTRewardVideoAd.RewardAdInteractionListener {
     *                 override fun onAdShow() { showListener?.onAdShown() }
     *                 override fun onAdVideoBarClick() { showListener?.onAdClicked() }
     *                 override fun onAdClose() {
     *                     showListener?.onAdDismissed()
     *                     isAdLoaded = false
     *                     rewardedVideoAd = null
     *                 }
     *                 override fun onVideoComplete() {}
     *                 override fun onVideoError() {}
     *                 override fun onRewardVerify(rewardVerify: Boolean, rewardName: String, rewardAmount: Int, errorCode: Int, errorMsg: String) {
     *                     if (rewardVerify) showListener?.onRewardEarned()
     *                     else showListener?.onAdFailedToShow(errorCode, errorMsg)
     *                 }
     *                 override fun onRewardArrived(currency: Boolean, rewardName: String, rewardAmount: Int) {}
     *             })
     *             loadListener?.onAdLoaded()
     *             loadListener = null
     *         }
     * 
     *         override fun onRewardVideoCached() {}
     *     })
     * }
     * 
     * override fun showRewardedAd(activity: Activity, listener: AdProvider.ShowListener) {
     *     this.showListener = listener
     *     if (isAdLoaded && rewardedVideoAd != null) {
     *         rewardedVideoAd?.showRewardVideoAd(activity)
     *     } else {
     *         loadRewardedAd(object : AdProvider.LoadListener {
     *             override fun onAdLoaded() { rewardedVideoAd?.showRewardVideoAd(activity) }
     *             override fun onAdFailedToLoad(errorCode: Int, errorMessage: String) {
     *                 listener.onAdFailedToShow(errorCode, "广告未就绪: $errorMessage")
     *             }
     *         })
     *     }
     * }
     * 
     * override fun isAdReady(): Boolean = isAdLoaded && rewardedVideoAd != null
     * 
     * override fun getProviderName(): String = "PANGLE"
     * 
     * override fun destroy() {
     *     rewardedVideoAd = null
     *     ttAdNative = null
     *     loadListener = null
     *     showListener = null
     *     isAdLoaded = false
     *     isLoading = false
     * }
     */
}