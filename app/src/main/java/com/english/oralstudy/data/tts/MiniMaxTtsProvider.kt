package com.english.oralstudy.data.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import com.english.oralstudy.Constants
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.util.LogUtils
import com.english.oralstudy.util.NetworkClient
import com.english.oralstudy.util.bi
import com.english.oralstudy.util.toUserFriendlyMessage
import com.english.oralstudy.util.withNetworkRetry
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File

/**
 * 云端情感朗读：MiniMax speech-2.8-turbo（阿里云百炼托管，华北2·北京）
 *
 * 分层说明（规则6：模块解耦）：
 * - 本类只管"文本 → 音频 → 播放"，不关心谁在说话、说什么内容
 * - Key 与 CosyVoice 共用同一个百炼 Key（AppSettings 经 Keystore 解密提供）
 * - 与其余提供者实现同一个 TtsProvider 接口，由 TtsManager 按设置切换
 *
 * 情感策略（官方文档核实）：emotion 参数不传，模型根据文本内容自动匹配情感，
 * 鼓励的话读出高兴、安慰的话读出温柔——这正是"更像真人"的来源，无需本地规则
 *
 * 与 CosyVoice 的接口差异：音频以 hex 编码直接放在响应里，不需要二次下载，
 * 也不涉及 http 临时地址（无需明文白名单）
 *
 * 失败处理：异常在本类内消化并记中文日志，不向上抛（调用方是裸协程，抛出会崩溃）
 */
class MiniMaxTtsProvider(private val context: Context) : TtsProvider {

    companion object {
        private const val TAG = "MiniMaxTtsProvider"

        /** 播放兜底超时：音频时长之外再给的宽限，防止 MediaPlayer 不回调完成时永久占住互斥锁 */
        private const val PLAY_GRACE_MS = 15_000L
    }

    private val mutex = Mutex()
    private val api: MiniMaxApi

    @Volatile
    private var initStatus: TtsInitStatus = TtsInitStatus.READY

    @Volatile
    private var initMessage: String = bi("MiniMax 情感朗读已就绪", "MiniMax expressive voice ready")

    @Volatile
    private var isSpeakingFlag = false

    @Volatile
    private var stopRequested = false

    // 暂停标志：暂停期间播放循环原地等待，不当作"这句播完了"，也不打断预取
    @Volatile
    private var paused = false

    @Volatile
    private var player: MediaPlayer? = null

    @Volatile
    private var lastError: String? = null

    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: android.media.AudioFocusRequest? = null
    private var hasAudioFocus = false

    init {
        // Key 在请求时才从 AppSettings 取，不写进 client：改 Key 不用重建连接池
        val okHttpClient = NetworkClient.withTimeout(Constants.MINIMAX_TIMEOUT_MS)
            .newBuilder()
            // 付费请求禁止 OkHttp 底层自动重发（旧连接失效时可能重发 POST 导致重复计费）
            .retryOnConnectionFailure(false)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .addHeader("Authorization", "Bearer ${AppSettings.cosyVoiceApiKey}")
                    .addHeader("Content-Type", "application/json")
                    .build()
                chain.proceed(request)
            }
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(Constants.MINIMAX_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(GsonBuilder().create()))
            .build()

        api = retrofit.create(MiniMaxApi::class.java)
    }

    override suspend fun speak(text: String, language: String, roleOverride: String?) {
        val sentences = CloudTextPreparer.split(
            prepareText(text), Constants.CLOUD_TTS_MAX_SENTENCES, TAG
        )
        if (sentences.isEmpty()) return

        if (!AppSettings.hasValidCloudTtsKey) {
            initStatus = TtsInitStatus.ERROR
            initMessage = bi(
                "百炼 API Key 未配置或格式无效，请只填写英文/数字字符",
                "Bailian API key is missing or invalid; use ASCII characters only."
            )
            lastError = initMessage
            LogUtils.w(TAG, initMessage)
            return
        }

        // 规则6：网络协程用 Mutex + withLock 串行化，避免连点喇叭并发打满 RPM
        mutex.withLock {
            stopRequested = false
            paused = false
            lastError = null
            isSpeakingFlag = true
            val startAt = System.currentTimeMillis()
            try {
                val voice = voiceForRole(roleOverride)
                LogUtils.i(
                    TAG,
                    "按句朗读 ${sentences.size} 句，共 ${sentences.sumOf { it.length }} 字符"
                )
                CloudSentencePipeline.playPrefetched(
                    sentences = sentences,
                    isStopped = { stopRequested },
                    prepare = { sentence -> prepareSentence(voice, sentence) },
                    play = { file -> play(file) }
                )
                initStatus = TtsInitStatus.READY
                initMessage = bi("MiniMax 情感朗读已就绪", "MiniMax expressive voice ready")
                if (stopRequested) {
                    LogUtils.i(TAG, "情感朗读被用户打断")
                } else {
                    LogUtils.i(TAG, "情感朗读完成，总耗时 ${System.currentTimeMillis() - startAt}ms")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // 协程被取消（页面销毁）必须原样抛出，不能当成朗读故障吞掉
                throw e
            } catch (e: Exception) {
                if (stopRequested) {
                    LogUtils.i(TAG, "情感朗读被用户打断")
                } else {
                    val msg = e.toUserFriendlyMessage()
                    initStatus = TtsInitStatus.ERROR
                    initMessage = bi("云端朗读失败：$msg", "Cloud voice failed: $msg")
                    lastError = msg
                    LogUtils.e(TAG, initMessage, e)
                }
            } finally {
                isSpeakingFlag = false
                stopRequested = false
                // 音频保留在缓存目录供重听（不计费），空间由 AudioCacheCleaner LRU 兜底
                abandonAudioFocus()
            }
        }
    }

    /**
     * 把一句文本变成可播放的音频文件：命中缓存直接返回，未命中才发请求
     * 拆句不改变总字符数，费用与整段一致；音频各存各的，重听某一句不再扣钱
     * 播放交给 CloudSentencePipeline 与下一句的预取并行进行
     */
    private suspend fun prepareSentence(voice: String, sentence: String): File {
        val cacheName = CloudAudioCache.fileName(Constants.TTS_ENGINE_MINIMAX, voice, sentence)
        val cached = CloudAudioCache.find(context, cacheName)
        if (cached != null) {
            LogUtils.i(TAG, "缓存命中，重听不计费（${cached.length()} 字节）")
            return cached
        }
        // 只记字符数，不记文本内容（规则：日志不得出现课文正文）
        LogUtils.i(
            TAG,
            "请求 MiniMax：${sentence.length} 字符，模型 ${Constants.MINIMAX_MODEL}，音色 $voice，情感=自动"
        )
        val file = withNetworkRetry(TAG) {
            requestSynthesize(sentence, voice, CloudAudioCache.create(context, cacheName))
        }
        LogUtils.i(TAG, "音频就绪，大小 ${file.length()} 字节")
        return file
    }

    /** 按练习语言 + 陪练角色取音色；试听可通过 roleOverride 临时比较三个角色 */
    private fun voiceForRole(roleOverride: String?): String =
        Constants.minimaxVoiceFor(roleOverride ?: AppSettings.conversationMode, AppSettings.chinesePractice)

    /**
     * 发起合成请求，把 hex 音频解码写入缓存文件。
     * 两层错误都要判：平台级（顶层 code，如 Key 无效）和业务级（base_resp.status_code）
     */
    private suspend fun requestSynthesize(text: String, voice: String, target: File): File {
        val request = MiniMaxRequest(
            model = Constants.MINIMAX_MODEL,
            input = MiniMaxInput(
                text = text,
                voiceSetting = MiniMaxVoiceSetting(
                    voiceId = voice,
                    // 固定 1.0 倍速合成：语速改在播放端变速，这样调语速不作废缓存、不重复扣费
                    speed = 1.0f,
                    vol = 1.0f,
                    pitch = 0,
                    // 语种增强跟着音色走：中文音色配 Chinese，英文音色配 English，
                    // 填反了模型会按另一种语言的口音念（音色是在外层按角色+练习语言选的）
                    languageBoost =
                        if (voice.startsWith("Chinese")) Constants.MINIMAX_LANGUAGE_BOOST_CN
                        else Constants.MINIMAX_LANGUAGE_BOOST_EN
                    // emotion 不传 → 模型按文本内容自动匹配情感
                ),
                audioSetting = MiniMaxAudioSetting(
                    sampleRate = Constants.MINIMAX_SAMPLE_RATE,
                    bitrate = Constants.MINIMAX_BITRATE,
                    format = "mp3",
                    channel = 1
                ),
                // 开启文本规范化：数字、缩写按口语读法处理（"2025" 读 twenty twenty-five 而非逐个数字）
                textNormalization = true
            )
        )

        val response = api.synthesize(request)

        response.code?.let { code ->
            throw IllegalStateException(describePlatformError(code, response.message))
        }

        val baseResp = response.output?.baseResp
        val statusCode = baseResp?.statusCode ?: -1
        if (statusCode != 0) {
            throw IllegalStateException(describeBusinessError(statusCode, baseResp?.statusMsg))
        }

        // 只记计费字符数，不记文本内容（规则：日志不得出现课文正文）
        response.usage?.characters?.let {
            LogUtils.i(TAG, "本次计费字符数=$it（${Constants.MINIMAX_MODEL}）")
            AppSettings.addCloudUsage(Constants.TTS_ENGINE_MINIMAX, it)
        }

        val hex = response.output?.data?.audio
        if (hex.isNullOrBlank()) {
            throw IllegalStateException(
                bi(
                    "云端未返回音频数据（status=${response.output?.data?.status ?: "空"}）",
                    "No audio data returned (status=${response.output?.data?.status ?: "empty"})"
                )
            )
        }
        return withContext(Dispatchers.IO) {
            target.writeBytes(hexToBytes(hex))
            target
        }
    }

    /** hex 字符串 → 字节数组（官方 output_format 默认 hex，两个字符一个字节） */
    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        if (clean.length % 2 != 0) {
            throw IllegalStateException(
                bi("音频数据格式异常（hex 长度为奇数）", "Bad audio data (odd hex length)")
            )
        }
        return ByteArray(clean.length / 2) { i ->
            ((Character.digit(clean[i * 2], 16) shl 4) + Character.digit(clean[i * 2 + 1], 16)).toByte()
        }
    }

    /** 平台级错误码 → 中文可读（与 CosyVoice 同一套百炼平台码） */
    private fun describePlatformError(code: String, message: String?): String = when {
        code.startsWith("InvalidApiKey") || code.startsWith("InvalidAuthentication") ||
            code.startsWith("AccessDenied") ->
            bi(
                "API Key 无效或没有该模型权限，请在设置中检查 Key",
                "Invalid API key or no access to this model. Check the key in Settings."
            )
        code.startsWith("Throttling") -> bi(
            "调用过于频繁或免费额度已用完，请稍后再试",
            "Too many requests or free quota used up. Try again later."
        )
        code.startsWith("Arrearage") || code.contains("arrears", true) ->
            bi(
                "百炼账户已欠费，请到阿里云控制台充值后再试",
                "Bailian account is in arrears. Top up in the Alibaba Cloud console."
            )
        message?.contains("not activated", true) == true ->
            bi(
                "情感朗读模型未开通：到百炼控制台「模型广场」搜索 MiniMax，点「立即开通」并授权（开通免费，不用不扣钱）",
                "Expressive voice not activated. In the Bailian console's Model Hub, search MiniMax and enable it (free; nothing is charged until you use it)."
            )
        code.startsWith("InvalidParameter") ->
            bi(
                "请求参数被服务端拒绝（$code：${message ?: "无详情"}）",
                "Request rejected ($code: ${message ?: "no details"})"
            )
        else -> bi(
            "云端返回错误（$code：${message ?: "无详情"}）",
            "Cloud error ($code: ${message ?: "no details"})"
        )
    }

    /** MiniMax 业务错误码 → 中文可读（官方错误码表节选） */
    private fun describeBusinessError(code: Int, message: String?): String = when (code) {
        1004 -> bi(
            "API Key 鉴权失败，请在设置中检查 Key",
            "API key rejected. Check the key in Settings."
        )
        1002, 1039 -> bi(
            "调用过于频繁触发限流，请稍后再试",
            "Rate limited. Please try again later."
        )
        1001 -> bi("云端合成超时，请重试", "Cloud synthesis timed out. Please retry.")
        1042 -> bi(
            "文本含过多无法朗读的字符，请简化后重试",
            "Text has too many unreadable characters. Please simplify."
        )
        2013 -> bi(
            "请求参数被拒绝（2013：${message ?: "无详情"}），通常是音色与模型不匹配",
            "Request rejected (2013: ${message ?: "no details"}). Usually voice/model mismatch."
        )
        else -> bi(
            "云端返回错误（$code：${message ?: "无详情"}）",
            "Cloud error ($code: ${message ?: "no details"})"
        )
    }

    /**
     * 播放 mp3 并挂起到播完（与 CosyVoiceTtsProvider 同一套 MediaPlayer 方案）
     * 用轮询 isPlaying 而不是 OnCompletionListener：stop() 不触发完成回调，
     * 靠回调等结束会把互斥锁占满整个兜底超时
     */
    private suspend fun play(file: File) {
        if (stopRequested) return
        if (!requestAudioFocus()) {
            LogUtils.w(TAG, "音频焦点未获取，仍继续播放")
        }

        val mp = MediaPlayer()
        player = mp
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            mp.start()
            // 暂停状态下开始的一句：立刻停住，等用户点续播
            if (paused) runCatching { mp.pause() }

            // 语速靠播放端变速实现（合成恒 1.0 倍速）：调语速不重新请求服务端，不重复扣费
            val rate = AppSettings.ttsSpeed
            if (rate != 1.0f) {
                runCatching { mp.playbackParams = mp.playbackParams.setSpeed(rate) }
                    .onFailure { LogUtils.w(TAG, "播放变速失败，按原速朗读：${it.message}") }
            }

            val durationMs = ((mp.duration.takeIf { it > 0 } ?: 10_000) / rate).toLong()
            val deadline = System.currentTimeMillis() + durationMs + PLAY_GRACE_MS
            // 暂停期间原地等待，并把暂停时长从兜底时间里扣除；
            // 不能把"暂停导致的 isPlaying=false"当成这句播完，否则会跳去下一句
            var pausedAccum = 0L
            var pausedAt = 0L
            while (!stopRequested) {
                val now = System.currentTimeMillis()
                if (paused) {
                    if (pausedAt == 0L) {
                        pausedAt = now
                        runCatching { mp.pause() }
                    }
                    // 暂停时没有播放进度，兜底超时不该生效；恢复后把暂停时长补回 deadline
                    delay(100)
                    continue
                }
                if (pausedAt != 0L) {
                    pausedAccum += now - pausedAt
                    pausedAt = 0L
                }
                if (now >= deadline + pausedAccum) {
                    LogUtils.w(TAG, "播放超过 ${durationMs}ms 仍未结束，强制收尾")
                    break
                }
                if (!mp.isPlaying) break
                delay(100)
            }
        } finally {
            runCatching { mp.release() }
            if (player === mp) player = null
        }
    }

    /**
     * 朗读前清洗：规则见 CloudTextPreparer（两云端引擎共用）
     */
    private fun prepareText(text: String): String =
        CloudTextPreparer.prepare(text, Constants.MINIMAX_MAX_TEXT_CHARS, TAG)

    // ============================================
    // 音频焦点管理（规则10）
    // ============================================
    private fun requestAudioFocus(): Boolean {
        val request = android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setOnAudioFocusChangeListener { /* 被抢占时由 stop() 处理 */ }
            .build()
        val result = audioManager.requestAudioFocus(request)
        focusRequest = request
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        if (hasAudioFocus) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            hasAudioFocus = false
        }
        focusRequest = null
    }

    override fun stop() {
        stopRequested = true
        paused = false
        isSpeakingFlag = false
        runCatching {
            player?.let { if (it.isPlaying) it.stop() }
        }
        abandonAudioFocus()
    }

    override fun supportsPause(): Boolean = true

    override fun pause() {
        if (player == null && !isSpeakingFlag) return
        paused = true
        runCatching { player?.pause() }
    }

    override fun resume() {
        if (!paused) return
        paused = false
        runCatching { player?.start() }
    }

    override fun isSpeaking(): Boolean = isSpeakingFlag

    override fun getInitStatus(): TtsInitStatus = initStatus

    override fun getInitStatusMessage(): String = initMessage

    override fun getProviderName(): String = "MiniMax(${Constants.MINIMAX_MODEL})"

    override fun takeLastError(): String? {
        val error = lastError
        lastError = null
        return error
    }
}