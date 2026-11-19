package com.example.dramaassist.ad_reward.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.CountDownTimer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import com.example.dramaassist.R
import com.example.dramaassist.ad_reward.AdRewardManager
import com.example.dramaassist.LogCollector

/**
 * 「看广告免费用 24h」引导弹窗
 * Material3 风格，支持倒计时自动关闭、加载中状态、错误重试
 */
class RewardAdDialog private constructor(
    private val activity: Activity,
    private val manager: AdRewardManager,
    private val onDismiss: (Boolean) -> Unit
) {

    private var dialog: AlertDialog? = null
    private var dismissTimer: CountDownTimer? = null
    private var isLoading = false

    companion object {
        /** 显示弹窗 */
        fun show(activity: Activity, onDismiss: (Boolean) -> Unit) {
            val manager = AdRewardManager.getInstance() ?: return
            RewardAdDialog(activity, manager, onDismiss).show()
        }
    }

    private fun show() {
        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_reward_ad, null)
        val tvTitle = view.findViewById<TextView>(R.id.tvRewardTitle)
        val tvDesc = view.findViewById<TextView>(R.id.tvRewardDesc)
        val btnWatch = view.findViewById<Button>(R.id.btnWatchAd)
        val pbLoading = view.findViewById<ProgressBar>(R.id.pbRewardLoading)
        val tvCountdown = view.findViewById<TextView>(R.id.tvRewardCountdown)

        dialog = AlertDialog.Builder(activity)
            .setView(view)
            .setCancelable(false)
            .create()

        dialog?.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog?.show()

        // 设置文案
        tvTitle.text = activity.getString(R.string.reward_ad_title)
        tvDesc.text = activity.getString(R.string.reward_ad_desc, "24")

        // 倒计时自动关闭（30 秒）
        dismissTimer = object : CountDownTimer(30_000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                tvCountdown.text = activity.getString(R.string.reward_ad_auto_dismiss, millisUntilFinished / 1000)
            }
            override fun onFinish() {
                dismiss(false)
            }
        }.start()

        btnWatch.setOnClickListener {
            if (isLoading) return@setOnClickListener
            startWatchAd(btnWatch, pbLoading, tvCountdown)
        }
    }

    private fun startWatchAd(btnWatch: Button, pbLoading: ProgressBar, tvCountdown: TextView) {
        isLoading = true
        btnWatch.visibility = View.GONE
        pbLoading.visibility = View.VISIBLE
        tvCountdown.visibility = View.GONE
        dismissTimer?.cancel()

        manager.showRewardedAd(activity) { success ->
            activity.runOnUiThread {
                isLoading = false
                if (success) {
                    LogCollector.add("[RewardAdDialog] 广告观看成功，奖励已发放")
                    dismiss(true)
                } else {
                    LogCollector.add("[RewardAdDialog] 广告观看失败/用户关闭")
                    btnWatch.visibility = View.VISIBLE
                    pbLoading.visibility = View.GONE
                    tvCountdown.visibility = View.VISIBLE
                    btnWatch.text = activity.getString(R.string.reward_ad_retry)
                    // 重新开始 30 秒倒计时
                    dismissTimer = object : CountDownTimer(30_000, 1000) {
                        override fun onTick(millisUntilFinished: Long) {
                            tvCountdown.text = activity.getString(R.string.reward_ad_auto_dismiss, millisUntilFinished / 1000)
                        }
                        override fun onFinish() {
                            dismiss(false)
                        }
                    }.start()
                }
            }
        }
    }

    private fun dismiss(success: Boolean) {
        dismissTimer?.cancel()
        dialog?.dismiss()
        onDismiss(success)
    }
}