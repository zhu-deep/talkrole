package com.english.oralstudy.data.stt

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.english.oralstudy.Constants
import com.english.oralstudy.util.bi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * STT 引擎
 * 全局单例，主线程创建，每轮复用同一实例
 *
 * 使用方式（修复"松手早于启动"竞态）：
 * 1. 按下时在主线程同步调用 beginListening()，识别器立即启动
 * 2. 协程中调用 awaitResult() 等待本轮结果
 * 3. 松手时调用 stopListening()，识别器停止并产出最终结果
 */
class SttEngine(private val context: Context) {

    companion object {
        private const val TAG = "SttEngine"
    }

    private var speechRecognizer: SpeechRecognizer? = null

    // 本轮识别结果（每轮新建，避免跨轮污染）
    private var roundDeferred: CompletableDeferred<String>? = null

    @Volatile
    private var isListening = false

    // 识别错误回调（ViewModel 接到 UI 上显示）
    var onRecognitionError: ((String) -> Unit)? = null

    // 识别音量变化回调
    var onRmsChanged: ((Float) -> Unit)? = null

    // 中间识别结果回调（按住说话时实时显示在浮层上）
    var onPartialResult: ((String) -> Unit)? = null

    /**
     * 初始化 SpeechRecognizer（主线程调用）
     */
    fun initialize() {
        if (speechRecognizer != null) {
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Log.w(TAG, "Speech recognition not available")
            onRecognitionError?.invoke(
                bi(
                    "本机没有语音识别服务，请到系统设置安装语音识别（如 Google 语音服务）",
                    "No speech recognition service. Install one (e.g. Google) in system settings."
                )
            )
            return
        }

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer?.setRecognitionListener(createRecognitionListener())

        Log.i(TAG, "SpeechRecognizer initialized")
    }

    /**
     * 开始识别（必须在主线程同步调用，按下瞬间立即启动）
     * @return 是否成功启动
     */
    fun beginListening(language: String = Constants.STT_LANGUAGE_EN): Boolean {
        val recognizer = speechRecognizer

        if (recognizer == null) {
            // 初始化时可能失败，这里补救一次
            initialize()
            if (speechRecognizer == null) {
                onRecognitionError?.invoke(
                    bi("语音识别不可用，请检查系统语音服务", "Speech unavailable. Check system speech service.")
                )
                return false
            }
        }

        // 上一轮残留状态先取消，保证本轮干净启动
        if (isListening) {
            try {
                speechRecognizer?.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "cancel previous round failed", e)
            }
            isListening = false
            roundDeferred?.complete("")
        }

        roundDeferred = CompletableDeferred()

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        return try {
            speechRecognizer?.startListening(intent)
            isListening = true
            Log.i(TAG, "Started listening, language: $language")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start listening", e)
            isListening = false
            onRecognitionError?.invoke(bi("识别启动失败：${e.message}", "Failed to start: ${e.message}"))
            false
        }
    }

    /**
     * 等待本轮识别结果（识别结束/出错/超时都会返回）
     */
    suspend fun awaitResult(): String {
        val deferred = roundDeferred ?: return ""
        val result = withTimeoutOrNull(Constants.STT_RESULT_TIMEOUT_MS) {
            deferred.await()
        }
        if (result == null) {
            Log.w(TAG, "awaitResult timeout")
            cancelRecognition()
            return ""
        }
        return result
    }

    /**
     * 停止识别（松手时调用，识别器随后产出最终结果）
     */
    fun stopListening() {
        if (!isListening) {
            return
        }

        isListening = false
        try {
            speechRecognizer?.stopListening()
            Log.i(TAG, "Stopped listening, waiting final result")
        } catch (e: Exception) {
            Log.w(TAG, "stopListening failed", e)
            roundDeferred?.complete("")
        }
    }

    /**
     * 取消识别（不产出结果）
     */
    fun cancelRecognition() {
        isListening = false
        try {
            speechRecognizer?.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "cancelRecognition failed", e)
        }
        roundDeferred?.complete("")
        Log.i(TAG, "Cancelled recognition")
    }

    /**
     * 是否正在识别
     */
    fun isListening(): Boolean = isListening

    /**
     * 创建识别监听器
     */
    private fun createRecognitionListener(): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                Log.d(TAG, "Ready for speech")
            }

            override fun onBeginningOfSpeech() {
                Log.d(TAG, "Beginning of speech")
            }

            override fun onRmsChanged(rmsdB: Float) {
                onRmsChanged?.invoke(rmsdB)
            }

            override fun onBufferReceived(buffer: ByteArray?) {
            }

            override fun onEndOfSpeech() {
                Log.d(TAG, "End of speech")
            }

            override fun onError(error: Int) {
                val errorMsg = getErrorMessage(error)
                Log.e(TAG, "Recognition error: $errorMsg (code=$error)")
                isListening = false
                // 错误时也要结束本轮等待，避免界面卡在"正在听"
                roundDeferred?.complete("")
                onRecognitionError?.invoke(errorMsg)
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val recognizedText = matches?.firstOrNull() ?: ""

                Log.i(TAG, "Recognition result: $recognizedText")
                isListening = false
                roundDeferred?.complete(recognizedText)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partialText = matches?.firstOrNull() ?: ""

                if (partialText.isNotBlank()) {
                    onPartialResult?.invoke(partialText)
                }
                Log.d(TAG, "Partial result: $partialText")
            }

            override fun onEvent(eventType: Int, params: Bundle?) {
            }
        }
    }

    /**
     * 获取错误信息
     * 权限不足时区分两种情况：本 App 没权限 / 系统语音识别服务自己没权限
     */
    private fun getErrorMessage(error: Int): String {
        return when (error) {
            SpeechRecognizer.ERROR_AUDIO -> bi("音频录制错误", "Audio recording error")
            SpeechRecognizer.ERROR_CLIENT -> bi("客户端错误", "Client error")
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                val selfGranted = androidx.core.content.ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.RECORD_AUDIO
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                if (selfGranted) {
                    bi(
                        "麦克风权限已开启，但系统语音识别服务无法使用麦克风：请到系统设置 → 应用管理，找到「Google」或「语音服务」应用，给它开启麦克风权限；若无效，请卸载本App后重新安装",
                        "Mic permission is on, but the system speech service can't use the mic. In Settings → Apps, grant mic permission to Google or Speech Services. If that fails, reinstall this app."
                    )
                } else {
                    bi("录音权限不足，请到系统设置开启", "Recording permission denied. Enable it in settings.")
                }
            }
            SpeechRecognizer.ERROR_NETWORK -> bi("语音识别网络错误，请检查网络", "Network error. Check your connection.")
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> bi("语音识别网络超时", "Network timeout")
            SpeechRecognizer.ERROR_NO_MATCH -> bi("未识别到语音，请再试一次", "No speech detected. Try again.")
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> bi("识别服务繁忙", "Recognition service busy")
            SpeechRecognizer.ERROR_SERVER -> bi("语音识别服务器错误", "Speech server error")
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> bi("未检测到语音输入，按住后请说话", "No speech. Hold and speak.")
            else -> bi("未知错误 ($error)", "Unknown error ($error)")
        }
    }

    /**
     * 释放资源（页面销毁时调用）
     */
    fun destroy() {
        cancelRecognition()
        try {
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "destroy failed", e)
        }
        speechRecognizer = null

        Log.i(TAG, "SpeechRecognizer destroyed")
    }
}
