package com.example.dramaassist.ad_reward

import android.content.Context
import com.example.dramaassist.LogCollector

/**
 * 许可证管理器（预留接口，暂不实现付费逻辑）
 * 后续可扩展：激活码验证、永久去广告、高级功能解锁
 * 当前版本：所有功能免费（看广告解锁），此类仅提供接口定义
 */
object LicenseManager {

    /** 许可证状态 */
    enum class LicenseStatus {
        FREE_AD_SUPPORTED,    // 免费广告版（当前状态）
        TRIAL,                // 试用期（预留）
        ACTIVATED_PERMANENT,  // 永久激活（预留）
        ACTIVATED_SUBSCRIPTION, // 订阅激活（预留）
        EXPIRED               // 过期（预留）
    }

    /** 激活结果 */
    sealed class ActivationResult {
        data class Success(val status: LicenseStatus) : ActivationResult()
        data class Failure(val reason: String) : ActivationResult()
    }

    /** 访问检查结果（Service 拦截用） */
    enum class LicenseAccess {
        GRANTED,        // 允许（已激活或免费版）
        SHOW_AD,        // 需看广告（免费版未解锁）
        TRIAL_EXPIRED,  // 试用过期（预留）
        NOT_ACTIVATED,  // 未激活（预留）
        EXPIRED         // 授权过期（预留）
    }

    private var currentStatus: LicenseStatus = LicenseStatus.FREE_AD_SUPPORTED

    /** 初始化（Application.onCreate 调用） */
    fun init(context: Context) {
        LogCollector.add("[LicenseManager] 初始化，当前模式: 免费广告版")
        // 后续可读取本地激活码、验证签名、设置 currentStatus
    }

    /** 获取当前许可证状态 */
    fun getStatus(): LicenseStatus = currentStatus

    /** 检查核心功能访问权限（Service 调用） */
    fun checkAccess(): LicenseAccess {
        return when (currentStatus) {
            LicenseStatus.FREE_AD_SUPPORTED -> LicenseAccess.SHOW_AD // 免费版需看广告
            LicenseStatus.ACTIVATED_PERMANENT, LicenseStatus.ACTIVATED_SUBSCRIPTION -> LicenseAccess.GRANTED
            LicenseStatus.TRIAL, LicenseStatus.EXPIRED -> LicenseAccess.TRIAL_EXPIRED
        }
    }

    /** 离线激活码验证（预留接口，当前抛出 NotImplementedError） */
    fun activateOffline(context: Context, activationCode: String): ActivationResult {
        LogCollector.add("[LicenseManager] activateOffline 调用（未实现）")
        throw NotImplementedError("离线激活码验证暂未实现，后续版本开放")
    }

    /** 在线激活验证（预留接口） */
    fun activateOnline(context: Context, activationCode: String): ActivationResult {
        LogCollector.add("[LicenseManager] activateOnline 调用（未实现）")
        throw NotImplementedError("在线激活验证暂未实现，后续版本开放")
    }

    /** 重置许可证（测试/注销用） */
    fun resetLicense(context: Context) {
        currentStatus = LicenseStatus.FREE_AD_SUPPORTED
        LogCollector.add("[LicenseManager] 许可证已重置为免费版")
    }

    /** 是否为付费用户（去广告/高级功能） */
    fun isPremium(): Boolean = currentStatus in setOf(LicenseStatus.ACTIVATED_PERMANENT, LicenseStatus.ACTIVATED_SUBSCRIPTION)

    /** 获取显示用状态文本 */
    fun getStatusText(context: Context): String = when (currentStatus) {
        LicenseStatus.FREE_AD_SUPPORTED -> "免费广告版"
        LicenseStatus.TRIAL -> "试用中"
        LicenseStatus.ACTIVATED_PERMANENT -> "永久授权"
        LicenseStatus.ACTIVATED_SUBSCRIPTION -> "订阅中"
        LicenseStatus.EXPIRED -> "已过期"
    }
}