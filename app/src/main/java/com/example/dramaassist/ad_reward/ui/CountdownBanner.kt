package com.example.dramaassist.ad_reward.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.dramaassist.R
import com.example.dramaassist.ad_reward.AdRewardManager
import com.example.dramaassist.ad_reward.RewardState

/**
 * 主界面顶部跳过权限横幅（核心入口）
 * 统一展示：解锁态/临时畅用/锁定态/加载态/不可用态
 * 全幅可点击，点击触发激励视频广告
 */
class CountdownBanner @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private var tvCountdown: TextView? = null
    private var tvAction: TextView? = null
    private var backgroundDrawable: GradientDrawable? = null
    private var manager: AdRewardManager? = null
    private var clickListener: (() -> Unit)? = null

    init {
        orientation = HORIZONTAL
        gravity = android.view.Gravity.CENTER_VERTICAL
        LayoutInflater.from(context).inflate(R.layout.view_countdown_banner, this, true)

        tvCountdown = findViewById(R.id.tvCountdownText)
        tvAction = findViewById(R.id.tvCountdownAction)

        // 创建圆角背景（12dp），初始色稍后由 updateView 设置
        backgroundDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setCornerRadius((12 * resources.displayMetrics.density).toFloat())
            setColor(ContextCompat.getColor(context, R.color.colorSurface))
        }
        background = backgroundDrawable

        // 整幅可点击
        isClickable = true
        setOnClickListener { clickListener?.invoke() }
        tvAction?.setOnClickListener { clickListener?.invoke() }
    }

    /** 绑定管理器并开始监听状态变化 */
    fun bind(manager: AdRewardManager, onClick: () -> Unit) {
        this.manager = manager
        this.clickListener = onClick

        manager.registerStateListener(object : AdRewardManager.OnStateChangeListener {
            override fun onStateChanged(state: RewardState) {
                updateView(state)
            }
        })
        // 初始状态
        updateView(manager.getCurrentState())
    }

    /** 解绑（Activity onDestroy 调用） */
    fun unbind() {
        manager?.unregisterStateListener(object : AdRewardManager.OnStateChangeListener {
            override fun onStateChanged(state: RewardState) {
                updateView(state)
            }
        })
        manager = null
        clickListener = null
    }

    private fun updateView(state: RewardState) {
        when (state) {
            is RewardState.Unlocked -> {
                // 解锁态：浅绿背景，深色文字
                backgroundDrawable?.setColor(Color.parseColor("#E8F5E9")) // 浅绿 #E8F5E9
                tvCountdown?.text = context.getString(R.string.skip_perm_unlocked, state.remainingMs.formatDuration())
                tvCountdown?.setTextColor(ContextCompat.getColor(context, R.color.colorTextPrimary))
                val watched = state.adWatchCount.coerceAtMost(2)
                tvAction?.text = if (watched >= 2) {
                    context.getString(R.string.skip_perm_unlocked_full)
                } else {
                    context.getString(R.string.skip_perm_unlocked_progress, watched)
                }
                tvAction?.setTextColor(ContextCompat.getColor(context, R.color.colorSuccess))
                tvAction?.visibility = VISIBLE
                alpha = 1f
            }
            is RewardState.TempPass -> {
                // 临时态：浅橙背景，深色文字
                backgroundDrawable?.setColor(Color.parseColor("#FFF3E0")) // 浅橙 #FFF3E0
                tvCountdown?.text = context.getString(R.string.skip_perm_temp_pass, state.remainingMs.formatDuration())
                tvCountdown?.setTextColor(ContextCompat.getColor(context, R.color.colorTextPrimary))
                tvAction?.text = context.getString(R.string.skip_perm_temp_pass_action)
                tvAction?.setTextColor(ContextCompat.getColor(context, R.color.colorPrimary))
                tvAction?.visibility = VISIBLE
                alpha = 1f
            }
            is RewardState.Locked -> {
                // 锁定态：品牌紫背景，白字
                backgroundDrawable?.setColor(ContextCompat.getColor(context, R.color.colorPrimary))
                tvCountdown?.text = context.getString(R.string.skip_perm_locked)
                tvCountdown?.setTextColor(Color.WHITE)
                tvAction?.text = context.getString(R.string.skip_perm_locked_action)
                tvAction?.setTextColor(Color.WHITE)
                tvAction?.background = null
                tvAction?.visibility = VISIBLE
                alpha = 1f
            }
            is RewardState.Loading -> {
                // 加载态：浅灰背景，半透明
                backgroundDrawable?.setColor(Color.parseColor("#EEEEEE")) // 浅灰
                tvCountdown?.text = context.getString(R.string.skip_perm_loading)
                tvCountdown?.setTextColor(ContextCompat.getColor(context, R.color.colorTextSecondary))
                tvAction?.visibility = GONE
                alpha = 0.6f
            }
            is RewardState.Unavailable -> {
                // 不可用态：浅红背景
                backgroundDrawable?.setColor(Color.parseColor("#FFEBEE")) // 浅红 #FFEBEE
                tvCountdown?.text = context.getString(R.string.skip_perm_unavailable)
                tvCountdown?.setTextColor(ContextCompat.getColor(context, R.color.colorError))
                tvAction?.text = context.getString(R.string.skip_perm_retry)
                tvAction?.setTextColor(ContextCompat.getColor(context, R.color.colorPrimary))
                tvAction?.background = null
                tvAction?.visibility = VISIBLE
                alpha = 1f
            }
        }
    }

    private fun Long.formatDuration(): String {
        val hours = this / (1000 * 60 * 60)
        val minutes = (this % (1000 * 60 * 60)) / (1000 * 60)
        return "${hours}h ${minutes}m"
    }

    private val Int.dp: Int
        get() = (this * resources.displayMetrics.density).toInt()
}