package com.english.oralstudy.data.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import com.english.oralstudy.Constants
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.util.bi
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale

/**
 * Kokoro 离线 TTS 提供者（sherpa-onnx 集成，Apache-2.0）
 *
 * 模型：kokoro-multi-lang-v1_0 fp32 完整精度（经典 Kokoro 英文音色集，24kHz 输出）
 * 音色按陪练角色模式区分（英文全部美式，编号见 Constants）：
 *   老师 → af_heart + zf_xiaoxiao；同学 → af_bella + zf_xiaoxiao；朋友 → am_michael + zm_yunjian
 * 中英混合文本按脚本分段合成（英文段用英文音色、中文段用中文音色），拼接后播放
 *
 * 合成粒度（预合成）：generateWithCallback 不可并发，由单个预合成协程顺序把每句合成成
 * 完整 PCM（命中缓存则直接读），经容量 1 的通道把下一句提前算好——播当前句时下一句已在
 * 缓冲，句间无合成停顿。首句要整句合成完才出声（缓存命中则瞬时）。实测音频通道要等缓冲
 * 写满才开始出声，旧版 4 秒缓冲要攒够 4 秒音频才响——短句永远填不满，表现就是"自动朗读
 * 完全没声音"。现缓冲压到 0.5 秒，且每轮朗读新建通道，上轮残留数据不会拖慢本轮
 *
 * 缓存：每条句子的 PCM 以 kokoro|sid|speed|文本 的 SHA-256 存在 filesDir/tts_audio，
 * 命中直接读盘（毫秒级、不占 CPU），重听不再重新合成
 *
 * 播放（规则9）：Kokoro 输出 PCM FloatArray → AudioTrack（ENCODING_PCM_FLOAT）
 * 音频焦点（规则10）：播放前申请，播放结束/stop/release 时释放
 * 语速：所有句子统一按全局 5 档读，引号句不做特殊化处理
 */
class KokoroTtsProvider(private val context: Context) : TtsProvider {

    companion object {
        // 段首段尾残留的引号/括号：Kokoro 中文会把它们念成一团，压在句尾就听不清最后一个字
        // （AI 回复的示范句几乎都套在“”里，所以每段末尾都带一个）。终止标点不在表内，
        // 避免把 好？。” 一次剥光，那样问句语气会退化成陈述句
        private const val SEGMENT_EDGE_NOISE = "“”‘’\"'「」『』【】（）()《》、，：；…—·"

        private const val TAG = "KokoroTtsProvider"

        private val ONES = arrayOf(
            "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
            "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen",
            "seventeen", "eighteen", "nineteen"
        )
        private val TENS = arrayOf(
            "", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"
        )

        // 语言切换/语速切换处的短停顿（0.06 秒 @ 24kHz），比真人句间停顿短，只防衔接生硬
        private const val CHUNK_JOIN_PAUSE_SAMPLES = 1440

        // 自建补充词（常见英文名等基础词典缺失词）：随包 asset，加载前并入英文词典副本（首个词典文件）
        // v2：并入名字 + 派生复数/所有格词形（带正确 /s//z//ᵻz/），改逻辑时改版本号强制重建
        private const val AUG_LEXICON_NAME = "lexicon-us-en-aug-v2.txt"
        private const val EXTRA_LEXICON_ASSET = "kokoro_lexicon_extra.txt"

        /**
         * 播放缓冲 0.5 秒。实测本机 AudioTrack 要等缓冲写满才开始渲染：旧版 4 秒
         * 缓冲要攒够 4 秒音频才出声（短句永远不出声）；0.5 秒缓冲写入约 0.5 秒后
         * 就能开始，留的余量也够吸收句间合成耗时波动
         */
        private const val TRACK_BUFFER_MS = 500

        /**
         * 单段合成的安全长度（字符）。sherpa-onnx v2.0.1 会把整段文本的音频先在 native
         * 里累积成完整缓冲再返回，段落过长会让峰值内存达到数十 MB；故按空行、再按句子
         * 边界把超长文本切成多段，每段仍是"多个完整句子"，语调连贯不受影响
         */
        private const val MAX_CHARS_PER_CALL = 1200

        /**
         * 句子切点（与云端 CloudTextPreparer 同一套语言感知规则）：
         * 中文标点后接汉字才切；英文 .!? 后必须跟空格且下一句以大写字母或引号开头，
         * 这样 3.5 / e.g. / p.m. 不会被切碎
         */
        private val UTTERANCE_END_REGEX =
            Regex("(?<=[。！？])\\s*(?=[\\u4e00-\\u9fa5])|(?<=[.!?])\\s+(?=[\"“A-Z])")

        /** 切出来不足这么多字符的句子并回前一句，避免一句只有两三个词读得零碎 */
        private const val MIN_UTTERANCE_CHARS = 12
    }

    private var tts: OfflineTts? = null

    @Volatile
    private var initStatus: TtsInitStatus = TtsInitStatus.INITIALIZING

    @Volatile
    private var initMessage: String = bi("Kokoro 模型加载中...", "Loading Kokoro model...")

    @Volatile
    private var isSpeakingFlag = false

    // 停止标志：stop() 置位后，合成回调与 AudioTrack 写入循环尽快退出
    @Volatile
    private var stopRequested = false

    // 暂停标志：为 true 时写入循环原地等待（不丢数据），通道也保持暂停；
    // 与 stopRequested 分开，只有 stop() 才算真正打断
    @Volatile
    private var paused = false

    private var playbackJob: Job? = null
    private var audioTrack: AudioTrack? = null

    // 本轮已写入 AudioTrack 的帧数，waitForDrain 用 playbackHeadPosition 对比判断播完
    @Volatile
    private var writtenFrames = 0L

    // 本轮朗读开始时硬件已渲染帧数（常驻通道 head 为累计值，播完判定要对比此起点）
    @Volatile
    private var roundBaseFrames = 0L

    // 首批样本写入后不再重复 play()/轮询诊断
    @Volatile
    private var playStarted = false

    // 逐块回调计时诊断：只记进程内前几句，用来判断 native 是整句算完才回调还是逐块吐
    @Volatile
    private var pieceDiagBudget = 6

    // 出声时刻测量：首批样本写入时间 与 硬件真正播出第一帧的时间差（诊断用）
    @Volatile
    private var playStartMillis = 0L

    @Volatile
    private var audibleLogged = true

    // 本轮 speak 的起点（诊断首帧语音耗时用）
    @Volatile
    private var speakStartMillis = 0L

    // 第一段真实语音已写入（诊断用）
    @Volatile
    private var firstAudioWritten = false

    // 所有 AudioTrack 写入串行化：合成回调线程与播放协程不会交错写
    private val writeLock = Any()

    // 模型加载互斥（防止并发重复加载 326MB 模型）
    private val loadMutex = Mutex()

    // 英文词典词表懒加载（OOV 拼读检测用），加载互斥
    private val lexiconLoadLock = Any()

    @Volatile
    private var enLexiconKeys: Set<String>? = null

    // 词典版本号（取合并词典字节数）：并入缓存 key，词典一变旧音频缓存自动失效
    @Volatile
    private var cacheVersion: String = "0"

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: android.media.AudioFocusRequest? = null
    @Volatile
    private var hasAudioFocus = false

    private val modelDir: File
        get() = File(context.filesDir, Constants.KOKORO_MODEL_DIR)

    init {
        // 异步预加载模型（加载 326MB fp32 模型约需数秒，不阻塞主线程）
        scope.launch { ensureLoaded() }
    }

    /**
     * 每轮朗读新建一条播放通道。实测音频通道要等缓冲写满才开始渲染，
     * 旧通道里可能残留上一轮没播完的数据，直接复用会把本轮的启动时间
     * 拖成"先播旧的、再播新的"；新建 0.5 秒小缓冲通道，写入约 0.5 秒即出声。
     * 旧通道在上一轮结束时已暂停并清空，这里释放掉重建是安全的
     */
    private fun prepareTrackForRound(): AudioTrack {
        releaseAudioTrack()
        val t = createAudioTrack()
        audioTrack = t
        try {
            t.play()
            appendDiag("track created+playing bufFrames=${t.bufferSizeInFrames}")
        } catch (e: IllegalStateException) {
            appendDiag("track play FAIL ${e.message}")
        }
        return t
    }

    /**
     * 确保 OfflineTts 已加载（挂起，加载失败抛异常）
     */
    private suspend fun ensureLoaded() {
        if (tts != null && initStatus == TtsInitStatus.READY) return

        loadMutex.withLock {
            if (tts != null && initStatus == TtsInitStatus.READY) return

            initStatus = TtsInitStatus.INITIALIZING
            initMessage = bi("Kokoro 模型加载中...", "Loading Kokoro model...")

            try {
                val dir = modelDir.absolutePath
                val augLexicon = ensureAugmentedLexicon()
                // 主英文词典用“原文+补充词”的副本作为第一个词典文件（sherpa 只可靠加载首个词典），再跟中文词典
                val enLexiconPath = augLexicon?.absolutePath ?: "$dir/lexicon-us-en.txt"
                val lexiconPaths = "$enLexiconPath,$dir/lexicon-zh.txt"
                // dict/ 与 espeak-ng-data/ 只在完整清单下载完成后存在（旧版只下 8 个文件）。
                // 新版官方注释说这两个字段已忽略，但 TalkChinese 一直带着它们跑中文，
                // 目录在就照传，不存在传空串，避免 native 找不到目录报错
                val dictDir = if (File(dir, "dict").isDirectory) "$dir/dict" else ""
                val espeakDir = if (File(dir, "espeak-ng-data").isDirectory) "$dir/espeak-ng-data" else ""
                val config = OfflineTtsConfig(
                    model = OfflineTtsModelConfig(
                        kokoro = OfflineTtsKokoroModelConfig(
                            model = "$dir/model.onnx",
                            voices = "$dir/voices.bin",
                            tokens = "$dir/tokens.txt",
                            lexicon = lexiconPaths,
                            dataDir = espeakDir,   // deprecated, ignored（官方注释）
                            dictDir = dictDir,     // unused（官方注释）
                            lengthScale = 1.0f
                        ),
                        numThreads = Constants.KOKORO_NUM_THREADS,
                        debug = false,
                        provider = "cpu"
                    ),
                    // 中文数字/日期/电话号码读法规则（官方 Android 示例配置）
                    ruleFsts = "$dir/phone-zh.fst,$dir/date-zh.fst,$dir/number-zh.fst"
                )

                val instance = OfflineTts(assetManager = null, config = config)
                tts = instance
                initStatus = TtsInitStatus.READY
                initMessage = bi("Kokoro 离线 TTS 已就绪", "Kokoro offline TTS ready")
                Log.i(TAG, "Kokoro loaded: sampleRate=${instance.sampleRate()}, " +
                        "numSpeakers=${instance.numSpeakers()}")

                // 预热：进程内第一次调用要分配推理缓冲、拉起线程池，先各合成一个短句，
                // 不让用户第一次朗读替这一步买单（只跑一次，成本几十毫秒到几百毫秒）。
                // 中英文各热一次：两条路径查的词典不同，只热英文时第一句中文仍要付加载成本
                runCatching {
                    val warmAt = System.currentTimeMillis()
                    val samples = listOf(
                        "Hi." to Constants.KOKORO_SID_EN_HEART,
                        "你好。" to Constants.KOKORO_SID_ZH_XIAOXIAO
                    )
                    for ((sample, sid) in samples) {
                        instance.generateWithCallback(
                            text = sample,
                            sid = sid,
                            speed = 1.0f,
                            callback = JniTtsCallback { 1 }
                        )
                    }
                    appendDiag("warmup cost=${System.currentTimeMillis() - warmAt}ms")
                }.onFailure { Log.w(TAG, "warmup failed", it) }
            } catch (e: Throwable) {
                // UnsatisfiedLinkError 等 native 异常也要捕获，走降级提示
                initStatus = TtsInitStatus.ERROR
                initMessage = bi("Kokoro 加载失败：${e.message}", "Kokoro load failed: ${e.message}")
                Log.e(TAG, "Failed to load Kokoro model", e)
            }
        }
    }

    override suspend fun speak(text: String, language: String, roleOverride: String?) {
        if (text.isBlank()) return
        appendDiag("speak() enter len=${text.length}")

        // 等待模型加载完成
        ensureLoaded()
        if (initStatus != TtsInitStatus.READY || tts == null) {
            Log.w(TAG, "Kokoro not ready: $initMessage")
            return
        }

        // 打断上一轮播放，并等旧播放协程完全退出后再建新通道：
        // 旧协程若还在往旧通道写，会和本轮音频叠在一起
        // join 必须带超时：旧协程若卡在 native 合成里 cancel 不掉，无限等待会让
        // 后续所有朗读（含自动朗读）永久阻塞，表现为"不自动播放"
        val previousJob = playbackJob
        stop()
        withTimeoutOrNull(3_000) { previousJob?.join() }
        appendDiag("prevJobJoined=${previousJob == null || previousJob.isCompleted}")
        stopRequested = false
        paused = false
        writtenFrames = 0
        playStarted = false
        audibleLogged = false
        firstAudioWritten = false
        appendDiag("SPEAK start len=${text.length} mode=${AppSettings.conversationMode}")

        val normalSpeed = AppSettings.ttsSpeed

        playbackJob = scope.launch {
            try {
                // 申请音频焦点（规则10）
                if (!requestAudioFocus()) {
                    Log.w(TAG, "Audio focus denied, play anyway")
                }

                isSpeakingFlag = true

                // 按陪练角色模式选择音色
                val mode = roleOverride ?: AppSettings.conversationMode
                val enSid = Constants.KOKORO_EN_SID_BY_MODE[mode] ?: Constants.KOKORO_SID_EN_HEART
                val zhSid = Constants.KOKORO_ZH_SID_BY_MODE[mode] ?: Constants.KOKORO_SID_ZH_XIAOXIAO
                appendDiag("voice mode=$mode enSid=$enSid zhSid=$zhSid")

                val newTrack = prepareTrackForRound()
                speakStartMillis = System.currentTimeMillis()
                playStartMillis = speakStartMillis
                roundBaseFrames = playbackHeadFrames(newTrack)
                markPlaying(newTrack)

                // 先切好句子级清单：第一句合成完就能出声，不必等整段
                val utterances = buildUtterances(text, enSid, zhSid, normalSpeed)
                appendDiag("utterances=${utterances.size}")

                if (utterances.isEmpty()) return@launch

                // 预合成流水线：generateWithCallback 不可并发，故由单协程顺序合成每句，
                // 经容量 1 的通道把"下一句"提前算好——播当前句时下一句已在缓冲，
                // 句间不再有"合成下一句"的停顿
                val audioChannel = Channel<FloatArray>(capacity = 1)
                val producer = scope.launch {
                    try {
                        for (u in utterances) {
                            if (stopRequested) break
                            audioChannel.send(synthesizeFull(u) ?: FloatArray(0))
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "prefetch producer failed", e)
                    } finally {
                        audioChannel.close()
                    }
                }

                try {
                    var first = true
                    for (i in utterances.indices) {
                        if (stopRequested) break
                        if (!first) {
                            writeSamples(newTrack, FloatArray(CHUNK_JOIN_PAUSE_SAMPLES))
                        }
                        first = false
                        val pcm = audioChannel.receiveCatching().getOrNull() ?: break
                        if (pcm.isNotEmpty()) writeSpeech(newTrack, pcm)
                    }
                } finally {
                    producer.cancel()
                    audioChannel.close()
                }

                if (!stopRequested) {
                    // 通道要写满缓冲才出声：音频比缓冲短（比如只念一个词）时补静音，
                    // 否则这轮会一直没声音
                    padToStartThreshold(newTrack)
                    // 等待 AudioTrack 缓冲区播完
                    waitForDrain(newTrack)
                }
            } catch (e: Exception) {
                // 用户主动 stop() 会中断 AudioTrack 写入，属正常打断，不报错
                if (!stopRequested) {
                    Log.e(TAG, "Kokoro speak failed", e)
                    initMessage = bi("朗读失败：${e.message}", "Playback failed: ${e.message}")
                }
            } finally {
                appendDiag("SPEAK done stopRequested=$stopRequested writtenFrames=$writtenFrames")
                isSpeakingFlag = false
                abandonAudioFocus()
            }
        }

        // 等待本轮播放结束（与 SystemTtsProvider 行为一致：speak 返回即播放完成）
        playbackJob?.join()
    }

    /**
     * 一条句子的朗读单元：文本 + 音色 + 语速。缓存键取这三者，合入参完全相同的才会命中
     */
    private data class Utterance(val text: String, val sid: Int, val speed: Float)

    /**
     * 把整条回复切成句子级朗读清单：中英文段（换音色）→ 超长段 → 句子。
     * 离线统一按全局语速读，引号句不再慢读（0.7x 听感一顿一顿，用户已取消）。
     * 句子之间的切点用和云端同一套语言感知规则：英文句点后必须跟空格+大写/引号，
     * 避免把 3.5、p.m. 这类切碎；相邻的超短句并回前一句，防止太碎的片段读得生硬
     */
    private fun buildUtterances(
        text: String,
        enSid: Int,
        zhSid: Int,
        normalSpeed: Float
    ): List<Utterance> {
        val result = mutableListOf<Utterance>()
        // 拼音标注必须在按语言切分之前处理：括号里的 pīn yīn 一旦被划进英文段，
        // 就会被当英文字母逐个拼读出来。练英语不做这步——AI 只在练中文时标拼音，
        // 而转换器会连括号里的英文注释（如 "get up"）一起当非拼音内容删掉
        val converted = if (AppSettings.chinesePractice)
            PinyinSpeechConverter.convert(text, offline = false) else text

        for ((segmentText, isCjk) in splitByScript(converted)) {
            if (segmentText.isBlank()) continue

            val sid = if (isCjk) zhSid else enSid
            // 英文段数字转单词（词典没有数字 token，不转会被整词跳过）
            val whole = if (isCjk) prepareChineseSegment(segmentText)
                else spellOutOovWords(numbersToEnglishWords(sanitizeForTts(segmentText)))
            if (whole.isBlank()) continue

            for (chunk in splitLongText(whole)) {
                for (sentence in splitForSynthesis(chunk)) {
                    result.add(Utterance(sentence, sid, normalSpeed))
                }
            }
        }
        return result
    }

    /**
     * 中文段清洗：不能走 sanitizeForTts（那套会把 % 读成 percent、括号里的中文说明切散）。
     * Kokoro 中文对全角标点更敏感，且句尾没有终止标点时最后一个字会被读得突然收掉，
     * 所以标点统一成全角、再给段尾补一个句号。
     * 补句号前先把段首尾的引号/括号剥掉：残留的 ” 会挤在最后一个字和终止标点之间，
     * 整句收尾就发闷（买单” → 买单。” 是错的，买单。才对）
     */
    private fun prepareChineseSegment(text: String): String {
        val stripped = normalizeChinesePunctuation(PinyinStripper.stripAllLatin(text))
            .replace(Regex("\\s+"), " ")
            .trim()
        val core = stripped.trim { it in SEGMENT_EDGE_NOISE }
        if (core.isBlank()) return core
        val mark = stripped.takeLast(3).lastOrNull { it in "。！？" } ?: '。'
        return if (core.last() in "。！？") core else core + mark
    }

    /** 半角标点转全角，连续英文句点转中文省略号（中文音色按半角读会停顿错乱） */
    private fun normalizeChinesePunctuation(text: String): String {
        val normalized = text.replace(Regex("\\.{2,}"), "……").replace('.', '。')
        return buildString(normalized.length) {
            for (c in normalized) {
                append(
                    when (c) {
                        ',' -> '，'
                        '!' -> '！'
                        '?' -> '？'
                        ';' -> '；'
                        ':' -> '：'
                        else -> c
                    }
                )
            }
        }
    }

    /**
     * 整句合成（不写播放通道）：命中缓存直接返回 PCM；否则 native 逐块回调累积成
     * 完整 PCM 并写缓存。合成失败返回 null，由调用方跳过这一句（不打断整段）。
     * generateWithCallback 不可并发，只由预合成协程顺序调用
     */
    private fun synthesizeFull(u: Utterance): FloatArray? {
        if (stopRequested) return null
        val fileName = CloudAudioCache.fileName(
            engine = "kokoro-${Constants.KOKORO_TTS_CACHE_VERSION}-$cacheVersion",
            voice = "sid${u.sid}-sp${u.speed}",
            text = u.text,
            extension = "pcm"
        )
        CloudAudioCache.find(context, fileName)?.let { file ->
            val cached = readPcm16(file)
            if (cached != null) {
                appendDiag("缓存命中 samples=${cached.size} text=${u.text.take(40)}")
                return cached
            }
        }

        val inst = tts ?: return null
        val parts = ArrayList<FloatArray>(2)
        var samples = 0
        val startAt = System.currentTimeMillis()
        try {
            // 回调必须走 JniTtsCallback 适配器：native 层按精确签名
            // invoke(float[]):Integer 反射查找，Kotlin lambda 签名不匹配会 SIGABRT
            inst.generateWithCallback(
                text = u.text,
                sid = u.sid,
                speed = u.speed,
                callback = JniTtsCallback { buffer ->
                    if (stopRequested) {
                        0 // 返回 0 中止本句后续合成
                    } else {
                        // native 会复用回调缓冲，必须拷贝
                        val piece = buffer.copyOf()
                        parts.add(piece)
                        samples += piece.size
                        if (pieceDiagBudget > 0) {
                            pieceDiagBudget--
                            appendDiag(
                                "piece +${System.currentTimeMillis() - startAt}ms samples=${piece.size}"
                            )
                        }
                        if (stopRequested) 0 else 1
                    }
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Synthesis failed", e)
            appendDiag("FAIL sid=${u.sid} text=${u.text.take(80)} err=${e.message}")
            return null
        }
        appendDiag(
            "sid=${u.sid} pieces=${parts.size} samples=$samples speed=${u.speed} " +
                    "cost=${System.currentTimeMillis() - startAt}ms text=${u.text.take(80)}"
        )
        if (samples == 0 || stopRequested) return null

        val pcm = FloatArray(samples)
        var offset = 0
        for (part in parts) {
            part.copyInto(pcm, offset)
            offset += part.size
        }
        runCatching {
            CloudAudioCache.create(context, fileName).writeBytes(floatToPcm16(pcm))
        }.onFailure { Log.w(TAG, "写离线朗读缓存失败", it) }
        return pcm
    }

    /**
     * 往播放通道写一段语音；第一段写入时记下"首帧语音"耗时（从 speak 开始算），诊断用
     */
    private fun writeSpeech(track: AudioTrack, samples: FloatArray) {
        synchronized(writeLock) {
            writeSamplesRaw(track, samples)
            if (!firstAudioWritten) {
                firstAudioWritten = true
                appendDiag("首帧语音 +${System.currentTimeMillis() - speakStartMillis}ms")
            }
        }
    }

    /**
     * 本机 AudioTrack 要等缓冲写满才开始渲染（实测：缓冲 0.5 秒要写约 0.5 秒音频
     * 才出声）。整轮音频比缓冲短时补静音把缓冲填满，否则会出现"读完了但没声音"
     */
    private fun padToStartThreshold(track: AudioTrack) {
        val bufferFrames = try {
            track.bufferSizeInFrames.toLong()
        } catch (e: Exception) {
            0L
        }
        if (bufferFrames <= 0) return
        // 多补半块，确保越过"写满才启动"的门槛
        val pad = bufferFrames + CHUNK_JOIN_PAUSE_SAMPLES / 2 - writtenFrames
        if (pad > 0) {
            appendDiag("pad silence=$pad")
            writeSamples(track, FloatArray(pad.toInt()))
        }
    }

    /** 缓存用 16 位 PCM（体积是 float32 的一半），读写端保持同一字节序 */
    private fun floatToPcm16(samples: FloatArray): ByteArray {
        val bytes = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            val v = (samples[i].coerceIn(-1f, 1f) * 32767f).toInt()
            bytes[i * 2] = (v and 0xFF).toByte()
            bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        return bytes
    }

    private fun readPcm16(file: File): FloatArray? {
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        if (bytes.size < 2 || bytes.size % 2 != 0) return null
        val out = FloatArray(bytes.size / 2)
        for (i in out.indices) {
            val lo = bytes[i * 2].toInt() and 0xFF
            val hi = (bytes[i * 2 + 1].toInt() and 0xFF) shl 8
            out[i] = (hi or lo).toShort().toInt() / 32768f
        }
        return out
    }

    /**
     * 句内切分：英文句点后必须跟空格+大写/引号才切，中文标点后接汉字才切，
     * 3.5、e.g.、p.m. 这类不会被切碎；切出的超短句（<12 字符）并回前一句
     */
    private fun splitForSynthesis(text: String): List<String> {
        val parts = text.split(UTTERANCE_END_REGEX)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (parts.size <= 1) return parts

        val merged = mutableListOf<String>()
        for (part in parts) {
            val last = merged.lastOrNull()
            if (last != null && last.length < MIN_UTTERANCE_CHARS) {
                val glue = if (last.last().isCjkStopPunct()) "" else " "
                merged[merged.size - 1] = "$last$glue$part"
            } else {
                merged.add(part)
            }
        }
        return merged
    }

    private fun Char.isCjkStopPunct(): Boolean = this in "。！？；"

    /**
     * 首批样本写入后确保通道处于 play 状态，并启动出声轮询（诊断用）
     * @return false 表示通道异常，本轮合成应立即中止
     */
    private fun markPlaying(track: AudioTrack): Boolean {
        if (playStarted) return true
        playStarted = true
        playStartMillis = System.currentTimeMillis()
        return try {
            // 常驻通道创建时已 play；被系统暂停等异常态才补 play
            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                track.play()
            }
            appendDiag("track play() after first write")
            startHeadPolling(track)
            true
        } catch (e: IllegalStateException) {
            appendDiag("track play FAIL ${e.message}")
            false
        }
    }

    /** 轮询硬件已渲染帧数，记录音频通道启动曲线（诊断首音延迟用） */
    private fun startHeadPolling(track: AudioTrack) {
        val t0 = playStartMillis
        val base = roundBaseFrames
        scope.launch {
            var i = 0
            while (i < 40) {
                delay(200)
                val head = try {
                    playbackHeadFrames(track)
                } catch (e: Exception) {
                    -1L
                }
                appendDiag("headPoll +${System.currentTimeMillis() - t0}ms head=$head")
                if (head > base) break
                i++
            }
        }
    }

    /** 硬件累计已渲染帧数（getPlaybackHeadPosition 按无符号 32 位计数） */
    private fun playbackHeadFrames(track: AudioTrack): Long =
        try {
            track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
        } catch (e: Exception) {
            0L
        }

    /**
     * 写入 PCM Float 样本，stopRequested 或播放通道失效时提前退出。
     * 用非阻塞写 + 轮询：保证 stop() 后回调能立即返回，
     * 否则 native 合成线程会卡在回调里导致后续所有朗读卡死。
     * PAUSED 表示用户已 stop()，直接退出
     */
    private fun writeSamples(track: AudioTrack, samples: FloatArray) {
        synchronized(writeLock) { writeSamplesRaw(track, samples) }
    }

    /** 真正写入的实现；调用方必须持有 writeLock（合成回调与句间停顿可能在不同线程） */
    private fun writeSamplesRaw(track: AudioTrack, samples: FloatArray) {
        var offset = 0
        while (offset < samples.size && !stopRequested) {
            // 用户暂停：原地等待而不是丢弃这段音频，恢复后从同一位置接着写
            if (paused) {
                try {
                    Thread.sleep(10)
                } catch (e: InterruptedException) {
                    return
                }
                continue
            }
            // 非暂停标志下通道却是暂停态：stop() 已结束本轮，直接退出
            if (track.playState == AudioTrack.PLAYSTATE_PAUSED) return
            val written = try {
                track.write(samples, offset, samples.size - offset, AudioTrack.WRITE_NON_BLOCKING)
            } catch (e: Exception) {
                return // track 已 release/stop
            }
            if (written < 0) return // track 已 release/stop
            if (written == 0) {
                // 缓冲满：等播放消耗一点再写
                try {
                    Thread.sleep(10)
                } catch (e: InterruptedException) {
                    return
                }
                continue
            }
            offset += written
            writtenFrames += written
            // 硬件真正播出本轮第一帧的时刻（诊断首音延迟用）
            if (!audibleLogged && playbackHeadFrames(track) > roundBaseFrames) {
                audibleLogged = true
                appendDiag("AUDIBLE lagMs=${System.currentTimeMillis() - playStartMillis}")
            }
        }
    }

    /**
     * 等待 AudioTrack 把缓冲区内剩余数据播完。
     * 判定用"本轮增量已播完"而不是累计值（累计 head 恒大于单轮写入量，会误判立即播完），
     * 兜底时长按本轮实际写入样本推算（旧版写死 15 秒，长段落会被提前掐断）
     */
    private fun waitForDrain(track: AudioTrack) {
        val audioMs = writtenFrames * 1000L / Constants.KOKORO_SAMPLE_RATE
        var deadline = System.currentTimeMillis() + audioMs + 5_000
        while (!stopRequested) {
            // 暂停期间通道是暂停态，不能当成"播完了"；顺延兜底时间
            if (paused) {
                deadline += 50
                try {
                    Thread.sleep(50)
                } catch (e: InterruptedException) {
                    break
                }
                continue
            }
            if (System.currentTimeMillis() >= deadline) break
            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) break
            if (playbackHeadFrames(track) - roundBaseFrames >= writtenFrames) break
            try {
                Thread.sleep(50)
            } catch (e: InterruptedException) {
                break
            }
        }
    }

    /**
     * 朗读前清洗，目标"像真人念课本"：
     * - 剥离网址、emoji（不发音）
     * - 下划线空档读 blank（填空题）
     * - 数学/符号转单词：+ plus、- minus、× times、÷ divided by、= equals、
     *   < less than、> greater than、% percent、$ dollars、& and、@ at
     *   减号/星号/斜杠只在数字语境转数学词，避免破坏 twenty-one 这类连字符词与 Markdown
     * - 双引号/括号/Markdown 残留符号替换为空格：sherpa-onnx v2.0.1 分词器只按空格和 ,.!?:; 切词，
     *   符号粘在单词上会整词查词典失败被静默跳过（offline-tts-kokoro-impl.h 的 OOV word skipped）
     * - 弯引号 ' 转直引号（词典里是 don't 这种直引号形式）
     * 双引号字符本身也要去掉，否则会粘在单词上导致整词查不到
     */
    private fun sanitizeForTts(text: String): String {
        var s = text
        // 剥离网址（http/https/www），避免把网址当单词乱读
        s = s.replace(Regex("(https?://|www\\.)\\S+", RegexOption.IGNORE_CASE), " ")
        // 剥离 emoji 及变体选择符/零宽连接符
        s = s.replace(Regex("[\\x{1F300}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]"), " ")
        // 弯 apostrophe → 直
        s = s.replace("’", "'")
        // 金额 $5 → 5 dollars（数字后置符合真人读法）；剩余 $ → dollars
        s = s.replace(Regex("\\$\\s*(\\d+)"), "\$1 dollars ")
        s = s.replace("\$", " dollars ")
        // 数学符号（数字语境）：减号/星号/斜杠/小于/大于只在数字间转数学词
        s = s.replace(Regex("(?<=\\d)\\s*-\\s*(?=\\d)"), " minus ")
        s = s.replace(Regex("(?<=\\s)-(?=\\s)"), " minus ")
        s = s.replace(Regex("(?<=\\d)\\s*\\*\\s*(?=\\d)"), " times ")
        s = s.replace(Regex("(?<=\\d)\\s*/\\s*(?=\\d)"), " divided by ")
        s = s.replace(Regex("(?<=\\d)\\s*<\\s*(?=\\d)"), " less than ")
        s = s.replace(Regex("(?<=\\d)\\s*>\\s*(?=\\d)"), " greater than ")
        // 数学符号（无条件）：+ = × ÷ −(U+2212) % & @
        s = s.replace("+", " plus ")
        s = s.replace("=", " equals ")
        s = s.replace("×", " times ")
        s = s.replace("÷", " divided by ")
        s = s.replace("−", " minus ")
        s = s.replace("%", " percent ")
        s = s.replace("&", " and ")
        s = s.replace("@", " at ")
        // 剩余斜杠（and/or、路径）→ 空格，避免整词 OOV
        s = s.replace("/", " ")
        // 下划线空档 → blank：连续下划线，或前后有空格的单个下划线
        s = s.replace(Regex("_{2,}"), " blank ")
        s = s.replace(Regex("(?<=\\s)_(?=\\s)"), " blank ")
        // 双引号/括号/Markdown 残留符号 → 空格（含剩余的单 _ 和 *）
        s = s.replace(Regex("[“”\"()\\[\\]{}<>*#`>|~_\\\\]"), " ")
        // 破折号 → 空格（停顿）
        s = s.replace(Regex("[—–]"), " ")
        // 合并空白
        return s.replace(Regex("\\s+"), " ").trim()
    }

    /**
     * 超长文本按边界切成多段，每段仍由多个完整句子组成（语调连贯不受影响），
     * 目的是限制 native 层累积的音频缓冲大小。边界优先级：空行 > 换行 > 句子结束标点 > 空格
     */
    private fun splitLongText(text: String): List<String> {
        if (text.length <= MAX_CHARS_PER_CALL) return listOf(text)

        val breaks = Regex("[。！？；!?;\\n]+\\s*")
        val pieces = mutableListOf<String>()
        var last = 0
        for (m in breaks.findAll(text)) {
            val end = m.range.last + 1
            if (end - last >= MAX_CHARS_PER_CALL) {
                pieces.add(text.substring(last, end))
                last = end
            }
        }
        if (last < text.length) pieces.add(text.substring(last))

        val result = mutableListOf<String>()
        for (p in pieces) {
            if (p.length <= MAX_CHARS_PER_CALL) {
                result.add(p.trim())
                continue
            }
            // 极端情况：整段没有可用标点，退化为按空格切，再不行硬切
            var rest = p
            while (rest.length > MAX_CHARS_PER_CALL) {
                val cut = rest.lastIndexOf(' ', MAX_CHARS_PER_CALL).let {
                    if (it <= 0) MAX_CHARS_PER_CALL else it
                }
                result.add(rest.substring(0, cut).trim())
                rest = rest.substring(cut)
            }
            if (rest.isNotBlank()) result.add(rest.trim())
        }
        return result.filter { it.isNotEmpty() }
    }

    /**
     * 英文段数字转英文单词：词典里没有 "3" 这种 token，数字会被整词跳过。
     * 千分位（1,000）、小数（3.14）、年份（1998/2005/2024）按真人读法转写，
     * 逐位转写会把 3.14 读成 "three. fourteen"
     */
    private fun numbersToEnglishWords(text: String): String {
        // 先去千分位逗号：1,000,000 → 1000000（逗号后正好三位数字才算千分位）
        val normalized = text.replace(Regex("(?<=\\d),(?=\\d{3}(?!\\d))"), "")
        return normalized.replace(Regex("(?<![\\p{L}\\p{N}])(\\d+)(?:\\.(\\d+))?(?![\\p{L}\\p{N}])")) { m ->
            val intPart = m.groupValues[1]
            val fracPart = m.groupValues[2]
            val head = readInteger(intPart)
            if (fracPart.isEmpty()) {
                head
            } else {
                // 小数部分逐位读：3.14 → three point one four
                val digits = fracPart.map { digitWord(it) }.joinToString(" ")
                "$head point $digits"
            }
        }
    }

    private fun readInteger(digits: String): String {
        val n = digits.toLongOrNull() ?: return digits
        // 四位数落在常见年份区间时按年份读（2024 → twenty twenty-four）
        if (digits.length == 4 && n in 1100..2099) return yearWords(n)
        return intToWords(n)
    }

    private fun yearWords(n: Long): String {
        val hi = n / 100
        val lo = n % 100
        return when {
            n == 2000L -> "two thousand"
            n in 2001..2009 -> "two thousand ${intToWords(lo)}"
            lo == 0L -> "${intToWords(hi)} hundred"
            lo < 10 -> "${intToWords(hi)} oh ${intToWords(lo)}"   // 1905 → nineteen oh five
            else -> "${intToWords(hi)} ${intToWords(lo)}"          // 1998 → nineteen ninety-eight
        }
    }

    private fun digitWord(c: Char): String =
        if (c in '0'..'9') ONES[c - '0'] else c.toString()

    private fun intToWords(n: Long): String {
        if (n == 0L) return "zero"
        val negative = n < 0
        var rest = if (negative) -n else n

        fun under1000(v: Long): String {
            val sb = StringBuilder()
            val h = v / 100
            val r = v % 100
            if (h > 0) sb.append(ONES[h.toInt()]).append(" hundred")
            if (r > 0) {
                if (sb.isNotEmpty()) sb.append(' ')
                if (r < 20) {
                    sb.append(ONES[r.toInt()])
                } else {
                    sb.append(TENS[(r / 10).toInt()])
                    if (r % 10 != 0L) sb.append('-').append(ONES[(r % 10).toInt()])
                }
            }
            return sb.toString()
        }

        val parts = mutableListOf<String>()
        val billion = rest / 1_000_000_000
        if (billion > 0) { parts.add(under1000(billion) + " billion"); rest %= 1_000_000_000 }
        val million = rest / 1_000_000
        if (million > 0) { parts.add(under1000(million) + " million"); rest %= 1_000_000 }
        val thousand = rest / 1_000
        if (thousand > 0) { parts.add(under1000(thousand) + " thousand"); rest %= 1_000 }
        if (rest > 0) parts.add(under1000(rest))
        return if (negative) "minus " + parts.joinToString(" ") else parts.joinToString(" ")
    }

    /** 切词：字母/数字核心 + 词内撇号/连字符；两侧标点、引号不粘进词里（避免引号句被当生词） */
    private val tokenRegex = Regex("[\\p{L}\\p{N}]+(?:['\\-][\\p{L}\\p{N}]+)*")

    /**
     * 词典外(OOV)英文词分层兜底：sherpa-onnx v2.0.1 对词典查不到的词会静默跳过
     * （offline-tts-kokoro-impl.h 的 "OOV word skipped"）。按优先级尽量让每个词出声：
     *  1) 词典（含补充词典）里有的词原样保留；
     *  2) 撇号词去掉 's/尾撇号，按词根读（character's→character，Emma's→Emma）；
     *  3) 变形词去词尾(s/es/ed/ing)回退到词典词根（characters→character，students→student）；
     *  4) 仍无解才逐字母拼读（词典含单字母 a-z，发音即字母名）。
     * 撇号会统一成半角 ' 再处理。
     */
    private fun spellOutOovWords(text: String): String {
        val keys = englishLexiconKeys()
        if (keys.isEmpty()) return text
        val src = text
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('`', '\'')
        val out = StringBuilder(src.length + 32)
        var last = 0
        for (m in tokenRegex.findAll(src)) {
            out.append(src, last, m.range.first)
            out.append(resolveToken(m.value, keys))
            last = m.range.last + 1
        }
        out.append(src, last, src.length)
        return out.toString()
    }

    private fun resolveToken(token: String, keys: Set<String>): String {
        if (token.lowercase(Locale.ROOT) in keys) return token
        // 连字符词：逐段解析后空格拼接
        if (token.contains('-')) {
            val parts = token.split('-').filter { it.isNotEmpty() }
            if (parts.size > 1) return parts.joinToString(" ") { resolveToken(it, keys) }
        }
        // 撇号词：所有格 X's / 复数所有格 Xs' 的 /s//z//ᵻz/ 与复数同音，
        // 优先映射到派生复数词形（保住词尾音），再退回词根
        val apos = token.indexOf('\'')
        if (apos >= 0) {
            val base = token.substring(0, apos).trim('\'')
            if (base.isNotEmpty()) {
                pluralKey(base.lowercase(Locale.ROOT))?.let { pk -> if (pk in keys) return pk }
                return resolveToken(base, keys)
            }
            val rest = token.trim('\'')
            if (rest.isNotEmpty()) return resolveToken(rest, keys)
        }
        // 变形词回退到词典里的词根
        lemmaOf(token, keys)?.let { return it }
        // 最后兜底：逐字母拼读
        return spellLetters(token)
    }

    /** 去常见词尾找词典里的词根；找不到返回 null */
    private fun lemmaOf(word: String, keys: Set<String>): String? {
        val lower = word.lowercase(Locale.ROOT)
        fun has(w: String) = w.isNotEmpty() && w.lowercase(Locale.ROOT) in keys
        // 复数 / 第三人称 -s、-es
        if (lower.length > 3 && lower.endsWith("s")) {
            if (has(lower.dropLast(1))) return word.dropLast(1)
            if (lower.endsWith("es") && lower.length > 4 && has(lower.dropLast(2))) return word.dropLast(2)
        }
        // 过去式 -ed（含补回哑音 e：liked→like）
        if (lower.length > 4 && lower.endsWith("ed")) {
            val drop2 = lower.dropLast(2)
            if (has(drop2)) return word.dropLast(2)
            if (has(drop2 + "e")) return word.dropLast(2) + "e"
        }
        // 进行时 -ing（含补回哑音 e：making→make）
        if (lower.length > 5 && lower.endsWith("ing")) {
            val drop3 = lower.dropLast(3)
            if (has(drop3 + "e")) return word.dropLast(3) + "e"
            if (has(drop3)) return word.dropLast(3)
        }
        return null
    }

    private fun spellLetters(word: String): String {
        val sb = StringBuilder()
        for (ch in word) {
            if (ch in 'a'..'z' || ch in 'A'..'Z') {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(ch.lowercaseChar())
            }
        }
        // 纯非字母 token（数字残留等）原样返回，交给下游处理
        return if (sb.isEmpty()) word else sb.toString()
    }

    /** 懒加载英文词典词表（基础词典 + 补充词典，取每行首个 token），用于 OOV 判定 */
    private fun englishLexiconKeys(): Set<String> {
        enLexiconKeys?.let { return it }
        synchronized(lexiconLoadLock) {
            enLexiconKeys?.let { return it }
            val keys = HashSet<String>(180_000)
            loadLexiconKeys(File(modelDir, "lexicon-us-en.txt"), keys)
            loadLexiconKeys(File(modelDir, AUG_LEXICON_NAME), keys)
            enLexiconKeys = keys
            return keys
        }
    }

    private fun loadLexiconKeys(file: File, into: MutableSet<String>) {
        if (!file.exists()) return
        runCatching {
            file.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (line.isEmpty()) continue
                    val sp = line.indexOf(' ')
                    val word = if (sp > 0) line.substring(0, sp) else line
                    if (word.isNotEmpty()) into.add(word.lowercase(Locale.ROOT))
                }
            }
        }.onFailure { Log.w(TAG, "加载词典失败 ${file.name}", it) }
    }

    /**
     * 构建“英文词典副本”= 原文全文 + 补充词（常见英文名）+ 派生的复数/第三人称词形。
     * 为什么要并入主词典：sherpa 只可靠加载词典列表里的第一个文件，单独放第三个词典不会生效。
     * 为什么派生复数：词典缺 "characters" 这类词形时，旧逻辑只按词根读，词尾 /s//z//ᵻz/ 丢失；
     * 现在按真实音系规则生成，所有格 X's 在解析时映射到同音的复数词形，词尾音得以保留。
     * 原词典 lexicon-us-en.txt 不动（下载大小校验不受影响）；副本缺失时重建；副本变化会推进
     * 缓存版本号（engine 带版本），使旧的“缺词/缺尾音”音频缓存失效、强制重合成。
     */
    private fun ensureAugmentedLexicon(): File? {
        val base = File(modelDir, "lexicon-us-en.txt")
        if (!base.exists()) return null
        val aug = File(modelDir, AUG_LEXICON_NAME)
        if (aug.exists() && aug.length() > base.length()) {
            cacheVersion = aug.length().toString()
            return aug
        }
        val extraText = runCatching {
            context.assets.open(EXTRA_LEXICON_ASSET).use { String(it.readBytes(), Charsets.UTF_8) }
        }.getOrNull()

        // 基础词典已有词形，避免生成重复键
        val known = HashSet<String>(220_000)
        base.bufferedReader().useLines { lines ->
            for (l in lines) {
                val sp = l.indexOf(' ')
                if (sp > 0) known.add(l.substring(0, sp))
            }
        }

        val tmp = File(modelDir, "$AUG_LEXICON_NAME.tmp")
        return try {
            tmp.bufferedWriter().use { out ->
                // 1) 原词典全文
                base.bufferedReader().useLines { lines ->
                    for (l in lines) { out.write(l); out.write("\n") }
                }
                // 2) 补充词（常见英文名）原文照抄
                if (!extraText.isNullOrBlank()) {
                    out.write(extraText)
                    if (!extraText.endsWith("\n")) out.write("\n")
                }
                // 3) 派生复数/第三人称词形（补缺词形，带正确 /s//z//ᵻz/）
                fun emitPlural(word: String, phones: String) {
                    val w = word.lowercase(Locale.ROOT)
                    if (w.length < 3 || w.any { it !in 'a'..'z' }) return
                    val pk = pluralKey(w) ?: return
                    if (pk in known) return
                    out.write(pk); out.write(" "); out.write(phones.trim())
                    out.write(" "); out.write(pluralSibilant(phones)); out.write("\n")
                    known.add(pk)
                }
                base.bufferedReader().useLines { lines ->
                    for (l in lines) {
                        val sp = l.indexOf(' ')
                        if (sp > 0) emitPlural(l.substring(0, sp), l.substring(sp + 1))
                    }
                }
                if (!extraText.isNullOrBlank()) {
                    extraText.lineSequence().forEach { line ->
                        val t = line.trim()
                        if (t.isEmpty()) return@forEach
                        val sp = t.indexOf(' ')
                        if (sp > 0) emitPlural(t.substring(0, sp), t.substring(sp + 1))
                    }
                }
            }
            if (aug.exists()) aug.delete()
            if (!tmp.renameTo(aug)) { tmp.delete(); return null }
            enLexiconKeys = null                       // 词表重建
            cacheVersion = aug.length().toString()     // 词典变了，旧音频缓存失效
            appendDiag("aug lexicon ready bytes=${aug.length()} extra=${extraText?.length ?: 0}")
            aug
        } catch (e: Exception) {
            Log.w(TAG, "构建合并词典失败", e)
            tmp.delete()
            null
        }
    }

    /**
     * 派生复数/第三人称 -s 的拼写键；返回 null 表示不生成
     * （单复数同形的 -s 结尾词多半已在词典里，跳过以免生成 "teacherses" 这类垃圾键）
     */
    private fun pluralKey(w: String): String? {
        if (w.length < 3) return null
        if (w.endsWith("s")) return null
        return when {
            w.endsWith("x") || w.endsWith("z") || w.endsWith("ch") || w.endsWith("sh") -> w + "es"
            w.endsWith("y") && w[w.length - 2] !in "aeiou" -> w.dropLast(1) + "ies"
            else -> w + "s"
        }
    }

    /**
     * 复数/第三人称 -s 的音素：词尾为咝音接 "ᵻ z"（与词典一致，如 boxes=b ˈ ɑ k s ᵻ z），
     * 词尾清辅音接 "s"，其余（元音/浊辅音）接 "z"
     */
    private fun pluralSibilant(phones: String): String {
        var last = ""
        for (t in phones.split(' ')) {
            if (t.isNotEmpty() && t != "ˈ" && t != "ˌ" && t != "ː") last = t
        }
        return when (last) {
            "s", "z", "ʃ", "ʒ", "ʧ", "ʤ" -> "ᵻ z"
            "p", "t", "k", "f", "θ" -> "s"
            else -> "z"
        }
    }

    /**
     * 合成诊断日志（MIUI 默认不向 logcat 输出 APP 日志，故写文件供 adb 拉取分析）
     */
    private fun appendDiag(line: String) {
        try {
            val f = File(context.filesDir, "tts_diag.log")
            if (f.length() > 512 * 1024) f.delete()
            f.appendText("${System.currentTimeMillis()} $line\n")
        } catch (e: Exception) {
            Log.w(TAG, "appendDiag failed", e)
        }
    }

    /**
     * 按中英文脚本把文本切分为 (片段, 是否CJK) 列表
     * 英文段用美式女声、中文段用普通话女声 —— 满足规则4的双音色要求
     * 标点/空格/数字等中性字符不触发切分，跟随当前语言段，
     * 避免中文被逗号、空格、Markdown 残留切成碎片导致节奏断裂
     */
    private fun splitByScript(text: String): List<Pair<String, Boolean>> {
        val segments = mutableListOf<Pair<String, Boolean>>()
        val builder = StringBuilder()
        val leadingNeutral = StringBuilder()
        var currentIsCjk: Boolean? = null

        for (ch in text) {
            val script: Boolean? = when {
                isCjkChar(ch) -> true
                ch.isLetter() -> false
                else -> null // 中性字符：跟随当前语言段
            }
            if (script == null) {
                if (currentIsCjk == null) leadingNeutral.append(ch) else builder.append(ch)
                continue
            }
            if (currentIsCjk == null) {
                currentIsCjk = script
                builder.append(leadingNeutral)
                leadingNeutral.setLength(0)
            } else if (script != currentIsCjk) {
                if (builder.isNotBlank()) {
                    segments.add(builder.toString() to currentIsCjk)
                }
                builder.setLength(0)
                currentIsCjk = script
            }
            builder.append(ch)
        }
        if (builder.isNotBlank() && currentIsCjk != null) {
            segments.add(builder.toString() to currentIsCjk)
        }
        return segments
    }

    /**
     * 是否为中文字符（含中文标点、全角符号）
     */
    private fun isCjkChar(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF ||      // CJK 统一汉字
                code in 0x3400..0x4DBF ||      // CJK 扩展 A
                code in 0x3000..0x303F ||      // 中文标点
                code in 0xFF00..0xFFEF         // 全角字符
    }

    /**
     * 创建 24kHz 单声道 PCM Float AudioTrack（规则9），缓冲 0.5 秒。
     * 实测本机通道要等缓冲写满才开始渲染，缓冲越大首音越晚；0.5 秒既能让
     * 首音在约 1 秒内出来，又留出吸收句间合成波动的余量
     */
    private fun createAudioTrack(): AudioTrack {
        val minBuffer = AudioTrack.getMinBufferSize(
            Constants.KOKORO_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        val bufferSize = (minBuffer * 2).coerceAtLeast(
            Constants.KOKORO_SAMPLE_RATE * 4 * TRACK_BUFFER_MS / 1000
        )

        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(Constants.KOKORO_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun releaseAudioTrack() {
        try {
            audioTrack?.release()
        } catch (e: Exception) {
            Log.w(TAG, "releaseAudioTrack failed", e)
        }
        audioTrack = null
    }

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
            .setOnAudioFocusChangeListener { /* 焦点被抢占时 stop() 由调用方处理 */ }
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
        playbackJob?.cancel()
        playbackJob = null
        // 先暂停再 flush：flush 只对暂停/停止状态的通道生效；本轮通道对象
        // 留到下一轮朗读开始时再释放，避免和正在执行的合成回调抢对象
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            writtenFrames = 0
        } catch (e: Exception) {
            Log.w(TAG, "stop: AudioTrack pause/flush failed", e)
        }
        abandonAudioFocus()
    }

    override fun supportsPause(): Boolean = true

    /**
     * 暂停：只暂停通道与写入，不取消播放协程——缓冲里的音频和合成进度都保留
     */
    override fun pause() {
        if (playbackJob?.isActive != true) return
        paused = true
        runCatching { audioTrack?.pause() }
    }

    override fun resume() {
        if (!paused) return
        paused = false
        runCatching { audioTrack?.play() }
    }

    override fun isSpeaking(): Boolean = isSpeakingFlag

    override fun getInitStatus(): TtsInitStatus = initStatus

    override fun getInitStatusMessage(): String = initMessage

    override fun getProviderName(): String = "Kokoro(sherpa-onnx)"

    /**
     * 释放全部资源（页面销毁/删除模型时调用，规则10）
     */
    fun release() {
        stop()
        releaseAudioTrack()
        try {
            tts?.release()
        } catch (e: Exception) {
            Log.w(TAG, "release failed", e)
        }
        tts = null
        initStatus = TtsInitStatus.INITIALIZING
    }
}
