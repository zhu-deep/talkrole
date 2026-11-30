package com.english.oralstudy.data.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.english.oralstudy.Constants
import com.english.oralstudy.util.LogUtils
import com.english.oralstudy.util.bi
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * API Key 加密存储
 *
 * 分层说明（规则6：模块解耦）：
 * - 主密钥永远只存在于 Android Keystore 的硬件/系统密钥库中，不落盘、不可导出
 * - 本模块只负责"明文 <-> 密文"，密钥内容本身由调用方（AppSettings）决定
 * - 密文与 IV 存 SharedPreferences；即使 APK 被反编译或数据目录被读出，也拿不到明文
 *
 * 主密钥丢失（系统恢复出厂、Keystore 被重置、应用数据异常）时解密必然失败，
 * 此时清除该条密文并返回 null，由设置页提示用户重新输入，而不是崩溃。
 */
object SecureKeyStore {

    private const val TAG = "SecureKeyStore"

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    /** GCM 推荐 IV 长度 12 字节 */
    private const val GCM_IV_BYTES = 12

    /** GCM 认证标签位数 */
    private const val GCM_TAG_BITS = 128

    private lateinit var prefs: SharedPreferences

    /**
     * 必须早于任何读密钥的调用（TtsManager、各 Provider、设置页）
     * OralStudyApplication.onCreate 已保证该顺序
     */
    fun init(context: Context) {
        prefs = context.applicationContext
            .getSharedPreferences(Constants.SECURE_STORE_PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * 读取密钥明文
     * @return null 表示未设置，或主密钥已失效（此时密文已被清除）
     */
    fun getString(alias: String): String? {
        val stored = prefs.getString(alias, null) ?: return null
        return try {
            val payload = Base64.decode(stored, Base64.NO_WRAP)
            if (payload.size <= GCM_IV_BYTES) {
                throw IllegalArgumentException(bi("密文长度非法", "Invalid ciphertext length"))
            }

            val iv = payload.copyOfRange(0, GCM_IV_BYTES)
            val cipherText = payload.copyOfRange(GCM_IV_BYTES, payload.size)

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, requireKey(alias), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (e: Exception) {
            // 主密钥失效属于不可恢复错误，清掉脏数据让用户重填
            LogUtils.w(TAG, "解密失败，已清除 alias=$alias：${e.javaClass.simpleName}")
            prefs.edit().remove(alias).apply()
            null
        }
    }

    /** 写入密钥明文（空串等同于删除）；加密失败返回 false，由调用方决定界面提示 */
    fun putString(alias: String, value: String): Boolean {
        if (value.isEmpty()) {
            remove(alias)
            return true
        }
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            // IV 必须由 Keystore 自己生成：传自备 IV 会抛 Caller-provided IV not permitted
            cipher.init(Cipher.ENCRYPT_MODE, requireKey(alias))
            val cipherText = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val payload = cipher.iv + cipherText
            prefs.edit()
                .putString(alias, Base64.encodeToString(payload, Base64.NO_WRAP))
                .apply()
            true
        } catch (e: Exception) {
            LogUtils.e(TAG, "加密失败 alias=$alias", e)
            false
        }
    }

    fun remove(alias: String) {
        prefs.edit().remove(alias).apply()
    }

    /** 是否已保存该密钥（不触发解密，供 UI 判断显示状态） */
    fun contains(alias: String): Boolean = prefs.contains(alias)

    /**
     * 取主密钥，不存在则按 alias 惰性生成
     * 每个密钥别名独立，一把泄露不影响其他把
     */
    private fun requireKey(alias: String): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    /**
     * 生成用于界面展示的打码串，例如 sk-ab****9f21
     * 任何写入日志或显示的路径都应先过这里，避免密钥泄露
     */
    fun mask(plain: String): String {
        if (plain.isEmpty()) return ""
        return if (plain.length <= 8) "****"
        else "${plain.take(4)}****${plain.takeLast(4)}"
    }
}
