package com.example.dramaassist.ad_reward.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.SpannableString
import android.text.method.LinkMovementMethod
import android.text.style.ClickableSpan
import android.text.style.UnderlineSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import com.example.dramaassist.R
import com.example.dramaassist.ad_reward.ConsentManager

/**
 * 首启隐私协议授权弹窗
 * 必须用户点击「同意」后才初始化广告 SDK
 * 包含《隐私政策》《用户协议》可点击链接
 */
class PrivacyConsentDialog private constructor(
    private val activity: Activity,
    private val onResult: (Boolean) -> Unit
) {

    private var dialog: AlertDialog? = null

    companion object {
        /** 显示隐私协议弹窗（若已同意则直接回调 true） */
        fun showIfNeeded(activity: Activity, onResult: (Boolean) -> Unit) {
            if (ConsentManager.hasConsented(activity)) {
                onResult(true)
                return
            }
            PrivacyConsentDialog(activity, onResult).show()
        }
    }

    private fun show() {
        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_privacy_consent, null)
        val tvTitle = view.findViewById<TextView>(R.id.tvPrivacyTitle)
        val tvContent = view.findViewById<TextView>(R.id.tvPrivacyContent)
        val btnAgree = view.findViewById<Button>(R.id.btnPrivacyAgree)
        val btnDisagree = view.findViewById<Button>(R.id.btnPrivacyDisagree)

        dialog = AlertDialog.Builder(activity)
            .setView(view)
            .setCancelable(false)
            .create()

        dialog?.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog?.show()

        // 设置可点击的超链接文本
        setupClickableText(tvContent)

        btnAgree.setOnClickListener {
            ConsentManager.setConsented(activity, true)
            dialog?.dismiss()
            onResult(true)
        }

        btnDisagree.setOnClickListener {
            // 不同意：仅允许基础功能，不初始化广告 SDK
            ConsentManager.setConsented(activity, false)
            dialog?.dismiss()
            onResult(false)
        }
    }

    private fun setupClickableText(textView: TextView) {
        val privacyPolicyText = activity.getString(R.string.privacy_policy_link)
        val userAgreementText = activity.getString(R.string.user_agreement_link)
        val fullText = activity.getString(R.string.privacy_consent_content, privacyPolicyText, userAgreementText)

        val spannable = SpannableString(fullText)

        // 《隐私政策》链接
        val privacyStart = fullText.indexOf(privacyPolicyText)
        if (privacyStart >= 0) {
            val privacyEnd = privacyStart + privacyPolicyText.length
            spannable.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) {
                    openUrl(activity.getString(R.string.url_privacy_policy))
                }
            }, privacyStart, privacyEnd, 0)
            spannable.setSpan(UnderlineSpan(), privacyStart, privacyEnd, 0)
        }

        // 《用户协议》链接
        val agreementStart = fullText.indexOf(userAgreementText)
        if (agreementStart >= 0) {
            val agreementEnd = agreementStart + userAgreementText.length
            spannable.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) {
                    openUrl(activity.getString(R.string.url_user_agreement))
                }
            }, agreementStart, agreementEnd, 0)
            spannable.setSpan(UnderlineSpan(), agreementStart, agreementEnd, 0)
        }

        textView.text = spannable
        textView.movementMethod = LinkMovementMethod.getInstance()
    }

    private fun openUrl(url: String) {
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
            activity.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}