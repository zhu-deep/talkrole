package com.english.oralstudy.data.tts

import com.english.oralstudy.data.settings.AppSettings

/**
 * TTS 初始化状态
 */
enum class TtsInitStatus {
    INITIALIZING,   // 初始化中
    READY,          // 已就绪
    NO_ENGINE,      // 没有 TTS 引擎
    LANG_NOT_SUPPORTED, // 语言不支持
    ERROR           // 其他错误
}

/**
 * TTS 提供者抽象接口
 * 实现：Kokoro 离线 / CosyVoice 云端标准 / MiniMax 云端情感 / 系统 TTS 兜底
 */
interface TtsProvider {

    /**
     * 朗读文本
     * @param text 待朗读文本
     * @param language 语言代码（如 "en-US"）。默认跟练习语言走：
     *                 只有系统 TTS 兜底真的用它选 Locale，其余引擎按文本脚本自行分流
     * @param roleOverride 设置页试听时临时指定陪练角色；null 表示跟当前角色
     */
    suspend fun speak(
        text: String,
        language: String = if (AppSettings.chinesePractice) "zh-CN" else "en-US",
        roleOverride: String? = null
    )

    /**
     * 停止朗读
     */
    fun stop()

    /**
     * 是否支持「暂停后续播」。
     * 离线 Kokoro 和两个云端引擎支持；系统 TTS 兜底不支持，
     * 调用方遇到 false 时按「停止」处理，避免暂停后点播放毫无反应
     */
    fun supportsPause(): Boolean = false

    /**
     * 暂停在当前位置（保留已合成的音频和当前语句），再点播放从这里继续
     */
    fun pause() {}

    /**
     * 从暂停处继续播放
     */
    fun resume() {}

    /**
     * 是否正在朗读
     */
    fun isSpeaking(): Boolean

    /**
     * 获取初始化状态
     */
    fun getInitStatus(): TtsInitStatus

    /**
     * 获取初始化状态描述
     */
    fun getInitStatusMessage(): String

    /**
     * 获取提供者名称
     */
    fun getProviderName(): String

    /**
     * 取走最近一次朗读失败的中文原因（取后即清空）。
     * 默认 null：离线提供者失败只记日志；云端提供者用它驱动"重试/切离线"弹窗。
     * 朗读失败不向上抛异常（调用方是裸协程，抛出会崩溃），故用这个通道把原因交给 UI
     */
    fun takeLastError(): String? = null
}
