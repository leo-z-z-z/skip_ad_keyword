package com.example.dramaassist.ad_reward

import android.os.Parcel
import android.os.Parcelable
import kotlinx.serialization.Serializable

/**
 * 广告配置数据类（可远程下发、本地兜底）
 * 包含双套广告位 ID 与业务参数
 * 简化奖励规则：第 1 个广告 = 12 小时，第 2 个广告 = 累计 24 小时
 */
@Serializable
data class AdConfig(
    /** 临时通行时长（毫秒），广告加载/展示失败降级时给予，默认 1 小时 */
    val tempPassDurationMs: Long = 1 * 60 * 60 * 1000L,

    /** 最大重试次数 */
    val maxRetryCount: Int = 3,

    /** 重试间隔（毫秒） */
    val retryIntervalMs: Long = 30 * 1000L,

    // ===== 国内（穿山甲）广告位 =====
    /** 穿山甲 App ID */
    val pangleAppId: String = "YOUR_PANGLE_APP_ID",

    /** 穿山甲 激励视频 广告位 ID (Code ID) */
    val pangleRewardSlotId: String = "YOUR_PANGLE_REWARD_SLOT_ID",

    // ===== 海外（AdMob + MAX）广告位 =====
    /** AdMob App ID */
    val admobAppId: String = "YOUR_ADMOB_APP_ID",

    /** AdMob 激励视频 广告单元 ID */
    val admobRewardUnitId: String = "YOUR_ADMOB_REWARD_UNIT_ID",

    /** MAX SDK Key */
    val maxSdkKey: String = "YOUR_MAX_SDK_KEY",

    /** MAX 中介下的 AdMob 广告单元 ID（可与 admobRewardUnitId 相同） */
    val maxAdmobUnitId: String = "YOUR_MAX_ADMOB_UNIT_ID",

    /** 是否启用测试模式（使用测试广告位 ID） */
    val testMode: Boolean = false
) : Parcelable {

    constructor(parcel: Parcel) : this(
        tempPassDurationMs = parcel.readLong(),
        maxRetryCount = parcel.readInt(),
        retryIntervalMs = parcel.readLong(),
        pangleAppId = parcel.readString() ?: "",
        pangleRewardSlotId = parcel.readString() ?: "",
        admobAppId = parcel.readString() ?: "",
        admobRewardUnitId = parcel.readString() ?: "",
        maxSdkKey = parcel.readString() ?: "",
        maxAdmobUnitId = parcel.readString() ?: "",
        testMode = parcel.readByte() != 0.toByte()
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeLong(tempPassDurationMs)
        parcel.writeInt(maxRetryCount)
        parcel.writeLong(retryIntervalMs)
        parcel.writeString(pangleAppId)
        parcel.writeString(pangleRewardSlotId)
        parcel.writeString(admobAppId)
        parcel.writeString(admobRewardUnitId)
        parcel.writeString(maxSdkKey)
        parcel.writeString(maxAdmobUnitId)
        parcel.writeByte(if (testMode) 1 else 0)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<AdConfig> = object : Parcelable.Creator<AdConfig> {
            override fun createFromParcel(parcel: Parcel): AdConfig = AdConfig(parcel)
            override fun newArray(size: Int): Array<AdConfig?> = arrayOfNulls(size)
        }

        /** 默认配置（需替换为真实广告位 ID） */
        val DEFAULT = AdConfig()
    }
}