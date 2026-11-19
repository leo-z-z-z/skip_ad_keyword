package com.example.dramaassist.ad_reward

import android.content.Context
import android.content.SharedPreferences
import com.example.dramaassist.SecureKeys
import com.example.dramaassist.SecureStorage

/**
 * 隐私合规管理器
 * 国内：个人信息保护法/《隐私政策》弹窗授权
 * 海外：GDPR (EU) / CCPA (California) / Google EU User Consent Policy
 * 策略：统一弹窗，记录同意版本与时间，不同意则不初始化广告 SDK
 */
object ConsentManager {

    private const val PREFS_NAME = "consent_prefs"
    private const val KEY_CONSENTED = "consented"
    private const val KEY_CONSENT_VERSION = "consent_version"
    private const val KEY_CONSENT_TIMESTAMP = "consent_timestamp"
    private const val KEY_GDPR_APPLIES = "gdpr_applies"
    private const val KEY_CCPA_APPLIES = "ccpa_applies"
    private const val KEY_TCF_STRING = "tcf_string" // IAB TCF v2.0 同意字符串（可选）

    /** 当前隐私协议版本（更新协议时递增，强制用户重新同意） */
    const val CURRENT_CONSENT_VERSION = 1

    /** 检查是否已同意当前版本隐私协议 */
    fun hasConsented(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val version = prefs.getInt(KEY_CONSENT_VERSION, 0)
        val consented = prefs.getBoolean(KEY_CONSENTED, false)
        return consented && version >= CURRENT_CONSENT_VERSION
    }

    /** 记录用户同意 */
    fun setConsented(context: Context, consented: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        prefs.putBoolean(KEY_CONSENTED, consented)
        prefs.putInt(KEY_CONSENT_VERSION, CURRENT_CONSENT_VERSION)
        prefs.putLong(KEY_CONSENT_TIMESTAMP, System.currentTimeMillis())
        prefs.apply()

        // 同步到加密存储（Service 读取用）
        SecureStorage.putBoolean(context, SecureKeys.PRIVACY_CONSENTED, consented)
        SecureStorage.putLong(context, SecureKeys.PRIVACY_CONSENT_VERSION, CURRENT_CONSENT_VERSION.toLong())

        // 通知广告 SDK（AdMob/MAX 需要设置同意状态）
        if (consented) {
            applyConsentToAdSdks(context, true)
        }
    }

    /** 重置同意状态（用户点击「撤回授权」/ 协议版本更新） */
    fun resetConsent(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        prefs.putBoolean(KEY_CONSENTED, false)
        prefs.putInt(KEY_CONSENT_VERSION, 0)
        prefs.remove(KEY_CONSENT_TIMESTAMP)
        prefs.apply()

        SecureStorage.putBoolean(context, SecureKeys.PRIVACY_CONSENTED, false)
        SecureStorage.putLong(context, SecureKeys.PRIVACY_CONSENT_VERSION, 0)

        applyConsentToAdSdks(context, false)
    }

    /** 获取同意状态详情（设置页显示用） */
    fun getConsentInfo(context: Context): ConsentInfo {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ConsentInfo(
            consented = prefs.getBoolean(KEY_CONSENTED, false),
            version = prefs.getInt(KEY_CONSENT_VERSION, 0),
            timestamp = prefs.getLong(KEY_CONSENT_TIMESTAMP, 0L),
            gdprApplies = prefs.getBoolean(KEY_GDPR_APPLIES, false),
            ccpaApplies = prefs.getBoolean(KEY_CCPA_APPLIES, false)
        )
    }

    /** 检测是否适用 GDPR（欧盟用户） */
    fun checkGdprApplies(context: Context): Boolean {
        // 简化版：通过时区/语言粗略判断，实际应用可接入 Google UMP / Didomi 等 CMP
        val locale = java.util.Locale.getDefault()
        val euCountries = setOf("AT","BE","BG","HR","CY","CZ","DK","EE","FI","FR","DE","GR","HU","IE","IT","LV","LT","LU","MT","NL","PL","PT","RO","SK","SI","ES","SE")
        return euCountries.contains(locale.country.uppercase())
    }

    /** 检测是否适用 CCPA（加州用户） */
    fun checkCcpaApplies(context: Context): Boolean {
        // 简化版：无法准确判断，默认 false，实际可接入 CMP
        return false
    }

    /** 将同意状态同步给广告 SDK */
    private fun applyConsentToAdSdks(context: Context, consented: Boolean) {
        // AdMob: MobileAds.getRequestConfiguration().toBuilder().setTagForChildDirectedTreatment(...).build()
        // MAX: AppLovinSdk.getInstance(context).setHasUserConsent(consented)
        // 穿山甲: TTAdSdk.setGDPRConsent(consented ? 1 : 0)
        // 此处留作扩展，实际接入时按各 SDK 文档实现
    }

    /** 同意信息数据类 */
    data class ConsentInfo(
        val consented: Boolean,
        val version: Int,
        val timestamp: Long,
        val gdprApplies: Boolean,
        val ccpaApplies: Boolean
    )
}