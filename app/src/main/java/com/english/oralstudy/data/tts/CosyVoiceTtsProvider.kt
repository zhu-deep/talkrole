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
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File

/**
 * 云端朗读：阿里云百炼 CosyVoice（华北2·北京，业务空间专属域名）
 *
 * 分层说明（规则6：模块解耦）：
 * - 本类只管"文本 → 音频 → 播放"，不关心谁在说话、说什么内容
 * - Key 由 AppSettings 经 Keystore 解密提供，本类不持有任何明文
 * - 与 KokoroTtsProvider 实现同一个 TtsProvider 接口，由 TtsManager 按设置切换
 *
 * 官方接口两处和直觉不同的地方，代码里按此处理：
 * 1. 非流式响应不直接回音频，只回一个 24 小时内有效的临时 URL，必须再发一次 GET 下载
 * 2. loongabby_v3 这类系统音色不支持 instruction / SSML / 时间戳，
 *    所以请求里不带 instruction，且 (laugh) (sigh) 这类内联标签要在朗读前剥掉，
 *    否则会被当成英文单词念出来
 *
 * 失败处理：与 KokoroTtsProvider 一致，异常在本类内消化并记中文日志，
 * 不向上抛——调用方是 viewModelScope.launch 里的裸 speak()，抛出会直接崩溃
 */
class CosyVoiceTtsProvider(private val context: Context) : TtsProvider {

    companion object {
        private const val TAG = "CosyVoiceTtsProvider"

        /** 播放兜底超时：音频时长之外再给的宽限，防止 MediaPlayer 不回调完成时永久占住互斥锁 */
        private const val PLAY_GRACE_MS = 15_000L
    }

    private val mutex = Mutex()
    private val api: CosyVoiceApi

    @Volatile
    private var initStatus: TtsInitStatus = TtsInitStatus.READY

    @Volatile
    private var initMessage: String = bi("CosyVoice 云端朗读已就绪", "CosyVoice cloud voice ready")

    @Volatile
    private var isSpeakingFlag = false

    @Volatile
    private var stopRequested = false

    // 暂停标志：暂停期间播放循环原地等待，不当作"这句播完了"，也不打断预取
    @Volatile
    private var paused = false

    // 正在播放的实例：stop() 从 UI 线程调用，故用 @Volatile 保证可见性
    @Volatile
    private var player: MediaPlayer? = null

    // 最近一次失败的中文原因，供 UI 弹窗取走（takeLastError 取后即清）
    @Volatile
    private var lastError: String? = null

    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: android.media.AudioFocusRequest? = null
    private var hasAudioFocus = false

    init {
        // Key 在请求时才从 AppSettings 取，不写进 client：改 Key 不用重建连接池
        val okHttpClient = NetworkClient.withTimeout(Constants.COSYVOICE_TIMEOUT_MS)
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
            .baseUrl(Constants.COSYVOICE_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(GsonBuilder().create()))
            .build()

        api = retrofit.create(CosyVoiceApi::class.java)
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
                initMessage = bi("CosyVoice 云端朗读已就绪", "CosyVoice cloud voice ready")
                if (stopRequested) {
                    LogUtils.i(TAG, "云端朗读被用户打断")
                } else {
                    LogUtils.i(TAG, "云端朗读完成，总耗时 ${System.currentTimeMillis() - startAt}ms")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // 协程被取消（页面销毁）必须原样抛出，不能当成朗读故障吞掉
                throw e
            } catch (e: Exception) {
                if (stopRequested) {
                    // 用户主动打断，不是故障
                    LogUtils.i(TAG, "云端朗读被用户打断")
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
        val cacheName = CloudAudioCache.fileName(Constants.TTS_ENGINE_COSYVOICE, voice, sentence)
        val cached = CloudAudioCache.find(context, cacheName)
        if (cached != null) {
            LogUtils.i(TAG, "缓存命中，重听不计费（${cached.length()} 字节）")
            return cached
        }
        // 只记字符数，不记文本内容（规则：日志不得出现课文正文）
        LogUtils.i(
            TAG,
            "请求 CosyVoice：${sentence.length} 字符，模型 ${Constants.COSYVOICE_MODEL}，音色 $voice"
        )
        val audioUrl = withNetworkRetry(TAG) { requestSynthesize(sentence, voice) }
        val file = download(audioUrl, CloudAudioCache.create(context, cacheName))
        LogUtils.i(TAG, "音频就绪，大小 ${file.length()} 字节")
        return file
    }

    /** 按练习语言 + 陪练角色取音色；试听可通过 roleOverride 临时比较三个角色 */
    private fun voiceForRole(roleOverride: String?): String =
        Constants.cosyVoiceFor(roleOverride ?: AppSettings.conversationMode, AppSettings.chinesePractice)

    /**
     * 发起合成请求并取出临时音频地址
     * 服务端可能 200 返回但 body 带 code（如音色名写错），这里一并判掉
     */
    private suspend fun requestSynthesize(text: String, voice: String): String {
        val request = CosyVoiceRequest(
            model = Constants.COSYVOICE_MODEL,
            input = CosyVoiceInput(
                text = text,
                voice = voice,
                format = Constants.COSYVOICE_FORMAT,
                sampleRate = Constants.COSYVOICE_SAMPLE_RATE,
                volume = Constants.COSYVOICE_VOLUME,
                // 固定 1.0 倍速合成：语速改在播放端变速，这样调语速不作废缓存、不重复扣费
                rate = 1.0f,
                // 语言提示跟音色一起切：练中文时中文音色配 zh，否则英文音色配 en。
                // 提示写错语种会让音色拿另一种语言的口音念，字正腔圆全丢
                languageHints = listOf(if (AppSettings.chinesePractice) "zh" else "en")
            )
        )

        val response = api.synthesize(request)

        response.code?.let { code ->
            throw IllegalStateException(describeServerError(code, response.message))
        }

        val url = response.output?.audio?.url
        if (url.isNullOrBlank()) {
            throw IllegalStateException(
                bi(
                    "云端未返回音频地址（finish_reason=${response.output?.finishReason ?: "空"}）",
                    "No audio URL returned (finish_reason=${response.output?.finishReason ?: "empty"})"
                )
            )
        }

        // 成功拿到音频地址才计入今日用量：此前先记后判，服务端报错的请求也扣了当日额度
        // 只记计费字符数，不记文本内容（规则：日志不得出现课文正文）
        response.usage?.characters?.let {
            LogUtils.i(TAG, "本次计费字符数=$it（${Constants.COSYVOICE_MODEL}）")
            AppSettings.addCloudUsage(Constants.TTS_ENGINE_COSYVOICE, it)
        }
        return url
    }

    /** 服务端业务错误码 → 中文可读；未收录的码原样带出，便于对照官方文档 */
    private fun describeServerError(code: String, message: String?): String = when {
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
        code.startsWith("InvalidParameter") ->
            bi(
                "请求参数被服务端拒绝（$code：${message ?: "无详情"}），通常是音色与模型不匹配",
                "Request rejected ($code: ${message ?: "no details"}). Usually voice/model mismatch."
            )
        else -> bi(
            "云端返回错误（$code：${message ?: "无详情"}）",
            "Cloud error ($code: ${message ?: "no details"})"
        )
    }

    /**
     * 下载临时 URL 指向的 mp3 到缓存文件
     * 该 URL 本身已含签名，不能再带 Authorization 头，故走裸 OkHttp 请求而非 Retrofit
     */
    private suspend fun download(audioUrl: String, target: File): File = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(audioUrl).build()
        val response = NetworkClient.get().newCall(request).execute()
        response.use {
            if (!it.isSuccessful) {
                throw IllegalStateException(
                    bi(
                        "音频下载失败（HTTP ${it.code}）",
                        "Audio download failed (HTTP ${it.code})"
                    )
                )
            }
            val bytes = it.body?.bytes()
            if (bytes == null || bytes.isEmpty()) {
                throw IllegalStateException(
                    bi("音频下载内容为空", "Audio download was empty")
                )
            }
            target.writeBytes(bytes)
        }
        target
    }

    /**
     * 播放 mp3 并挂起到播完
     * MediaPlayer 而不是 AudioTrack：云端返回的是压缩格式，解码交给系统最省事，
     * 也避开 Kokoro 那条常驻 AudioTrack 通道（PCM 流式）与压缩音频的模型冲突
     *
     * 用轮询 isPlaying 而不是 OnCompletionListener：MediaPlayer.stop() 不触发完成回调，
     * 靠回调等结束会让 stop() 之后的协程一直挂着，把互斥锁占满整个兜底超时，
     * 表现为"打断一次后接下来半分钟都不出声"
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

            // 语速靠播放端变速实现（合成恒 1.0 倍速）：调语速不重新请求服务端，不重复扣费。
            // 默认 Stretch 行为保持音调不变，只改快慢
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
        CloudTextPreparer.prepare(text, Constants.COSYVOICE_MAX_TEXT_CHARS, TAG)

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
        // 只停当前播放：正在下载/合成时 speak() 的 catch 会识别 stopRequested 并安静退出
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

    override fun getProviderName(): String = "CosyVoice(${Constants.COSYVOICE_MODEL})"

    override fun takeLastError(): String? {
        val error = lastError
        lastError = null
        return error
    }
}
