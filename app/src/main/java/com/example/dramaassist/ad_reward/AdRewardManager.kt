package com.example.dramaassist.ad_reward

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.dramaassist.LogCollector
import com.example.dramaassist.SecureKeys
import com.example.dramaassist.SecureStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 广告奖励管理器（单例）
 * 简化规则：
 * - 看第 1 个广告 → 解锁 12 小时
 * - 看第 2 个广告 → 再解锁 12 小时（累计 24 小时）
 * - 解锁过期后自动重置，可再次观看广告
 * - 广告加载/展示失败 → 给 1 小时临时通行（降级）
 */
class AdRewardManager private constructor(
    private val context: Context,
    private val config: AdConfig
) {

    private val TAG = "AdRewardManager"
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.IO)
    private var countdownJob: Job? = null

    private val provider: AdProvider = AdProviderFactory.getProvider(context, config)
    private var showListener: AdProvider.ShowListener? = null
    private var isInitialized = false
    private var retryCount = 0
    private var currentActivity: android.app.Activity? = null

    // 状态变更监听器（UI 更新用）
    private var stateChangeListeners = mutableSetOf<OnStateChangeListener>()

    interface OnStateChangeListener {
        fun onStateChanged(state: RewardState)
    }

    companion object {
        @Volatile private var INSTANCE: AdRewardManager? = null
        private val LOCK = Any()

        /** 获取单例（需先 init） */
        fun getInstance(): AdRewardManager? = INSTANCE

        /** 初始化单例（Application.onCreate 或 MainActivity.onCreate 调用） */
        fun init(context: Context, config: AdConfig = AdConfig.DEFAULT): AdRewardManager {
            synchronized(LOCK) {
                if (INSTANCE == null) {
                    INSTANCE = AdRewardManager(context.applicationContext, config)
                }
                return INSTANCE!!
            }
        }

        /** 销毁单例（测试/进程重启用） */
        fun destroy() {
            synchronized(LOCK) {
                INSTANCE?.destroy()
                INSTANCE = null
            }
        }
    }

    init {
        LogCollector.add("[AdRewardManager] 创建实例，配置: ${provider.getProviderName()}")
    }

    /** 完整初始化：隐私合规 -> SDK 初始化 -> 预加载广告 -> 启动倒计时 */
    fun initialize(onReady: (Boolean) -> Unit = {}) {
        if (isInitialized) {
            onReady(true)
            return
        }

        // 1. 检查隐私授权
        if (!ConsentManager.hasConsented(context)) {
            LogCollector.add("[AdRewardManager] 隐私协议未同意，跳过广告 SDK 初始化")
            onReady(false)
            return
        }

        // 2. 初始化广告 SDK
        provider.initialize(context, config)

        // 3. 预加载第一条广告
        provider.loadRewardedAd(object : AdProvider.LoadListener {
            override fun onAdLoaded() {
                LogCollector.add("[AdRewardManager] 首条广告预加载成功")
                retryCount = 0
                isInitialized = true
                startCountdown()
                onReady(true)
            }
            override fun onAdFailedToLoad(errorCode: Int, errorMessage: String) {
                LogCollector.add("[AdRewardManager] 首条广告预加载失败: $errorCode - $errorMessage")
                handleLoadFailure(errorCode, errorMessage)
                onReady(false)
            }
        })
    }

    /** Service 调用：检查是否允许执行自动化动作 */
    fun checkAccess(): AccessResult {
        val state = getCurrentState()
        return when (state) {
            is RewardState.Unlocked -> AccessResult.GRANTED
            is RewardState.TempPass -> AccessResult.TEMP_PASS_GRANTED
            is RewardState.Locked -> if (provider.isAdReady()) AccessResult.SHOW_AD else AccessResult.DENIED
            is RewardState.Loading -> AccessResult.DENIED
            is RewardState.Unavailable -> AccessResult.DENIED
        }
    }

    /** 判断当前是否为锁定态（UI 开关置灰用） */
    fun isLockedState(): Boolean {
        val state = getCurrentState()
        return state is RewardState.Locked || state is RewardState.Unavailable
    }

    /** 广告是否已准备好可展示 */
    fun isAdReady(): Boolean = provider.isAdReady()

    /** 获取当前奖励状态（UI 显示用） */
    fun getCurrentState(): RewardState {
        val now = System.currentTimeMillis()
        val unlockExpiry = SecureStorage.getLong(context, SecureKeys.UNLOCK_EXPIRY, 0L)
        val tempPassExpiry = SecureStorage.getLong(context, SecureKeys.TEMP_PASS_EXPIRY, 0L)

        return when {
            unlockExpiry > now -> RewardState.Unlocked(unlockExpiry - now, getAdWatchCount())
            tempPassExpiry > now -> RewardState.TempPass(tempPassExpiry - now)
            isInitialized && provider.isAdReady() -> RewardState.Locked
            isInitialized -> RewardState.Loading
            else -> RewardState.Unavailable
        }
    }

    /** 获取当前周期已观看广告数（0/1/2） */
    fun getAdWatchCount(): Int {
        val now = System.currentTimeMillis()
        val unlockExpiry = SecureStorage.getLong(context, SecureKeys.UNLOCK_EXPIRY, 0L)
        // 如果解锁已过期，自动重置计数
        if (unlockExpiry <= now) {
            resetAdWatchCountIfNeeded()
            return 0
        }
        return SecureStorage.getInt(context, SecureKeys.AD_WATCH_COUNT, 0)
    }

    /** 显示激励视频广告（旧入口，保留兼容） */
    fun showRewardedAd(activity: Activity, onResult: (Boolean) -> Unit) {
        currentActivity = activity
        val state = getCurrentState()
        if (state is RewardState.Unlocked || state is RewardState.TempPass) {
            onResult(true) // 已解锁，直接返回成功
            return
        }

        showListener = object : AdProvider.ShowListener {
            override fun onAdShown() {
                notifyStateChanged(RewardState.Loading)
            }
            override fun onAdClicked() {}
            override fun onAdDismissed() {
                notifyStateChanged(getCurrentState())
            }
            override fun onAdFailedToShow(errorCode: Int, errorMessage: String) {
                LogCollector.add("[AdRewardManager] 广告展示失败: $errorCode - $errorMessage")
                handleShowFailure(errorCode, errorMessage)
                notifyStateChanged(getCurrentState())
                onResult(false)
            }
            override fun onRewardEarned() {
                grantUnlockByWatchCount()
                notifyStateChanged(getCurrentState())
                onResult(true)
            }
        }

        notifyStateChanged(RewardState.Loading)
        provider.showRewardedAd(activity, showListener!!)
    }

    /** 手动触发广告加载 */
    fun loadAdManually(onResult: (Boolean) -> Unit) {
        provider.loadRewardedAd(object : AdProvider.LoadListener {
            override fun onAdLoaded() {
                retryCount = 0
                notifyStateChanged(getCurrentState())
                onResult(true)
            }
            override fun onAdFailedToLoad(errorCode: Int, errorMessage: String) {
                handleLoadFailure(errorCode, errorMessage)
                notifyStateChanged(getCurrentState())
                onResult(false)
            }
        })
    }

    /**
     * 尝试通过看广告解锁（供锁定态下点击开关调用）
     * 成功 → grantUnlockByWatchCount() 给 12h/24h 长期解锁
     * 失败 → grantTempPass() 给/续期 1h 临时通行证
     */
    fun tryUnlockByAd(activity: Activity, callback: (Boolean) -> Unit) {
        currentActivity = activity
        val state = getCurrentState()
        // 已解锁态直接返回成功
        if (state is RewardState.Unlocked || state is RewardState.TempPass) {
            callback(true)
            return
        }

        var rewardEarned = false

        // 统一展示回调
        showListener = object : AdProvider.ShowListener {
            override fun onAdShown() {
                notifyStateChanged(RewardState.Loading)
            }
            override fun onAdClicked() {}
            override fun onAdDismissed() {
                // 广告关闭时，若未获得奖励则视为失败
                if (!rewardEarned) {
                    handleShowFailure(-1, "用户关闭广告未获得奖励")
                }
                notifyStateChanged(getCurrentState())
            }
            override fun onAdFailedToShow(errorCode: Int, errorMessage: String) {
                LogCollector.add("[AdRewardManager] tryUnlockByAd 广告展示失败: $errorCode - $errorMessage")
                handleShowFailure(errorCode, errorMessage)
                notifyStateChanged(getCurrentState())
                callback(false)
            }
            override fun onRewardEarned() {
                rewardEarned = true
                grantUnlockByWatchCount()
                notifyStateChanged(getCurrentState())
                callback(true)
            }
        }

        notifyStateChanged(RewardState.Loading)

        // 广告是否已准备好
        if (provider.isAdReady()) {
            provider.showRewardedAd(activity, showListener!!)
        } else {
            // 先加载再展示
            provider.loadRewardedAd(object : AdProvider.LoadListener {
                override fun onAdLoaded() {
                    retryCount = 0
                    provider.showRewardedAd(activity, showListener!!)
                }
                override fun onAdFailedToLoad(errorCode: Int, errorMessage: String) {
                    LogCollector.add("[AdRewardManager] tryUnlockByAd 广告加载失败: $errorCode - $errorMessage")
                    handleLoadFailure(errorCode, errorMessage)
                    notifyStateChanged(getCurrentState())
                    callback(false)
                }
            })
        }
    }

    /** 注册状态变更监听 */
    fun registerStateListener(listener: OnStateChangeListener) {
        stateChangeListeners.add(listener)
        listener.onStateChanged(getCurrentState())
    }

    /** 注销状态变更监听 */
    fun unregisterStateListener(listener: OnStateChangeListener) {
        stateChangeListeners.remove(listener)
    }

    private fun notifyStateChanged(state: RewardState) {
        for (listener in stateChangeListeners) {
            try {
                listener.onStateChanged(state)
            } catch (e: Exception) {
                Log.e(TAG, "State listener error", e)
            }
        }
    }

    /** 根据已观看次数发放解锁奖励 */
    private fun grantUnlockByWatchCount() {
        val currentCount = getAdWatchCount()
        val newCount = currentCount + 1
        val hoursToAdd = if (newCount == 1) 12 else 12 // 第1次12h，第2次再加12h
        val durationMs = hoursToAdd * 60 * 60 * 1000L

        val now = System.currentTimeMillis()
        val existingExpiry = SecureStorage.getLong(context, SecureKeys.UNLOCK_EXPIRY, 0L)
        val newExpiry = if (existingExpiry > now) existingExpiry + durationMs else now + durationMs

        SecureStorage.putLong(context, SecureKeys.UNLOCK_EXPIRY, newExpiry)
        SecureStorage.putInt(context, SecureKeys.AD_WATCH_COUNT, newCount)
        SecureStorage.putLong(context, SecureKeys.TOTAL_REWARDS_EARNED,
            SecureStorage.getLong(context, SecureKeys.TOTAL_REWARDS_EARNED, 0L) + 1)

        LogCollector.add("[AdRewardManager] 第 $newCount 次观看广告，增加 ${hoursToAdd}h，解锁至: ${formatTime(newExpiry)}")
        startCountdown()
    }

    /** 解锁过期后自动重置观看计数 */
    private fun resetAdWatchCountIfNeeded() {
        val now = System.currentTimeMillis()
        val unlockExpiry = SecureStorage.getLong(context, SecureKeys.UNLOCK_EXPIRY, 0L)
        if (unlockExpiry <= now) {
            val currentCount = SecureStorage.getInt(context, SecureKeys.AD_WATCH_COUNT, 0)
            if (currentCount > 0) {
                SecureStorage.putInt(context, SecureKeys.AD_WATCH_COUNT, 0)
                LogCollector.add("[AdRewardManager] 解锁过期，重置广告观看计数")
            }
        }
    }

    /** 发放临时通行（广告加载/展示失败降级）
     * 叠加逻辑：若已有临时通行未过期，在原剩余时间基础上追加；否则从当前时间起算 */
    private fun grantTempPass() {
        val now = System.currentTimeMillis()
        val existingExpiry = SecureStorage.getLong(context, SecureKeys.TEMP_PASS_EXPIRY, 0L)
        val remainingMs = if (existingExpiry > now) existingExpiry - now else 0L
        val newExpiry = now + remainingMs + config.tempPassDurationMs
        SecureStorage.putLong(context, SecureKeys.TEMP_PASS_EXPIRY, newExpiry)
        val totalHours = (newExpiry - now) / (1000 * 60 * 60)
        LogCollector.add("[AdRewardManager] 发放/续期临时通行，总计 ${totalHours}h，至: ${formatTime(newExpiry)}")
        startCountdown()
    }

    /** 处理广告加载失败：重试 + 降级 */
    private fun handleLoadFailure(errorCode: Int, errorMessage: String) {
        retryCount++
        if (retryCount < config.maxRetryCount) {
            LogCollector.add("[AdRewardManager] 广告加载失败，${config.retryIntervalMs / 1000}s 后重试 ($retryCount/${config.maxRetryCount})")
            handler.postDelayed({
                provider.loadRewardedAd(object : AdProvider.LoadListener {
                    override fun onAdLoaded() {
                        retryCount = 0
                        notifyStateChanged(getCurrentState())
                    }
                    override fun onAdFailedToLoad(errorCode: Int, errorMessage: String) {
                        handleLoadFailure(errorCode, errorMessage)
                    }
                })
            }, config.retryIntervalMs)
        } else {
            LogCollector.add("[AdRewardManager] 广告加载重试耗尽，发放临时通行")
            grantTempPass()
            retryCount = 0
        }
    }

    /** 处理广告展示失败：降级 */
    private fun handleShowFailure(errorCode: Int, errorMessage: String) {
        grantTempPass()
    }

    /** 启动倒计时协程（每秒更新 UI） */
    private fun startCountdown() {
        countdownJob?.cancel()
        countdownJob = scope.launch {
            while (true) {
                val state = getCurrentState()
                if (state is RewardState.Unlocked || state is RewardState.TempPass) {
                    notifyStateChanged(state)
                    kotlinx.coroutines.delay(1000)
                } else {
                    // 已过期，检查是否需要重置计数
                    resetAdWatchCountIfNeeded()
                    notifyStateChanged(getCurrentState())
                    break
                }
            }
        }
    }

    /** 格式化时间戳为可读字符串 */
    private fun formatTime(ts: Long): String {
        return java.text.SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(java.util.Date(ts))
    }

    /** 销毁资源 */
    fun destroy() {
        countdownJob?.cancel()
        val job = scope.coroutineContext[Job]
        job?.cancel()
        provider.destroy()
        stateChangeListeners.clear()
        showListener = null
        isInitialized = false
        LogCollector.add("[AdRewardManager] 已销毁")
    }

    /** 获取提供商名称 */
    fun getProviderName(): String = provider.getProviderName()

    /** 获取配置 */
    fun getConfig(): AdConfig = config

    /** 当前奖励状态（只读，供 UI 直接读取） */
    val state: RewardState
        get() = getCurrentState()

    /** 重置观看广告计数（每日自然日 00:00 调用） */
    fun resetAdWatchCount() {
        SecureStorage.putInt(context, SecureKeys.AD_WATCH_COUNT, 0)
        LogCollector.add("[AdRewardManager] 观看广告计数已重置为 0")
    }
}