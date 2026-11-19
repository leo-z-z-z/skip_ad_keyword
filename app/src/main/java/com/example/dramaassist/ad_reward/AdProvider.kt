package com.example.dramaassist.ad_reward

import android.app.Activity
import android.content.Context

/**
 * 广告提供商接口，支持多广告 SDK 热插拔
 * 国内：穿山甲 | 海外：AdMob + MAX 聚合
 */
interface AdProvider {

    /** 初始化广告 SDK */
    fun initialize(context: Context, config: AdConfig)

    /** 预加载激励视频广告 */
    fun loadRewardedAd(listener: LoadListener)

    /** 展示激励视频广告 */
    fun showRewardedAd(activity: Activity, listener: ShowListener)

    /** 广告是否已就绪可展示 */
    fun isAdReady(): Boolean

    /** 提供商标识：PANGLE / ADMOB_MAX */
    fun getProviderName(): String

    /** 释放资源 */
    fun destroy()

    interface LoadListener {
        fun onAdLoaded()
        fun onAdFailedToLoad(errorCode: Int, errorMessage: String)
    }

    interface ShowListener {
        fun onAdShown()
        fun onAdClicked()
        fun onAdDismissed()
        fun onAdFailedToShow(errorCode: Int, errorMessage: String)
        /** 用户完整观看并获得奖励 */
        fun onRewardEarned()
    }
}