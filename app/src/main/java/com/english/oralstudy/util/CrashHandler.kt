package com.english.oralstudy.util

import android.util.Log
import com.english.oralstudy.Constants
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.data.security.SecureKeyStore

/**
 * 全局未捕获异常兜底
 *
 * 为什么需要：朗读、录音、文档解析都在后台线程/协程里跑，一旦抛异常默认会直接杀进程，
 * 用户看到的现象就是"App 闪退"，而且 MIUI 上抓不到日志。
 * 这里先把堆栈落到自建日志，再交还系统默认处理（不吞异常，避免状态卡在半完成）。
 */
object CrashHandler {

    private const val TAG = "CrashHandler"

    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                LogUtils.writeCrash(thread.name, error)
                // 崩溃时的设置状态对定位很有用，但只记"有没有 Key"，不记 Key 内容
                LogUtils.writeImmediate(
                    TAG,
                    "已配置密钥=${SecureKeyStore.contains(Constants.KEY_ALIAS_DEEPSEEK)} " +
                            "自动朗读=${AppSettings.autoSpeak} TTS语速档=${AppSettings.ttsSpeedLevel}",
                    null
                )
            } catch (_: Exception) {
                // 兜底逻辑自己再崩就没有任何记录了，只能吞掉
            } finally {
                previous?.uncaughtException(thread, error)
            }
        }

        Log.i(TAG, "Uncaught exception handler installed")
    }
}
