package com.english.oralstudy.data.tts

import android.content.Context
import com.english.oralstudy.Constants
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.util.LogUtils

/**
 * TTS 管理器（应用级单例）
 *
 * 选择逻辑（先看用户选的引擎，再看该引擎是否可用）：
 * - 设置选"云端·标准"且已填百炼 Key → CosyVoiceTtsProvider
 * - 设置选"云端·情感"且已填百炼 Key → MiniMaxTtsProvider（两引擎共用同一个 Key）
 * - 设置选云端但 Key 没填 → 退回离线，并记一条日志（不静默走网络）
 * - 设置选"离线"：Kokoro 模型已下载 → KokoroTtsProvider；否则 SystemTtsProvider（手机自带朗读兜底）
 *
 * 提供者实例在应用生命周期内缓存复用（Kokoro 模型 114MB 常驻内存代价高）；
 * 引擎切换、模型状态变化（下载完成/删除模型）时调用 refreshProvider() 重新判定，
 * 避免 UI 轮询反复触发磁盘文件检查。
 */
object TtsManager {

    private const val TAG = "TtsManager"

    private lateinit var appContext: Context
    private var kokoroProvider: KokoroTtsProvider? = null
    private var systemProvider: SystemTtsProvider? = null
    private var cosyVoiceProvider: CosyVoiceTtsProvider? = null
    private var miniMaxProvider: MiniMaxTtsProvider? = null
    private var downloader: TtsModelDownloader? = null

    // 当前提供者缓存（getProvider 高频调用，避免每次做文件检查）
    @Volatile
    private var cachedProvider: TtsProvider? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** 模型下载器（引导页/设置页共用同一实例） */
    fun getDownloader(): TtsModelDownloader {
        return downloader ?: TtsModelDownloader(appContext).also { downloader = it }
    }

    /** 模型是否已就绪 */
    fun isModelReady(): Boolean = getDownloader().isModelReady()

    /**
     * 获取当前 TTS 提供者（读缓存，无磁盘 IO）
     * 首次调用时做一次模型就绪判定
     */
    fun getProvider(): TtsProvider {
        return cachedProvider ?: refreshProvider()
    }

    /**
     * 重新判定并切换提供者（设置页切引擎、模型下载完成/删除模型后调用）
     */
    fun refreshProvider(): TtsProvider {
        val engine = AppSettings.ttsEngine
        val hasKey = AppSettings.cosyVoiceApiKey.isNotBlank()
        val provider: TtsProvider = when {
            engine == Constants.TTS_ENGINE_COSYVOICE && hasKey ->
                cosyVoiceProvider ?: CosyVoiceTtsProvider(appContext).also { cosyVoiceProvider = it }
            engine == Constants.TTS_ENGINE_MINIMAX && hasKey ->
                miniMaxProvider ?: MiniMaxTtsProvider(appContext).also { miniMaxProvider = it }
            else -> {
                if (engine != Constants.TTS_ENGINE_OFFLINE) {
                    LogUtils.w(TAG, "已选云端朗读但未配置百炼 Key，本次退回离线引擎")
                }
                offlineProvider()
            }
        }
        cachedProvider = provider
        return provider
    }

    /** 离线引擎：模型就绪用 Kokoro，否则降级系统 TTS（规则8：设置页有降级提示） */
    private fun offlineProvider(): TtsProvider = if (isModelReady()) {
        kokoroProvider ?: KokoroTtsProvider(appContext).also { kokoroProvider = it }
    } else {
        // 模型未就绪：若 Kokoro 实例还在（模型刚被删除），先释放
        kokoroProvider?.release()
        kokoroProvider = null
        systemProvider ?: SystemTtsProvider(appContext).also { systemProvider = it }
    }

    /**
     * 释放 Kokoro 实例（删除模型/应用退出时调用）
     */
    fun releaseKokoro() {
        kokoroProvider?.release()
        kokoroProvider = null
        if (cachedProvider is KokoroTtsProvider) {
            cachedProvider = null
        }
    }

    /**
     * 停止当前播放（无论使用哪个提供者）
     */
    fun stop() {
        kokoroProvider?.stop()
        systemProvider?.stop()
        cosyVoiceProvider?.stop()
        miniMaxProvider?.stop()
    }

    /**
     * 应用退出时释放全部资源（规则10：页面销毁时释放音频焦点）
     */
    fun releaseAll() {
        releaseKokoro()
        systemProvider?.release()
        systemProvider = null
        // 云端提供者无常驻资源（MediaPlayer 每轮播完即 release），停掉当前播放即可
        cosyVoiceProvider?.stop()
        cosyVoiceProvider = null
        miniMaxProvider?.stop()
        miniMaxProvider = null
        cachedProvider = null
    }
}
