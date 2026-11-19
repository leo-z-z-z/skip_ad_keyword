package com.example.dramaassist

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM 加密 SharedPreferences 封装
 * 密钥由 Android Keystore 生成并保护，不导出、不硬编码
 * 用于存储：解锁到期时间戳、临时通行到期、用户同意记录等敏感数据
 */
object SecureStorage {

    private const val PREFS_NAME = "drama_assist_secure_prefs"
    private const val KEY_ALIAS = "drama_assist_aes_key"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val AES_GCM_NOPADDING = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH = 128 // bits
    private const val IV_LENGTH = 12 // bytes (GCM 推荐 12 字节 IV)

    /** 初始化密钥（首次调用时生成） */
    private fun ensureKeyExists(context: Context) {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(false)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        }
    }

    private fun getCipher(mode: Int): Cipher {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val entry = keyStore.getEntry(KEY_ALIAS, null) as KeyStore.SecretKeyEntry
        val secretKey = entry.secretKey
        val cipher = Cipher.getInstance(AES_GCM_NOPADDING)
        if (mode == Cipher.ENCRYPT_MODE) {
            cipher.init(mode, secretKey)
        } else {
            // 解密时 IV 从数据中提取，这里先用占位初始化，实际在 decrypt 中重新 init
            cipher.init(mode, secretKey)
        }
        return cipher
    }

    /** 加密存储字符串值 */
    fun putString(context: Context, key: String, value: String?) {
        ensureKeyExists(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (value == null) {
            editor.remove(key)
        } else {
            val cipher = getCipher(Cipher.ENCRYPT_MODE)
            val iv = cipher.iv // GCM 自动生成 12 字节 IV
            val plainBytes = value.toByteArray()
            val cipherBytes = cipher.doFinal(plainBytes)
            // 存储格式：IV (12字节) + 密文 + GCM Tag (已包含在密文末尾)
            val combined = iv + cipherBytes
            editor.putString(key, Base64.encodeToString(combined, Base64.NO_WRAP))
        }
        editor.apply()
    }

    /** 读取并解密字符串值 */
    fun getString(context: Context, key: String, defaultValue: String = ""): String {
        ensureKeyExists(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val combinedB64 = prefs.getString(key, null) ?: return defaultValue
        try {
            val combined = Base64.decode(combinedB64, Base64.NO_WRAP)
            if (combined.size < IV_LENGTH) return defaultValue
            val iv = combined.copyOfRange(0, IV_LENGTH)
            val cipherText = combined.copyOfRange(IV_LENGTH, combined.size)
            val cipher = Cipher.getInstance(AES_GCM_NOPADDING)
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val entry = keyStore.getEntry(KEY_ALIAS, null) as KeyStore.SecretKeyEntry
            val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
            cipher.init(Cipher.DECRYPT_MODE, entry.secretKey, spec)
            val plainBytes = cipher.doFinal(cipherText)
            return String(plainBytes)
        } catch (e: Exception) {
            // 解密失败（如密钥丢失、数据损坏），静默返回默认值并清理脏数据
            prefs.edit().remove(key).apply()
            return defaultValue
        }
    }

    /** 加密存储 Long 值 */
    fun putLong(context: Context, key: String, value: Long) {
        putString(context, key, value.toString())
    }

    /** 读取并解密 Long 值 */
    fun getLong(context: Context, key: String, defaultValue: Long = 0L): Long {
        return getString(context, key, defaultValue.toString()).toLongOrNull() ?: defaultValue
    }

    /** 加密存储 Boolean 值 */
    fun putBoolean(context: Context, key: String, value: Boolean) {
        putString(context, key, value.toString())
    }

    /** 读取并解密 Boolean 值 */
    fun getBoolean(context: Context, key: String, defaultValue: Boolean = false): Boolean {
        return getString(context, key, defaultValue.toString()).toBoolean()
    }

    /** 加密存储 Int 值 */
    fun putInt(context: Context, key: String, value: Int) {
        putString(context, key, value.toString())
    }

    /** 读取并解密 Int 值 */
    fun getInt(context: Context, key: String, defaultValue: Int = 0): Int {
        return getString(context, key, defaultValue.toString()).toIntOrNull() ?: defaultValue
    }

    /** 移除键 */
    fun remove(context: Context, key: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(key).apply()
    }

    /** 清空所有 */
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().apply()
    }
}

/** 存储键名常量 */
object SecureKeys {
    const val UNLOCK_EXPIRY = "unlock_expiry_ms"      // 解锁到期时间戳
    const val TEMP_PASS_EXPIRY = "temp_pass_expiry_ms" // 临时通行到期时间戳
    const val PRIVACY_CONSENTED = "privacy_consented"   // 隐私协议同意标记
    const val PRIVACY_CONSENT_VERSION = "privacy_consent_version" // 协议版本
    const val LAST_AD_LOAD_ATTEMPT = "last_ad_load_attempt" // 最近广告加载尝试时间
    const val AD_LOAD_RETRY_COUNT = "ad_load_retry_count"   // 当前重试次数
    const val TOTAL_REWARDS_EARNED = "total_rewards_earned" // 累计获得奖励次数
    const val AD_WATCH_COUNT = "ad_watch_count"           // 当前周期已观看广告数 (0/1/2)
}