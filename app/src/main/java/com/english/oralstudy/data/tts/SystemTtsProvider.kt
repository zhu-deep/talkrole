package com.english.oralstudy.data.tts

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.util.Log
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.util.bi
import kotlinx.coroutines.CompletableDeferred
import java.util.Locale

/**
 * 手机自带朗读（Android 系统 TTS）
 * 离线语音模型未下载时的兜底，效果较机械
 */
class SystemTtsProvider(private val context: Context) : TtsProvider {

    private var tts: TextToSpeech? = null
    @Volatile
    private var initStatus: TtsInitStatus = TtsInitStatus.INITIALIZING
    @Volatile
    private var initMessage: String = bi("系统 TTS 初始化中...", "Starting system TTS...")
    @Volatile
    private var currentSpeaking = false

    // 用于等待初始化完成
    private val initDeferred = CompletableDeferred<Unit>()

    init {
        initTts()
    }

    private fun initTts() {
        initStatus = TtsInitStatus.INITIALIZING
        initMessage = bi("系统 TTS 初始化中...", "Starting system TTS...")

        // 获取可用的 TTS 引擎列表
        val availableEngines = getAvailableTtsEngines()
        Log.i(TAG, "Available TTS engines: $availableEngines")

        // 获取系统默认引擎
        val defaultEngine = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.TTS_DEFAULT_SYNTH
        )
        Log.i(TAG, "Default TTS engine: $defaultEngine")

        // 确定要尝试的引擎列表（优先默认引擎）
        val enginesToTry = mutableListOf<String>()
        if (defaultEngine != null && defaultEngine in availableEngines) {
            enginesToTry.add(defaultEngine)
        }
        enginesToTry.addAll(availableEngines.filter { it != defaultEngine })

        if (enginesToTry.isEmpty()) {
            Log.w(TAG, "No specific engines found, will try default constructor")
        }

        // 尝试指定的引擎，如果都失败或没有引擎，最后尝试默认构造函数
        tryEnginesWithFallback(enginesToTry)
    }

    private fun tryEnginesWithFallback(engines: List<String>) {
        if (engines.isEmpty()) {
            // 没有指定引擎，直接用默认构造函数
            Log.i(TAG, "Using default TextToSpeech constructor")
            try {
                tts = TextToSpeech(context.applicationContext) { status ->
                    handleInitCallback(status, "default")
                }
            } catch (e: Exception) {
                initStatus = TtsInitStatus.ERROR
                initMessage = bi("创建 TTS 失败：${e.message}", "Failed to create TTS: ${e.message}")
                Log.e(TAG, "Failed to create TextToSpeech", e)
                initDeferred.complete(Unit)
            }
            return
        }

        tryEngine(engines, 0)
    }

    private fun getAvailableTtsEngines(): List<String> {
        return try {
            val pm = context.packageManager
            val intent = Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE)
            val services = pm.queryIntentServices(intent, 0)
            services.map { it.serviceInfo.packageName }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get available TTS engines", e)
            emptyList()
        }
    }

    private fun tryEngine(engines: List<String>, index: Int) {
        if (index >= engines.size) {
            // 所有指定引擎都失败了，回退到默认构造函数
            Log.i(TAG, "All ${engines.size} specific engines failed, falling back to default constructor")
            try {
                tts = TextToSpeech(context.applicationContext) { status ->
                    handleInitCallback(status, "default-fallback")
                }
            } catch (e: Exception) {
                initStatus = TtsInitStatus.ERROR
                initMessage = bi("创建 TTS 失败：${e.message}", "Failed to create TTS: ${e.message}")
                Log.e(TAG, "Failed to create TextToSpeech with default constructor", e)
                initDeferred.complete(Unit)
            }
            return
        }

        val engine = engines[index]
        Log.i(TAG, "Trying TTS engine: $engine (${index + 1}/${engines.size})")

        try {
            tts = TextToSpeech(context.applicationContext, { status ->
                if (status == TextToSpeech.SUCCESS) {
                    handleInitCallback(status, engine)
                } else {
                    Log.w(TAG, "Engine $engine failed, trying next")
                    // 释放当前 TTS 实例
                    tts?.shutdown()
                    // 尝试下一个引擎
                    tryEngine(engines, index + 1)
                }
            }, engine)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create TTS with engine $engine", e)
            tryEngine(engines, index + 1)
        }
    }

    private fun handleInitCallback(status: Int, engine: String?) {
        Log.i(TAG, "TTS init callback, status=$status, engine=$engine")
        when (status) {
            TextToSpeech.SUCCESS -> {
                try {
                    // 兜底引擎只有一条语音轨，按练习语言定初始 Locale；
                    // 每次 speak() 还会再设一次，这里主要决定"数据缺失"提示报哪种语言
                    val chinese = AppSettings.chinesePractice
                    val langZh = if (chinese) "中文" else "英语"
                    val langEn = if (chinese) "Chinese" else "English"
                    val result = tts?.setLanguage(if (chinese) Locale.CHINESE else Locale.US)
                    Log.i(TAG, "TTS setLanguage result=$result")
                    when {
                        result == TextToSpeech.LANG_MISSING_DATA -> {
                            initStatus = TtsInitStatus.LANG_NOT_SUPPORTED
                            initMessage = bi(
                                "缺少$langZh TTS 数据，请到系统设置下载",
                                "$langEn TTS data missing. Download it in system settings."
                            )
                        }
                        result == TextToSpeech.LANG_NOT_SUPPORTED -> {
                            initStatus = TtsInitStatus.LANG_NOT_SUPPORTED
                            initMessage = bi(
                                "系统 TTS 不支持$langZh",
                                "System TTS doesn't support $langEn"
                            )
                        }
                        else -> {
                            initStatus = TtsInitStatus.READY
                            initMessage = bi(
                                "TTS 已就绪 (engine=$engine)",
                                "TTS ready (engine=$engine)"
                            )
                            Log.i(TAG, "TTS initialized successfully with engine=$engine")
                        }
                    }
                } catch (e: Exception) {
                    initStatus = TtsInitStatus.ERROR
                    initMessage = bi(
                        "设置 TTS 语言失败：${e.message}",
                        "Failed to set TTS language: ${e.message}"
                    )
                    Log.e(TAG, "Failed to set TTS language", e)
                }
                initDeferred.complete(Unit)
            }
            TextToSpeech.ERROR -> {
                initStatus = TtsInitStatus.NO_ENGINE
                initMessage = bi(
                    "TTS 引擎初始化失败 (engine=$engine)",
                    "TTS engine init failed (engine=$engine)"
                )
                Log.e(TAG, "TTS initialization failed with ERROR, engine=$engine")
                initDeferred.complete(Unit)
            }
            else -> {
                initStatus = TtsInitStatus.ERROR
                initMessage = bi(
                    "TTS 初始化失败，状态码：$status",
                    "TTS init failed, status: $status"
                )
                Log.e(TAG, "TTS initialization failed with status: $status")
                initDeferred.complete(Unit)
            }
        }
    }

    override suspend fun speak(text: String, language: String, roleOverride: String?) {
        if (text.isBlank()) {
            initMessage = bi("文本为空，无法朗读", "No text to read")
            return
        }

        Log.i(TAG, "speak() called, text length=${text.length}, initStatus=$initStatus")

        // 等待 TTS 初始化完成（最多等 5 秒）
        try {
            kotlinx.coroutines.withTimeout(5000) {
                initDeferred.await()
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            initMessage = bi(
                "TTS 初始化超时，请检查系统 TTS 设置",
                "TTS init timed out. Check system TTS settings."
            )
            Log.e(TAG, "TTS initialization timeout")
            return
        }

        if (initStatus != TtsInitStatus.READY) {
            Log.e(TAG, "TTS not ready: $initStatus, message: $initMessage")
            return
        }

        val locale = when (language.lowercase()) {
            "en-us", "en" -> Locale.US
            "zh-cn", "zh" -> Locale.CHINESE
            else -> Locale.US
        }

        val speechRate = AppSettings.ttsSpeed

        // 在主线程调用 TTS speak
        Handler(Looper.getMainLooper()).post {
            try {
                tts?.language = locale
                tts?.setSpeechRate(speechRate)

                // 规则10：播放前申请音频焦点，播完/出错时释放
                requestAudioFocus()
                tts?.setOnUtteranceProgressListener(
                    object : android.speech.tts.UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            currentSpeaking = false
                            abandonAudioFocus()
                            if (initStatus == TtsInitStatus.READY) {
                                initMessage = bi("TTS 已就绪", "TTS ready")
                            }
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            currentSpeaking = false
                            abandonAudioFocus()
                        }
                    }
                )

                currentSpeaking = true
                val utteranceId = "system_utterance_${System.currentTimeMillis()}"
                val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                Log.i(TAG, "TTS speak result=$result")
                if (result == TextToSpeech.ERROR) {
                    initMessage = bi("朗读失败，请检查 TTS 设置", "Playback failed. Check TTS settings.")
                    currentSpeaking = false
                    abandonAudioFocus()
                } else {
                    initMessage = bi("正在朗读...", "Speaking...")
                }
            } catch (e: Exception) {
                initMessage = bi("朗读异常：${e.message}", "Playback error: ${e.message}")
                Log.e(TAG, "Failed to speak", e)
            }
        }
    }

    override fun stop() {
        tts?.stop()
        currentSpeaking = false
        abandonAudioFocus()
        if (initStatus == TtsInitStatus.READY) {
            initMessage = bi("TTS 已就绪", "TTS ready")
        }
    }

    override fun isSpeaking(): Boolean = currentSpeaking

    override fun getInitStatus(): TtsInitStatus = initStatus

    override fun getInitStatusMessage(): String = initMessage

    override fun getProviderName(): String = "SystemTTS"

    /**
     * 释放资源
     */
    fun release() {
        tts?.shutdown()
        tts = null
        currentSpeaking = false
        abandonAudioFocus()
    }

    // ============================================
    // 音频焦点管理（规则10：播放结束/停止/释放时 abandon）
    // ============================================
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
    private var focusRequest: android.media.AudioFocusRequest? = null

    @Volatile
    private var hasAudioFocus = false

    private fun requestAudioFocus() {
        val request = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .build()
        val result = audioManager.requestAudioFocus(request)
        focusRequest = request
        hasAudioFocus = result == android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        if (hasAudioFocus) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            hasAudioFocus = false
        }
        focusRequest = null
    }

    companion object {
        private const val TAG = "SystemTtsProvider"
    }
}
