package com.english.oralstudy.ui.viewmodel

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkRequest
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.english.oralstudy.Constants
import com.english.oralstudy.data.audio.AudioRecorder
import com.english.oralstudy.data.dictionary.WordEntry
import com.english.oralstudy.data.dictionary.WordLookupCache
import com.english.oralstudy.data.dictionary.WordLookupState
import com.english.oralstudy.data.llm.DeepSeekBalance
import com.english.oralstudy.data.llm.DeepSeekProvider
import com.english.oralstudy.data.llm.LlmMessage
import com.english.oralstudy.data.llm.LlmProvider
import com.english.oralstudy.data.llm.LlmRequest
import com.english.oralstudy.data.llm.PromptSet
import com.english.oralstudy.data.PracticeStats
import com.english.oralstudy.data.PracticeStatsLoader
import com.english.oralstudy.data.local.db.AppDatabase
import com.english.oralstudy.data.local.entity.Chunk
import com.english.oralstudy.data.local.entity.Conversation
import com.english.oralstudy.data.local.entity.Document
import com.english.oralstudy.data.local.entity.Lesson
import com.english.oralstudy.data.local.entity.Message
import com.english.oralstudy.data.local.entity.UsageRecord
import com.english.oralstudy.data.processor.DocumentProcessor
import com.english.oralstudy.data.processor.PracticeSchedule
import com.english.oralstudy.data.processor.PracticeScheduleBuilder
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.data.settings.ExplanationMode
import com.english.oralstudy.data.settings.PracticeLanguage
import com.english.oralstudy.data.stt.SttEngine
import com.english.oralstudy.data.tts.TtsInitStatus
import com.english.oralstudy.data.tts.TtsManager
import com.english.oralstudy.data.tts.TtsProvider
import com.english.oralstudy.util.LogUtils
import com.english.oralstudy.util.TextSearcher
import com.english.oralstudy.util.bi
import com.english.oralstudy.util.toUserFriendlyMessage
import com.google.gson.Gson
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException

private val NUMBERED_HEADING =
    Regex("""^\s*(第\s*\d+\s*[章节课]|Lesson\s+\d+|Unit\s+\d+)""", RegexOption.IGNORE_CASE)

private const val COVERAGE_HISTORY_ROUNDS = 3
private const val MAX_COVERAGE_HOLDS = 3
private const val COVERAGE_BATCH_SIZE = 3

private data class BatchWindow(
    val currentStart: Int,
    val currentEnd: Int,
    val nextStart: Int?,
    val nextEnd: Int?
)

private val PRACTICE_STATUS_REGEX =
    Regex("\\[\\[(GO|WAIT|FIX|TANGENT)]]", RegexOption.IGNORE_CASE)

private fun practiceStatusOf(text: String): String? =
    PRACTICE_STATUS_REGEX.find(text)?.groupValues?.get(1)?.uppercase()

private fun stripPracticeStatus(text: String): String =
    PRACTICE_STATUS_REGEX.replace(text, "").trimStart()

/** 无效回复的本地兜底：复用上一轮问题/示范句，不调用 DeepSeek */
private fun localReengageReply(chinese: Boolean, lastAssistant: String?): String {
    val lines = lastAssistant?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
    val question = lines.lastOrNull { '?' in it || '？' in it }
    val model = lines.lastOrNull { line ->
        (line.startsWith("（") && line.endsWith("）")) ||
            (line.startsWith("(") && line.endsWith(")"))
    }
    return if (chinese) {
        buildString {
            append("我们先停在刚才的问题上。")
            if (question != null) append("\n刚才的问题是：$question")
            if (model != null) append("\n可以照着说：$model")
            append("\n再用自己的话说一次；如果不会，就说“不会”，我会示范。")
        }
    } else {
        buildString {
            append("Let's stay on the last question.")
            if (question != null) append("\nThe question was: $question")
            if (model != null) append("\nYou can say: $model")
            append("\nTry it once in your own words; if you're stuck, say \"I don't know\" and I'll model it.")
        }
    }
}

private fun summarizeOlderHistory(
    history: List<Pair<String, String>>,
    chinese: Boolean,
    keepRaw: Int = 3
): String {
    if (history.size <= keepRaw) return ""
    val older = history.dropLast(keepRaw).takeLast(6)
        .map { it.first.trim().take(80) }
        .filter { it.isNotBlank() }
    if (older.isEmpty()) return ""
    return if (chinese) {
        "更早对话摘要（只用于衔接，不要复述）：\n" + older.joinToString("\n") { "- $it" }
    } else {
        "Earlier conversation summary (for continuity only; do not recite):\n" +
            older.joinToString("\n") { "- $it" }
    }
}

private fun extractJsonObject(text: String): String? {
    val start = text.indexOf('{')
    val end = text.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    return text.substring(start, end + 1)
}

/** 太短或明确的“不会/不知道”不算接上当前批，避免把下一批材料交给模型 */
private fun looksLikeNonAnswer(text: String, chinese: Boolean): Boolean {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return true
    if (chinese) {
        return listOf("不知道", "不会", "不懂", "不清楚", "随便", "嗯", "哦", "啊")
            .any { it == trimmed || it in trimmed }
    }
    val lower = trimmed.lowercase().trim(' ', '.', ',', '!', '?', '。', '，', '！', '？')
    val filler = setOf("oh", "o", "hmm", "hm", "uh", "um", "the", "a", "an", "ok", "okay")
    if (lower in filler) return true
    return listOf("i don't know", "i dont know", "no idea", "not sure", "don't understand", "dont understand")
        .any { it in lower }
}

/** 模型偶尔会漏状态标记；出现独立括号句时按纠错处理，避免纠错轮直接推进 */
private fun hasCorrectionLine(text: String): Boolean = text.lines().any { line ->
    val trimmed = line.trim()
    trimmed.length >= 3 && (
        (trimmed.startsWith("（") && trimmed.endsWith("）")) ||
            (trimmed.startsWith("(") && trimmed.endsWith(")"))
        )
}

/**
 * 聊天界面 ViewModel
 * 处理文档上传、解析、分块、搜索、LLM 对话、TTS 朗读
 */
class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)

    // LLM Provider：缓存实例，Key 是否配置在发消息入口统一拦截
    private var cachedDeepSeekProvider: DeepSeekProvider? = null
    private fun getLlmProvider(): LlmProvider {
        return cachedDeepSeekProvider ?: DeepSeekProvider().also { cachedDeepSeekProvider = it }
    }

    // TTS 提供者：由 TtsManager 按模型下载状态动态选择
    // （Kokoro 模型就绪 → 本地离线 Kokoro；否则降级系统 TTS）
    private val ttsProvider: TtsProvider
        get() = TtsManager.getProvider()
    private val audioRecorder = AudioRecorder(application)
    private val sttEngine = SttEngine(application)

    // 全局录音监听：只要有任意来源在占用麦克风（含系统输入法语音输入），就停止朗读
    private var audioManager: AudioManager? = null
    private var recordingCallback: AudioManager.AudioRecordingCallback? = null

    // 网络恢复监听：断网报错不能一直挂在界网上（见 registerNetworkListener）
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    // 瞬时报错的自动淡出任务
    private var errorHideJob: Job? = null
    private val documentProcessor = DocumentProcessor(
        context = application,
        documentDao = db.documentDao(),
        lessonDao = db.lessonDao(),
        chunkDao = db.chunkDao()
    )

    // UI 状态
    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    // 当前会话 ID
    private var currentConversationId: Long? = null

    // 当前文档 ID（文档库列表要标出"当前"，所以对外只读）
    private var currentDocumentId: Long? = null
    val activeDocumentId: Long? get() = currentDocumentId

    // 正在进行的解析任务，"取消"按钮取消它
    private var parseJob: Job? = null

    // 当前文档的所有 Lesson
    private var allLessons: List<Lesson> = emptyList()

    // 当前文档的所有文本块（用于搜索）
    private var allChunks: List<Chunk> = emptyList()

    // 用户选择的练习范围（Lesson ID 集合，空集表示全文档）
    private var selectedLessonIds: Set<Long> = emptySet()

    // 文档库全量（Room 流的原样快照）。界面只展示当前练习语言那一侧
    private var allDocuments: List<Document> = emptyList()

    // 当前跟读句
    private var currentPracticeSentence: String? = null

    // 顺序练习清单（按选中范围缓存，换课文/改范围时作废）
    private var practiceSchedule: PracticeSchedule? = null
    private var scheduleKey: Triple<Long, Set<Long>, Boolean>? = null

    // 当前会话的教学单元起点（句下标，= conversations.progressIndex）
    private var conversationProgress: Int = 0
    private var practiceTurn: Int = 0
    // 英文窗口连续两轮没匹配到覆盖内容时，前进一个点，避免永久卡住
    private var coverageMisses: Int = 0
    // 连续 WAIT/FIX 次数：达到上限后示范放行一个点，避免用户一直说不出而永久停住
    private var coverageHolds: Int = 0
    // 当前问题是否已经用过一次题外闲聊；用它保证只放行一次 TANGENT
    private var tangentUsed: Boolean = false

    // 对话历史（用于上下文组装）
    private var conversationHistory: List<Pair<String, String>> = emptyList() // (user, assistant)

    // 英文覆盖模式只带最近 4 轮历史，这里单独记住问过的问题，避免隔几轮又问一遍
    private var askedQuestions: List<String> = emptyList()
    private var askedQuestionsConversationId: Long? = null

    // 是否通话模式（影响对话轮次上限）
    private var isVoiceMode = false

    // 练习模式：conversation/shadowing/document/free（重启后从设置恢复）
    private var practiceMode: String = AppSettings.practiceMode

    init {
        // 先接好识别错误回调，再初始化 STT（初始化失败的报错才能显示到界面）
        sttEngine.onRecognitionError = { errorMsg ->
            _uiState.value = _uiState.value.copy(
                isSttListening = false,
                sttPartialText = null
            )
            setError(errorMsg, ErrorKind.TRANSIENT)
        }
        // 按住说话时把中间结果实时显示在浮层上
        sttEngine.onPartialResult = { partial ->
            _uiState.value = _uiState.value.copy(sttPartialText = partial)
        }
        // 识别器的音量是 dB（约 -2~10），换算成波形组件用的 16bit 振幅量级
        sttEngine.onRmsChanged = { rms ->
            val amplitude = (rms.coerceAtLeast(0f) * 3000f).toInt().coerceIn(0, 32768)
            _uiState.value = _uiState.value.copy(recordingAmplitude = amplitude)
        }
        sttEngine.initialize()

        registerMicRecordingListener()
        registerNetworkListener()

        // 加载文档库
        loadDocumentLibrary()

        // 加载上次会话
        loadLastConversation()

        // 结构升级导致进度清零：提示一次，免得用户以为练到一半的内容丢了
        viewModelScope.launch {
            if (AppSettings.progressResetNotice) {
                AppSettings.progressResetNotice = false
                Toast.makeText(
                    getApplication(),
                    bi(
                        "课文结构已更新，练习进度已从头开始",
                        "Text structure updated; practice progress restarted"
                    ),
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        // 配置录音回调
        audioRecorder.onAmplitudeUpdate = { amplitude ->
            _uiState.value = _uiState.value.copy(recordingAmplitude = amplitude)
        }

        audioRecorder.onRecordingComplete = { file ->
            _uiState.value = _uiState.value.copy(
                isRecording = false,
                recordingDuration = 0,
                recordingAmplitude = 0
            )
            // TODO: 将录音文件发送给 STT 识别
        }

        audioRecorder.onRecordingError = { error ->
            _uiState.value = _uiState.value.copy(
                isRecording = false,
                recordingDuration = 0,
                recordingAmplitude = 0
            )
            setError(error, ErrorKind.TRANSIENT)
        }

        // 定时刷新 TTS 状态和录音时长
        viewModelScope.launch {
            while (true) {
                updateTtsStatus()
                if (audioRecorder.isRecording()) {
                    _uiState.value = _uiState.value.copy(
                        recordingDuration = audioRecorder.getRecordingDuration()
                    )
                }
                delay(500)
            }
        }

        // TTS 模型下载回调（引导页/设置页共用）
        val downloader = TtsManager.getDownloader()
        downloader.onProgress = { downloaded, total, fileName, speed ->
            _uiState.value = _uiState.value.copy(
                modelDownloadedBytes = downloaded,
                modelTotalBytes = total,
                modelDownloadingFile = fileName,
                modelDownloadSpeed = speed
            )
        }
        downloader.onError = { errorMsg ->
            _uiState.value = _uiState.value.copy(
                isModelDownloading = false,
                modelDownloadError = errorMsg
            )
        }
        downloader.onComplete = {
            // 下载完成：切换到 Kokoro 提供者
            TtsManager.refreshProvider()
            _uiState.value = _uiState.value.copy(
                isModelDownloading = false,
                modelDownloadError = null,
                ttsModelReady = true,
                showTtsSetup = false
            )
            AppSettings.ttsSetupDone = true
        }

        // 模型状态 + 首次启动显示 TTS 引导页（规则7）+ 恢复练习模式
        _uiState.value = _uiState.value.copy(
            ttsModelReady = downloader.isModelReady(),
            modelDownloadedBytes = downloader.getDownloadedBytes(),
            modelTotalBytes = downloader.getTotalBytes(),
            showTtsSetup = !AppSettings.ttsSetupDone,
            practiceMode = practiceMode,
            conversationMode = AppSettings.conversationMode,
            practiceLanguage = AppSettings.practiceLanguage,
            explanationMode = AppSettings.explanationMode
        )
    }

    /**
     * 上传文档（文本类文件，按内容编码自动识别）
     * 文件名由 SAF 的 DISPLAY_NAME 取，不让界面自己拼字符串
     */
    fun uploadDocument(uri: Uri) {
        val fileName = displayNameOf(uri)
        startImport(fileName) { onProgress ->
            documentProcessor.processDocument(uri = uri, fileName = fileName, onProgress = onProgress)
        }
    }

    /**
     * 导入「粘贴文本」：标题就是文档名（取前 40 字，防止超长标题撑爆列表），
     * 内容与文件上传走同一条解析流程
     */
    fun importPastedText(title: String, text: String) {
        val base = title.trim().take(40).ifBlank { bi("粘贴文本", "Pasted text") }
        val fileName = "$base.txt"
        startImport(fileName) { onProgress ->
            documentProcessor.processText(text = text, fileName = fileName, onProgress = onProgress)
        }
    }

    /** 取文档原文交给系统保存框；找不到原文时回调失败 */
    fun prepareDocumentExport(
        document: Document,
        onReady: (fileName: String, text: String) -> Unit,
        onMissing: () -> Unit
    ) {
        viewModelScope.launch {
            val text = runCatching { documentProcessor.originalText(document) }.getOrNull()
            if (text.isNullOrBlank()) onMissing() else onReady(document.fileName, text)
        }
    }

    /** 悬浮文档窗读取当前课文全文；缓存丢失时由文档处理器拼回 */
    suspend fun loadActiveDocumentText(): String? {
        val documentId = currentDocumentId ?: return null
        val document = db.documentDao().getById(documentId) ?: return null
        return withContext(Dispatchers.IO) { documentProcessor.originalText(document) }
    }

    /**
     * 悬浮文档窗保存整篇正文：重新解析后按原句锚点恢复当前位置。
     * 返回 null 表示成功，否则返回给界面显示的错误。
     */
    suspend fun saveActiveDocumentText(newText: String): String? {
        val documentId = currentDocumentId ?: return bi("没有正在练习的文档", "No active document")
        val oldSchedule = currentSchedule()
        val oldProgress = conversationProgress.coerceIn(
            0,
            (oldSchedule?.total ?: 1).coerceAtLeast(1) - 1
        )
        val oldSentence = oldSchedule?.sentences?.getOrNull(oldProgress)
        val oldAnchorText = oldSentence?.text
        val oldLessonOrdinal = oldSentence?.lessonOrdinal
        val oldSelectedTitles = allLessons
            .filter { it.id in selectedLessonIds }
            .map { it.title }
            .toSet()
        val oldConversationId = currentConversationId

        return try {
            withContext(Dispatchers.IO) {
                documentProcessor.replaceText(documentId, newText)
            }
            allLessons = db.lessonDao().getByDocumentIdSync(documentId)
            allChunks = db.chunkDao().getByLessonIds(allLessons.map { it.id })
            selectedLessonIds = if (oldSelectedTitles.isEmpty()) {
                emptySet()
            } else {
                allLessons.filter { it.title in oldSelectedTitles }.map { it.id }.toSet()
            }
            practiceSchedule = null
            scheduleKey = null
            currentPracticeSentence = null
            val rebuilt = currentSchedule()
            val anchorNorm = oldAnchorText?.lowercase()?.filter { it.isLetterOrDigit() }
            val exact = if (anchorNorm.isNullOrEmpty()) {
                null
            } else {
                rebuilt?.sentences?.indexOfFirst {
                    it.text.lowercase().filter { c -> c.isLetterOrDigit() } == anchorNorm
                }?.takeIf { it >= 0 }
            }
            val sameLessonStart = oldLessonOrdinal?.let { ordinal ->
                rebuilt?.sentences?.indexOfFirst { it.lessonOrdinal == ordinal }?.takeIf { it >= 0 }
            }
            val nextProgress = exact ?: sameLessonStart ?: 0
            conversationProgress = nextProgress.coerceIn(
                0,
                (rebuilt?.total ?: 1).coerceAtLeast(1) - 1
            )
            practiceTurn = 0
            coverageMisses = 0
            coverageHolds = 0
            _uiState.value = _uiState.value.copy(
                lessons = allLessons,
                selectedLessonIds = selectedLessonIds,
                currentPracticeSentence = null
            )
            refreshProgressLabel()
            if (oldConversationId != null) {
                db.conversationDao().updateProgress(oldConversationId, conversationProgress, 0)
                persistBinding(oldConversationId)
                askedQuestionsConversationId = oldConversationId
                askedQuestions = emptyList()
            }
            db.conversationDao().resetOtherConversationsForDocument(
                documentId,
                oldConversationId ?: -1L
            )
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.toUserFriendlyMessage()
        }
    }

    /**
     * 往指定文档末尾追加文本（增量解析：新课往后接、无标题的续写并进最后一课，
     * 已有课的 ID 不变，练习进度与对话记录不受影响）
     */
    fun appendTextToDocument(document: Document, text: String) {
        viewModelScope.launch {
            try {
                val added = withContext(Dispatchers.IO) {
                    documentProcessor.appendText(document.id, text)
                }
                // 追加的是当前文档时，刷新内存里的课/句块，练习范围选择器立刻看到新课
                if (document.id == currentDocumentId) {
                    allLessons = db.lessonDao().getByDocumentIdSync(document.id)
                    allChunks = db.chunkDao().getByLessonIds(allLessons.map { it.id })
                    _uiState.value = _uiState.value.copy(lessons = allLessons)
                }
                val msg = if (added > 0) {
                    bi("已追加 $added 节", if (added == 1) "Added $added section" else "Added $added sections")
                } else {
                    bi("已追加到最后一课", "Appended to the last lesson")
                }
                Toast.makeText(getApplication(), msg, Toast.LENGTH_SHORT).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(getApplication(), e.toUserFriendlyMessage(), Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * 导入流程共用外壳：解析 → 加载文档数据 → 建新会话 → 刷新界面。
     * 新文档就是新对话：旧文档的对话历史、勾选范围、跟读句不能带进来，
     * 否则第一次提问会拿旧上下文，范围勾选还会让检索结果为空
     */
    private fun startImport(
        fileName: String,
        parse: suspend ((String, Int) -> Unit) -> Long
    ) {
        parseJob?.cancel()
        parseJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)

            try {
                val documentId = parse { stage, progress ->
                    _uiState.value = _uiState.value.copy(
                        parseStage = stage,
                        parseProgress = progress
                    )
                }

                // 加载文档数据
                // 课文语言和当前练习语言不一致时跟着课文切过去，否则刚导完的文档立刻落到
                // 另一侧列表，用户看到的就是"导入成功但文档不见了"
                val detected = db.documentDao().getById(documentId)?.language
                if (!detected.isNullOrBlank() && detected != _uiState.value.practiceLanguage.id) {
                    applyPracticeLanguage(PracticeLanguage.of(detected))
                    Toast.makeText(
                        getApplication(),
                        if (detected == PracticeLanguage.ZH.id) {
                            bi("这篇是中文课文，已切到「练中文」", "Chinese text — practice switched to Chinese")
                        } else {
                            bi("这篇是英文课文，已切到「练英语」", "English text — practice switched to English")
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                }
                currentDocumentId = documentId
                AppSettings.lastDocumentId = documentId
                allLessons = db.lessonDao().getByDocumentIdSync(documentId)
                allChunks = db.chunkDao().getByLessonIds(allLessons.map { it.id })

                // 创建会话：绑定这篇课文，范围从全文档开始
                selectedLessonIds = emptySet()
                val conversationId = db.conversationDao().insert(
                    Conversation(
                        title = bi(
                            "与 ${baseNameOf(fileName)} 对话",
                            "Chat about ${baseNameOf(fileName)}"
                        ),
                        lessonId = allLessons.firstOrNull()?.id,
                        language = AppSettings.practiceLanguage.id,
                        documentId = documentId,
                        selectedLessonIds = ""
                    )
                )
                currentConversationId = conversationId
                askedQuestionsConversationId = conversationId
                askedQuestions = emptyList()

                conversationHistory = emptyList()
                currentPracticeSentence = null

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    uploadedFileName = fileName,
                    lessons = allLessons,
                    messages = emptyList(),
                    currentPracticeSentence = null,
                    selectedLessonIds = emptySet()
                )
            } catch (e: CancellationException) {
                // 用户自己点的取消，不是故障，不弹错误。
                // 被新上传顶掉的旧任务不动 UI，否则会把新任务刚显示的进度条闪没
                if (parseJob === coroutineContext[Job]) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        parseStage = "",
                        parseProgress = 0
                    )
                }
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false)
                setError(e.toUserFriendlyMessage(), ErrorKind.RESULT)
            }
        }
    }

    /**
     * 取文件的真实显示名。
     * Uri.lastPathSegment 在"下载/最近文件"这类提供方下会返回带内部路径的串（如 …/providers/downloads/all/12.txt），
     * 名字不可读，所以查 DISPLAY_NAME 列
     */
    private fun displayNameOf(uri: Uri): String {
        val context = getApplication<Application>()
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: bi("未命名文档.txt", "Untitled.txt")
    }

    /** 去掉扩展名的文件主名，用于会话标题 */
    private fun baseNameOf(fileName: String): String = fileName.substringBeforeLast('.')

    /**
     * 更新练习范围选择：写进当前会话，切走再回来/重启后仍保持。
     * 还没有会话时先建一条绑定当前课文和范围的会话，避免关掉 App 后范围丢失
     */
    fun updatePracticeRange(lessonIds: Set<Long>) {
        // 选择没变就不能清零书签：打开范围弹窗看一眼再确认，进度必须原样保留
        if (lessonIds == selectedLessonIds) {
            _uiState.value = _uiState.value.copy(selectedLessonIds = lessonIds)
            return
        }
        selectedLessonIds = lessonIds
        // 范围换了，顺序清单和书签都从这一段的开头重算
        practiceSchedule = null
        scheduleKey = null
        conversationProgress = 0
        practiceTurn = 0
        coverageMisses = 0
        coverageHolds = 0
        // 同步到 UI 状态，否则选择器读到的 uiState.selectedLessonIds 永远为空，表现为"选不上"
        _uiState.value = _uiState.value.copy(selectedLessonIds = lessonIds)
        refreshProgressLabel()
        viewModelScope.launch {
            // 还没有会话时不用急着建：发第一条消息时会带着当前范围建出来
            val conversationId = currentConversationId ?: return@launch
            persistBinding(conversationId)
            db.conversationDao().resetProgress(conversationId)
        }
    }

    private fun parseLessonIds(raw: String): Set<Long> =
        raw.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()

    private fun encodeLessonIds(ids: Set<Long>): String = ids.sorted().joinToString(",")

    /** 课文语言是准的；老会话语言为空时再退回会话本身或当前练习语言 */
    private fun languageFor(conversation: Conversation, document: Document?): String =
        document?.language?.takeIf { it.isNotBlank() }
            ?: conversation.language.takeIf { it.isNotBlank() }
            ?: _uiState.value.practiceLanguage.id

    /** 把课文和范围装进内存/界面，不改会话本身 */
    private suspend fun loadDocumentIntoState(document: Document, lessonIds: Set<Long>) {
        currentDocumentId = document.id
        AppSettings.lastDocumentId = document.id
        allLessons = db.lessonDao().getByDocumentIdSync(document.id)
        allChunks = db.chunkDao().getByLessonIds(allLessons.map { it.id })
        val validIds = allLessons.map { it.id }.toSet()
        selectedLessonIds = lessonIds.intersect(validIds)
        currentPracticeSentence = null
        practiceSchedule = null
        scheduleKey = null
        conversationProgress = 0
        practiceTurn = 0
        coverageMisses = 0
        coverageHolds = 0
        _uiState.value = _uiState.value.copy(
            uploadedFileName = document.fileName,
            lessons = allLessons,
            currentPracticeSentence = null,
            selectedLessonIds = selectedLessonIds
        )
        refreshProgressLabel()
    }

    private fun clearDocumentState(clearLastDocument: Boolean = false) {
        if (clearLastDocument) AppSettings.lastDocumentId = -1L
        currentDocumentId = null
        allLessons = emptyList()
        allChunks = emptyList()
        selectedLessonIds = emptySet()
        currentPracticeSentence = null
        practiceSchedule = null
        scheduleKey = null
        conversationProgress = 0
        practiceTurn = 0
        coverageMisses = 0
        coverageHolds = 0
        _uiState.value = _uiState.value.copy(
            uploadedFileName = null,
            lessons = emptyList(),
            selectedLessonIds = emptySet(),
            currentPracticeSentence = null
        )
        refreshProgressLabel()
    }

    /** 选中范围的顺序清单：同一课文+范围+语言规则只建一次 */
    private fun currentSchedule(): PracticeSchedule? {
        val documentId = currentDocumentId ?: return null
        if (allLessons.isEmpty()) return null
        val mergeFragments = isEnglishCoverage()
        val key = Triple(documentId, selectedLessonIds, mergeFragments)
        if (practiceSchedule == null || scheduleKey != key) {
            practiceSchedule = PracticeScheduleBuilder.build(
                allLessons,
                allChunks,
                selectedLessonIds,
                mergeFragments = mergeFragments
            )
            scheduleKey = key
        }
        return practiceSchedule
    }

    /** 课文对话两种语言都走“覆盖窗口”进度；讨论和自由聊天仍按单元/轮次推进 */
    private fun isCoverageMode(): Boolean = practiceMode == "conversation"

    private fun isEnglishCoverage(): Boolean =
        _uiState.value.practiceLanguage == PracticeLanguage.EN && isCoverageMode()

    private fun isChineseCoverage(): Boolean =
        _uiState.value.practiceLanguage == PracticeLanguage.ZH && isCoverageMode()

    /** 每批最多 3 个点，且当前批绝不跨教学单元；下一批用于 GO 后继续 */
    private fun batchWindow(schedule: PracticeSchedule, progress: Int): BatchWindow? {
        if (schedule.units.isEmpty()) return null
        val unitIndex = currentUnitIndex(schedule)
        val unit = schedule.units.getOrNull(unitIndex) ?: return null
        val currentStart = progress.coerceIn(unit.startSentence, unit.endSentenceExclusive - 1)
        val currentEnd = (currentStart + COVERAGE_BATCH_SIZE).coerceAtMost(unit.endSentenceExclusive)
        val nextUnit = schedule.units.getOrNull(unitIndex + 1)
        val nextStart: Int?
        val nextEnd: Int?
        if (currentEnd < unit.endSentenceExclusive) {
            nextStart = currentEnd
            nextEnd = (currentEnd + COVERAGE_BATCH_SIZE).coerceAtMost(unit.endSentenceExclusive)
        } else if (nextUnit != null) {
            nextStart = nextUnit.startSentence
            nextEnd = (nextUnit.startSentence + COVERAGE_BATCH_SIZE)
                .coerceAtMost(nextUnit.endSentenceExclusive)
        } else {
            nextStart = null
            nextEnd = null
        }
        return BatchWindow(currentStart, currentEnd, nextStart, nextEnd)
    }

    private fun replySentenceCap(strictnessKey: String): Int = when (AppSettings.difficulty) {
        Constants.DIFFICULTY_BEGINNER -> 4
        Constants.DIFFICULTY_ELEMENTARY ->
            if (strictnessKey == AppSettings.STRICTNESS_STRICT) 6 else 5
        Constants.DIFFICULTY_INTERMEDIATE -> 6
        else -> 7
    }

    /**
     * 进度提示：小范围整段注入时聊天模式显示「全篇」，跟读按句显示当前位置；
     * 大范围两种模式都显示「第X课 · a/b句」。位置按练习顺序算，课文重解析不会指错。
     */
    private fun progressLabel(): String? {
        val schedule = currentSchedule() ?: return null
        if (schedule.total == 0) return null
        if (isCoverageMode()) {
            val percent = conversationProgress * 100 / schedule.total
            val sentenceIndex = conversationProgress.coerceIn(0, schedule.total - 1)
            val sentence = schedule.sentences[sentenceIndex]
            val title = schedule.outline.getOrNull(sentence.lessonOrdinal - 1).orEmpty()
            val lessonLabel = bi(
                "第${sentence.lessonOrdinal}课",
                "Lesson ${sentence.lessonOrdinal}"
            )
            val heading = if (title.isBlank()) {
                lessonLabel
            } else if (NUMBERED_HEADING.containsMatchIn(title)) {
                title
            } else {
                "$lessonLabel · $title"
            }
            return "$heading · $percent%"
        }
        if (practiceMode == "conversation" || practiceMode == "discuss" || practiceMode == "free") {
            if (schedule.units.isEmpty()) return null
            val unitIndex = currentUnitIndex(schedule)
            val sentenceIndex = conversationProgress.coerceIn(0, schedule.total - 1)
            val sentence = schedule.sentences[sentenceIndex]
            val title = schedule.outline.getOrNull(sentence.lessonOrdinal - 1).orEmpty()
            val turnsPerUnit = Constants.practiceTurnsFor(_uiState.value.conversationMode)
            val percent = if (conversationProgress >= schedule.total) {
                100
            } else {
                val doneTurns = unitIndex * turnsPerUnit + practiceTurn.coerceAtMost(turnsPerUnit - 1)
                doneTurns * 100 / (schedule.units.size * turnsPerUnit)
            }
            val lessonLabel = bi(
                "第${sentence.lessonOrdinal}课",
                "Lesson ${sentence.lessonOrdinal}"
            )
            val heading = if (title.isBlank()) {
                lessonLabel
            } else if (NUMBERED_HEADING.containsMatchIn(title)) {
                title
            } else {
                "$lessonLabel · $title"
            }
            return "$heading · $percent%"
        }
        val index = conversationProgress.coerceIn(0, schedule.total - 1)
        val sentence = schedule.sentences[index]
        return bi(
            "第${sentence.lessonOrdinal}课 · ${sentence.indexInLesson}/${sentence.lessonTotal}句",
            "Lesson ${sentence.lessonOrdinal} · ${sentence.indexInLesson}/${sentence.lessonTotal}"
        )
    }

    private fun currentUnitIndex(schedule: PracticeSchedule): Int {
        val exact = schedule.units.indexOfFirst { unit ->
            conversationProgress >= unit.startSentence && conversationProgress < unit.endSentenceExclusive
        }
        if (exact >= 0) return exact
        return schedule.units.indexOfLast { conversationProgress >= it.startSentence }
            .coerceAtLeast(0)
    }

    private fun refreshProgressLabel() {
        _uiState.value = _uiState.value.copy(progressText = progressLabel())
    }

    /** 以当前课文/范围建一条新会话，只登记绑定，不负责清消息 */
    private suspend fun createConversationBoundToCurrentState(): Long {
        val document = currentDocumentId?.let { db.documentDao().getById(it) }
        val title = if (document != null) {
            bi("与 ${baseNameOf(document.fileName)} 对话", "Chat about ${baseNameOf(document.fileName)}")
        } else {
            bi("自由聊天", "Free chat")
        }
        val conversationId = db.conversationDao().insert(
            Conversation(
                title = title,
                lessonId = allLessons.firstOrNull()?.id,
                language = _uiState.value.practiceLanguage.id,
                documentId = document?.id,
                selectedLessonIds = encodeLessonIds(selectedLessonIds)
            )
        )
        currentConversationId = conversationId
        askedQuestionsConversationId = conversationId
        askedQuestions = emptyList()
        _uiState.value = _uiState.value.copy(currentConversationId = conversationId)
        return conversationId
    }

    /** 把当前课文、范围、语言写回会话；顺序进度不动 */
    private suspend fun persistBinding(conversationId: Long) {
        db.conversationDao().updateBinding(
            id = conversationId,
            documentId = currentDocumentId,
            selectedLessonIds = encodeLessonIds(selectedLessonIds),
            language = _uiState.value.practiceLanguage.id,
            lessonId = allLessons.firstOrNull()?.id,
            updatedAt = System.currentTimeMillis()
        )
    }

    /**
     * 恢复一条会话的整套状态：语言、课文、练习范围、消息。
     * 课文已被删除时按自由对话恢复，消息不丢
     */
    private suspend fun activateConversation(conversation: Conversation) {
        val document = conversation.documentId?.let { db.documentDao().getById(it) }
        val language = PracticeLanguage.of(languageFor(conversation, document))
        if (_uiState.value.practiceLanguage != language) {
            applyPracticeLanguage(language)
        }
        if (document != null) {
            loadDocumentIntoState(document, parseLessonIds(conversation.selectedLessonIds))
        } else {
            if (conversation.documentId != null && AppSettings.lastDocumentId == conversation.documentId) {
                AppSettings.lastDocumentId = -1L
            }
            clearDocumentState()
        }
        conversationProgress = conversation.progressIndex.coerceAtLeast(0)
        practiceTurn = conversation.practiceTurn.coerceIn(
            0,
            Constants.practiceTurnsFor(_uiState.value.conversationMode) - 1
        )
        coverageMisses = 0
        coverageHolds = 0
        refreshProgressLabel()
        currentConversationId = conversation.id
        val messages = db.messageDao().getByConversationIdSync(conversation.id)
        conversationHistory = buildConversationPairs(messages)
        askedQuestionsConversationId = conversation.id
        askedQuestions = questionsFrom(messages)
        currentPracticeSentence = null
        _uiState.value = _uiState.value.copy(
            messages = messages,
            currentConversationId = conversation.id,
            currentPracticeSentence = null,
            practiceLanguage = language
        )
    }

    /** 没有会话时恢复该练习语言上次用的课文；不急着建空会话，等选范围/发消息再建 */
    private suspend fun restoreLastDocumentForCurrentLanguage() {
        val lastDocId = AppSettings.lastDocumentId
        if (lastDocId == -1L) return
        val document = db.documentDao().getById(lastDocId)
        if (document != null && fitsCurrentLanguage(document)) {
            loadDocumentIntoState(document, emptySet())
            currentConversationId = null
            conversationHistory = emptyList()
            _uiState.value = _uiState.value.copy(messages = emptyList(), currentConversationId = null)
        } else {
            AppSettings.lastDocumentId = -1L
        }
    }

    /**
     * 发送消息
     */
    fun sendMessage(userInput: String) {
        if (userInput.isBlank()) return
        // 发起新请求前先清掉上一条报错：否则断网恢复后红字一直挂着，看着像还在断网
        dismissError()
        // 没配 Key 直接提示，不发网络请求、不产生假回复、不触发自动朗读扣费
        if (AppSettings.apiKey.isBlank()) {
            setError(
                bi(
                    "尚未配置 AI 对话密钥，请到「设置」填写后再试",
                    "AI chat key not set. Add it in Settings and try again."
                ),
                ErrorKind.ACTION
            )
            return
        }

        viewModelScope.launch {
            // 无会话时自动创建；已有会话也把当前课文/范围再写一遍，保证发送时用的就是界面上的绑定
            val conversationId = currentConversationId ?: createConversationBoundToCurrentState()
            persistBinding(conversationId)

            _uiState.value = _uiState.value.copy(isLoading = true)

            try {
                // 保存用户消息
                db.messageDao().insert(
                    Message(
                        conversationId = conversationId,
                        role = "user",
                        content = userInput
                    )
                )

                // 立即刷新消息列表，让用户气泡马上显示（不等 AI 回复）
                _uiState.value = _uiState.value.copy(
                    messages = db.messageDao().getByConversationIdSync(conversationId),
                    currentConversationId = conversationId
                )

                // 有课文时所有模式都按选中范围排练习清单；没有课文才是纯自由聊天
                val hasDocument = currentDocumentId != null
                val schedule = if (!hasDocument) null else currentSchedule()
                val coverageMode = isCoverageMode()

                // 无效/敷衍回复不调用 DeepSeek：复用上一轮问题和示范句，本地再引导一次
                if (coverageMode && schedule != null && looksLikeNonAnswer(
                        userInput,
                        _uiState.value.practiceLanguage == PracticeLanguage.ZH
                    )
                ) {
                    val chinese = _uiState.value.practiceLanguage == PracticeLanguage.ZH
                    val reply = localReengageReply(
                        chinese,
                        conversationHistory.lastOrNull()?.second
                    )
                    db.messageDao().insert(
                        Message(
                            conversationId = conversationId,
                            role = "assistant",
                            content = reply
                        )
                    )
                    conversationHistory = conversationHistory + (userInput to reply)
                    db.conversationDao().updateTimestamp(conversationId, System.currentTimeMillis())
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        messages = db.messageDao().getByConversationIdSync(conversationId),
                        error = null,
                        errorKind = ErrorKind.TRANSIENT
                    )
                    if (AppSettings.autoSpeak) {
                        ttsProvider.stop()
                        speakAndReport(reply, visualMessage = reply)
                    }
                    return@launch
                }

                val rangeText = when {
                    !hasDocument -> ""
                    selectedLessonIds.isEmpty() -> {
                        val docName = _uiState.value.uploadedFileName
                            ?.replace(Regex("(?i)\\.txt$"), "")
                            ?.takeIf { it.isNotBlank() }
                        if (docName != null) bi("全文档（$docName）", "Whole document ($docName)")
                        else bi("全文档", "Whole document")
                    }
                    else -> allLessons.filter { it.id in selectedLessonIds }
                        .sortedBy { it.orderIndex }
                        .joinToString(", ") { it.title }
                }

                // 对话/讨论/有课文的自由聊天每次只注入一个教学单元；跟读按单句；无课文自由聊天不注入
                val prompts = PromptSet(_uiState.value.practiceLanguage)
                var passageText = ""
                var passageInSystem = false
                var coverageNext: Int? = null
                var unitRule: String? = null
                var unitTurnRule: String? = null
                var englishCoverage = false
                var chineseCoverage = false
                var coverageStart = 0
                var coverageEnd = 0
                var coverageBatchEnd = 0
                var coverageNextStart = 0
                var coverageNextEnd = 0
                var coverageNextWithheld = false
                if (schedule != null && schedule.total > 0) {
                    when {
                        practiceMode == "shadowing" -> {
                            val index = if (conversationProgress >= schedule.total) 0 else conversationProgress
                            passageText = schedule.sentences[index].text
                            passageInSystem = true
                            coverageNext = (index + 1).coerceAtMost(schedule.total)
                        }
                        isEnglishCoverage() || isChineseCoverage() -> {
                            englishCoverage = isEnglishCoverage()
                            chineseCoverage = isChineseCoverage()
                            if (conversationProgress >= schedule.total) {
                                unitRule = if (chineseCoverage) {
                                    prompts.chineseCompletionRule()
                                } else {
                                    prompts.englishCompletionRule()
                                }
                                coverageStart = schedule.total
                                coverageEnd = schedule.total
                                coverageBatchEnd = schedule.total
                            } else {
                                val batch = batchWindow(schedule, conversationProgress) ?: return@launch
                                coverageStart = batch.currentStart
                                coverageEnd = batch.currentEnd
                                coverageBatchEnd = batch.currentEnd
                                val hasNextBatch = batch.nextStart != null && batch.nextEnd != null
                                val learnerEngaged = !looksLikeNonAnswer(userInput, chineseCoverage)
                                val includeNext = hasNextBatch && learnerEngaged
                                coverageNextWithheld = hasNextBatch && !includeNext
                                coverageNextStart = if (includeNext) batch.nextStart ?: 0 else 0
                                coverageNextEnd = if (includeNext) batch.nextEnd ?: 0 else 0
                                val currentPoints = schedule.sentences.subList(
                                    batch.currentStart,
                                    batch.currentEnd
                                )
                                val nextPoints = if (includeNext) {
                                    schedule.sentences.subList(coverageNextStart, coverageNextEnd)
                                } else {
                                    emptyList()
                                }
                                passageText = buildString {
                                    if (chineseCoverage) {
                                        appendLine("当前批次（WAIT/FIX 时本轮只练这一批）：")
                                    } else {
                                        appendLine("Current batch (practice only this batch on WAIT/FIX):")
                                    }
                                    currentPoints.forEachIndexed { index, point ->
                                        appendLine("${batch.currentStart + index + 1}. ${point.text}")
                                    }
                                    if (nextPoints.isNotEmpty()) {
                                        appendLine()
                                        if (chineseCoverage) {
                                            appendLine("下一批次（只有 GO 且我已回答时才练，WAIT/FIX 不要碰）：")
                                        } else {
                                            appendLine("Next batch (only on GO after the learner answered the current batch; never on WAIT/FIX):")
                                        }
                                        nextPoints.forEachIndexed { index, point ->
                                            appendLine("${coverageNextStart + index + 1}. ${point.text}")
                                        }
                                    }
                                }.trimEnd()
                                unitRule = if (chineseCoverage) {
                                    prompts.chineseCoverageRule(
                                        _uiState.value.conversationMode,
                                        coverageStart + 1,
                                        coverageEnd,
                                        schedule.total
                                    )
                                } else {
                                    prompts.englishCoverageRule(
                                        _uiState.value.conversationMode,
                                        coverageStart + 1,
                                        coverageEnd,
                                        schedule.total
                                    )
                                }
                            }
                        }
                        else -> {
                            if (schedule.units.isEmpty()) return@launch
                            if (practiceMode == "free" && conversationProgress >= schedule.total) {
                                // 自由聊天走完所选范围后收住，不回到最后一个单元反复聊
                                unitRule = prompts.freeUnitCompletionRule()
                                coverageNext = schedule.total
                                passageInSystem = true
                            } else {
                                val unitIndex = currentUnitIndex(schedule)
                                val unit = schedule.units[unitIndex]
                                passageText = schedule.sentences
                                    .subList(unit.startSentence, unit.endSentenceExclusive)
                                    .joinToString("\n") { it.text }
                                passageInSystem = true
                                coverageNext = if (unitIndex + 1 < schedule.units.size) {
                                    schedule.units[unitIndex + 1].startSentence
                                } else {
                                    unit.endSentenceExclusive
                                }
                                unitRule = prompts.unitRule(
                                    practiceMode,
                                    _uiState.value.conversationMode,
                                    unitIndex + 1,
                                    schedule.units.size
                                )
                                val totalTurns = Constants.practiceTurnsFor(_uiState.value.conversationMode)
                                unitTurnRule = prompts.unitTurnRule(
                                    practiceMode,
                                    _uiState.value.conversationMode,
                                    practiceTurn + 1,
                                    totalTurns,
                                    askRetell = (unitIndex + 1) % 2 == 0
                                )
                            }
                        }
                    }
                }

                // 参考片段：只在没拿到全文/整句时补检索，避免和练习段落重复计费
                val referenceText = if (schedule == null || passageInSystem || coverageMode) {
                    ""
                } else {
                    val searchChunks = if (selectedLessonIds.isEmpty()) {
                        allChunks
                    } else {
                        allChunks.filter { chunk ->
                            allLessons.any { lesson ->
                                lesson.id in selectedLessonIds && lesson.id == getLessonIdForChunk(chunk)
                            }
                        }
                    }
                    TextSearcher.search(userInput, searchChunks, topN = 3)
                        .joinToString("\n\n") { it.content }
                }

                // system prompt 组装：整套文案按练习语言取，切练习语言就是换一个 PromptSet
                val linePrompt = prompts.role(_uiState.value.conversationMode)
                val scopeRule = prompts.scope(practiceMode, hasDocument)
                val difficultyPrompt = prompts.difficulty(AppSettings.difficulty)
                // 入门阶段被连续纠错最容易直接不练了，所以入门固定走宽松，不看用户的严格度选择（设置页问号说明同口径）
                val strictnessKey = if (AppSettings.difficulty == Constants.DIFFICULTY_BEGINNER) {
                    AppSettings.STRICTNESS_LENIENT
                } else {
                    AppSettings.correctionStrictness
                }
                val strictnessPrompt = prompts.strictness(strictnessKey)
                // 语言规则必须显式告诉模型当前是「纯目标语言」还是「母语辅助」，否则约束无效
                val languageRule = prompts.languageRule(_uiState.value.explanationMode)
                val currentDate = java.time.LocalDate.now()
                    .format(java.time.format.DateTimeFormatter.ofPattern("MMMM d, yyyy, EEEE", java.util.Locale.ENGLISH))
                val systemPrompt = buildString {
                    appendLine(prompts.base)
                    appendLine()
                    // 模型自身不知道"今天"，不注入日期就无法回答日期/年份类问题
                    appendLine("Current date (for any date/year question): $currentDate.")
                    appendLine()
                    // 切人设/模式后仍保留历史：显式让模型忽略历史里的旧角色/旧场景，只按当前设定回复
                    appendLine("Priority note: Always follow the current persona and practice-mode settings given in this prompt. Treat the persona, tone, scene and topic-steering in earlier conversation turns as outdated — do not continue or mimic them. If the history conflicts with the current settings, the current settings always win.")
                    appendLine()
                    appendLine(languageRule)
                    appendLine()
                    appendLine(linePrompt)
                    appendLine()
                    // 回复要朗读：缩写会被逐字母读出，所以禁止缩写（排在语气/人设之后，可覆盖朋友模式的缩写偏好）
                    appendLine(prompts.abbreviations)
                    appendLine()
                    appendLine(scopeRule)
                    appendLine()
                    appendLine(difficultyPrompt)
                    appendLine()
                    if (_uiState.value.practiceLanguage == PracticeLanguage.ZH) {
                        appendLine(
                            if (AppSettings.chinesePinyin) Constants.ZH_PINYIN_RULE_ON
                            else Constants.ZH_PINYIN_RULE_OFF
                        )
                        appendLine()
                    }
                    append(strictnessPrompt)
                    appendLine()
                    appendLine()
                    append(prompts.correctionFormatRule())
                    if (coverageMode) {
                        appendLine()
                        appendLine()
                        append(prompts.coverageReplyOrderRule())
                    } else if (prompts.replyOrder.isNotEmpty()) {
                        appendLine()
                        appendLine()
                        append(prompts.replyOrder)
                    }
                    if (coverageMode) {
                        appendLine()
                        appendLine()
                        append(prompts.progressStatusRule())
                    }
                }

                // 稳定前缀：范围、目录、覆盖规则、小范围全文都放这里，逐轮不变才能吃到缓存价
                val stableContext = if (schedule == null || schedule.total == 0) {
                    ""
                } else {
                    buildString {
                        appendLine("当前练习范围：$rangeText")
                        appendLine()
                        appendLine(unitRule ?: prompts.coverageRule)
                        // 覆盖窗口不注目录，避免模型按章名跳到别的章节
                        val outlineText = if (coverageMode) "" else prompts.outline(schedule.outline)
                        if (outlineText.isNotEmpty()) {
                            appendLine()
                            appendLine(outlineText)
                        }
                        if (passageInSystem && passageText.isNotEmpty()) {
                            appendLine()
                            appendLine(if (_uiState.value.practiceLanguage == PracticeLanguage.ZH) {
                                "本次练习内容："
                            } else {
                                "Practice passage:"
                            })
                            append(passageText)
                        }
                        currentPracticeSentence?.let { sentence ->
                            appendLine()
                            appendLine("当前跟读句：$sentence")
                        }
                    }.trimEnd()
                }

                // 变化内容放在最后一轮用户消息里，历史前缀保持不变，缓存仍然命中
                val dynamicPrefix = buildString {
                    val historySummary = summarizeOlderHistory(
                        conversationHistory,
                        _uiState.value.practiceLanguage == PracticeLanguage.ZH
                    )
                    if (historySummary.isNotEmpty()) {
                        appendLine(historySummary)
                        appendLine()
                    }
                    if (coverageMode) {
                        appendLine(if (_uiState.value.practiceLanguage == PracticeLanguage.ZH) {
                            "本轮回复第一行只写 [[GO]]、[[WAIT]] 或 [[FIX]] 之一，程序会删除，不要解释。"
                        } else {
                            "Start this reply with exactly one of [[GO]], [[WAIT]] or [[FIX]]; the app removes it, so do not explain it."
                        })
                        appendLine()
                    }
                    unitTurnRule?.let {
                        appendLine(it)
                        appendLine()
                    }
                    if (englishCoverage && passageText.isNotEmpty()) {
                        val totalPoints = schedule?.total ?: 0
                        val nextInfo = when {
                            coverageNextStart > 0 ->
                                "next batch points ${coverageNextStart + 1}-$coverageNextEnd"
                            coverageNextWithheld ->
                                "next batch withheld because the learner's reply did not engage the current batch"
                            else -> "no next batch"
                        }
                        val coverageCue = when (_uiState.value.conversationMode) {
                            Constants.CONV_MODE_FRIEND ->
                                "Friend: pick one detail or feeling; no point-by-point coverage and no forced quotes."
                            Constants.CONV_MODE_CLASSMATE ->
                                "Classmate: cover only 1-2 points naturally; no forced quotes."
                            else ->
                                "Teacher: cover every point in the active batch, one sentence per point with a 3-6 word key phrase quoted inside it."
                        }
                        appendLine(
                            "Practice batches (current points ${coverageStart + 1}-$coverageEnd of $totalPoints; $nextInfo). " +
                                "WAIT/FIX: practice only the current batch. GO: briefly acknowledge the learner's previous answer, then practice only the next batch; if there is genuinely no next batch, close instead. " +
                                "Never practice both batches in one reply, never cover more than the next batch, and never split a batch across a lesson boundary. " +
                                "$coverageCue Ask one question at the end, then stop."
                        )
                        if (coverageNextWithheld) {
                            appendLine(
                                "The next batch is withheld this turn: do not cover it, do not quote it and do not close. " +
                                    "Stay on the same unanswered question: rephrase it more simply, or give a correct model answer on its own line in parentheses and ask the learner to repeat it. Do not advance."
                            )
                        }
                        appendLine(passageText)
                        appendLine()
                        val maxReplySentences = replySentenceCap(strictnessKey)
                        appendLine(
                            "Reply length: at most $maxReplySentences sentences total this turn, including any correction and question. " +
                                "Do not add a separate greeting, opener, praise or summary sentence; fold a short reaction into the first sentence."
                        )
                        appendLine()
                    } else if (chineseCoverage && passageText.isNotEmpty()) {
                        val totalPoints = schedule?.total ?: 0
                        val nextInfo = when {
                            coverageNextStart > 0 ->
                                "下一批第 ${coverageNextStart + 1}-$coverageNextEnd 点"
                            coverageNextWithheld ->
                                "下一批暂不提供，因为我上一句没有接上当前批"
                            else -> "没有下一批"
                        }
                        val coverageCue = when (_uiState.value.conversationMode) {
                            Constants.CONV_MODE_FRIEND ->
                                "朋友：只挑一个细节或感受，不逐点覆盖，不强制引用。"
                            Constants.CONV_MODE_CLASSMATE ->
                                "同学：只自然带到 1–2 个点，不强制引用。"
                            else ->
                                "老师：覆盖当前批每个点，每个点一句，句内用双引号标一个 2-6 字关键短语。"
                        }
                        appendLine(
                            "练习批次（当前批第 ${coverageStart + 1}-$coverageEnd 点，共 $totalPoints 点；$nextInfo）。" +
                                "WAIT/FIX 时只练当前批；GO 时先简短回应我上一句，再只练下一批；确实没有下一批才收尾。" +
                                "绝不把两批放在同一轮，绝不覆盖超过下一批，也绝不把同一批拆到两个课/单元。" +
                                "$coverageCue 最后问一个问题后停下。"
                        )
                        if (coverageNextWithheld) {
                            appendLine(
                                "下一批本轮暂不提供：不要覆盖、不要引用、也不要收尾。" +
                                    "留在我刚才没答上的同一个问题上：换一种更简单的问法，或给一个正确回答的示范句（单独一行、用括号包住）让我跟读；不要推进。"
                            )
                        }
                        appendLine(passageText)
                        appendLine()
                        appendLine(
                            "本轮回复总句数最多 ${replySentenceCap(strictnessKey)} 句，纠错和问题都算；" +
                                "不要在开头单独写问候、夸奖或总结，把简短回应并进第一句。"
                        )
                        appendLine()
                    } else if (!passageInSystem && passageText.isNotEmpty()) {
                        appendLine(if (_uiState.value.practiceLanguage == PracticeLanguage.ZH) {
                            "本轮练习段落（从第一句开始按顺序带练）："
                        } else {
                            "Passage for this turn (coach from the first sentence, in order):"
                        })
                        appendLine(passageText)
                        appendLine()
                    }
                    if (coverageMode) {
                        val recentQuestions =
                            if (askedQuestionsConversationId == currentConversationId) askedQuestions else emptyList()
                        if (recentQuestions.isNotEmpty()) {
                            appendLine(if (_uiState.value.practiceLanguage == PracticeLanguage.ZH) {
                                "本轮练习已经问过的问题——不要重复，也不要换个说法再问："
                            } else {
                                "Already asked in this practice — do not ask these again or rephrase them:"
                            })
                            recentQuestions.forEach { appendLine("- $it") }
                            appendLine()
                        }
                    }
                    if (referenceText.isNotBlank()) {
                        appendLine("相关片段（回答问题时参考，不改变练习顺序）：")
                        appendLine(referenceText)
                        appendLine()
                    }
                }

                // 覆盖窗口只保留最近 4 轮，避免旧章节的问题把模型拉回去；其他模式不变
                val maxRounds = if (isVoiceMode) {
                    Constants.CONVERSATION_ROUNDS_VOICE
                } else if (coverageMode) {
                    minOf(COVERAGE_HISTORY_ROUNDS, Constants.CONVERSATION_ROUNDS_CHAT)
                } else {
                    Constants.CONVERSATION_ROUNDS_CHAT
                }
                var rounds = conversationHistory.takeLast(maxRounds)

                fun estimateTokens(text: String): Int =
                    if (AppSettings.chinesePractice) (text.length / 1.5f).toInt() else text.length / 4

                val fixedTokens = estimateTokens(systemPrompt) +
                    estimateTokens(stableContext) +
                    estimateTokens(dynamicPrefix) +
                    estimateTokens(userInput)
                var historyTokens = rounds.sumOf { estimateTokens(it.first) + estimateTokens(it.second) }

                while (rounds.isNotEmpty() && fixedTokens + historyTokens > Constants.MAX_INPUT_TOKENS) {
                    rounds = rounds.drop(1)
                    historyTokens = rounds.sumOf { estimateTokens(it.first) + estimateTokens(it.second) }
                }

                // 构建 LLM 请求（无课文自由聊天不拼接文档上下文）
                val llmMessages = mutableListOf<LlmMessage>()
                llmMessages.add(
                    LlmMessage(
                        role = "system",
                        content = if (stableContext.isBlank()) {
                            systemPrompt
                        } else {
                            systemPrompt + "\n\n" + stableContext
                        }
                    )
                )
                rounds.forEach { (userText, assistantText) ->
                    llmMessages.add(LlmMessage(role = "user", content = userText))
                    llmMessages.add(LlmMessage(role = "assistant", content = assistantText))
                }
                llmMessages.add(
                    LlmMessage(
                        role = "user",
                        content = if (dynamicPrefix.isBlank()) userInput else dynamicPrefix + userInput
                    )
                )

                val request = LlmRequest(
                    messages = llmMessages,
                    model = Constants.DEEPSEEK_CHAT_MODEL
                )

                // 调用 LLM（按当前设置动态选择 Provider）
                val llmProvider = getLlmProvider()
                val response = llmProvider.chat(request)
                val rawAssistantMessage = response.choices.firstOrNull()?.message?.content ?: bi(
                    "没有收到 AI 回复，请重试。",
                    "No reply received. Please try again."
                )
                val assistantMessage = stripPracticeStatus(rawAssistantMessage)
                val practiceStatus = practiceStatusOf(rawAssistantMessage)
                    ?: if (hasCorrectionLine(assistantMessage)) "FIX" else null

                // 更新对话历史
                conversationHistory = conversationHistory + (userInput to assistantMessage)

                // 记住这一轮问过的问题，下一轮带进提示，避免历史被截断后又问一遍
                if (currentConversationId == conversationId) {
                    val base = if (askedQuestionsConversationId == conversationId) askedQuestions else emptyList()
                    askedQuestionsConversationId = conversationId
                    askedQuestions = (base + extractQuestions(assistantMessage))
                        .distinctBy { it.lowercase() }
                        .takeLast(MAX_ASKED_QUESTIONS)
                }

                // 保存 AI 消息
                db.messageDao().insert(
                    Message(
                        conversationId = conversationId,
                        role = "assistant",
                        content = assistantMessage
                    )
                )

                // 刷新会话活跃时间，供"会话历史"按最近使用排序
                db.conversationDao().updateTimestamp(conversationId, System.currentTimeMillis())

                // 回复成功才提交：课文对话按实际覆盖推进，其他模式仍按角色轮数推进
                if (coverageMode && schedule != null) {
                    if (conversationProgress < schedule.total) {
                        val tangent = practiceStatus == "TANGENT"
                        val hold = practiceStatus == "WAIT" || practiceStatus == "FIX" || tangent
                        if (hold) {
                            if (tangent && !tangentUsed) {
                                // 第一次题外闲聊：自然回应但不推进、不计失败
                                tangentUsed = true
                                coverageHolds = 0
                                coverageMisses = 0
                                LogUtils.i("Coverage", "tangent once progress=$conversationProgress")
                            } else {
                                coverageHolds++
                                coverageMisses = 0
                                val next = if (coverageHolds >= MAX_COVERAGE_HOLDS) {
                                    coverageHolds = 0
                                    tangentUsed = false
                                    coverageBatchEnd.coerceAtMost(schedule.total)
                                } else {
                                    conversationProgress
                                }
                                LogUtils.i(
                                    "Coverage",
                                    "hold=$practiceStatus holds=$coverageHolds " +
                                        "progress=$conversationProgress->$next"
                                )
                                if (next != conversationProgress) {
                                    conversationProgress = next
                                    practiceTurn = 0
                                    db.conversationDao().updateProgress(conversationId, next, 0)
                                    refreshProgressLabel()
                                }
                            }
                        } else {
                            coverageHolds = 0
                            tangentUsed = false
                            coverageMisses = 0
                            val next: Int
                            if (practiceStatus == "GO") {
                                // 用户已回答当前批：整批推进一次，下一轮练下一批
                                next = coverageBatchEnd.coerceAtMost(schedule.total)
                            } else {
                                val covered = schedule.lastCoveredIndex(
                                    assistantMessage,
                                    coverageStart,
                                    coverageEnd,
                                    chinese = chineseCoverage
                                )
                                next = when {
                                    covered != null -> (covered + 1).coerceAtMost(coverageEnd)
                                    coverageMisses + 1 >= 2 -> {
                                        coverageMisses = 0
                                        coverageBatchEnd.coerceAtMost(schedule.total)
                                    }
                                    else -> {
                                        coverageMisses++
                                        conversationProgress
                                    }
                                }
                            }
                            LogUtils.i(
                                "Coverage",
                                "window=$coverageStart-$coverageEnd status=$practiceStatus " +
                                    "progress=$conversationProgress->$next misses=$coverageMisses " +
                                    "strictness=$strictnessKey difficulty=${AppSettings.difficulty}"
                            )
                            if (next != conversationProgress || practiceTurn != 0) {
                                conversationProgress = next
                                practiceTurn = 0
                                db.conversationDao().updateProgress(conversationId, next, 0)
                                refreshProgressLabel()
                            }
                        }
                    } else {
                        coverageMisses = 0
                        coverageHolds = 0
                        if (practiceTurn != 0) {
                            practiceTurn = 0
                            db.conversationDao().updateProgress(conversationId, conversationProgress, 0)
                        }
                    }
                } else {
                    val teachingUnit = unitRule != null && schedule != null
                    val totalTurns = Constants.practiceTurnsFor(_uiState.value.conversationMode)
                    val nextTurn = if (teachingUnit) {
                        if (practiceTurn + 1 >= totalTurns) 0 else practiceTurn + 1
                    } else {
                        0
                    }
                    val next = if (teachingUnit && practiceTurn + 1 >= totalTurns) {
                        coverageNext ?: conversationProgress
                    } else if (teachingUnit) {
                        conversationProgress
                    } else {
                        coverageNext ?: conversationProgress
                    }
                    if (next != conversationProgress || nextTurn != practiceTurn) {
                        conversationProgress = next
                        practiceTurn = nextTurn
                        db.conversationDao().updateProgress(conversationId, next, nextTurn)
                        refreshProgressLabel()
                    }
                }

                // 记录使用情况（无 usage 不崩溃、不记录、写日志、不阻断对话）
                val usage = response.usage
                if (usage != null) {
                    db.usageRecordDao().insert(
                        UsageRecord(
                            type = "llm",
                            provider = llmProvider.getProviderName(),
                            model = response.model,
                            inputTokens = usage.promptTokens,
                            outputTokens = usage.completionTokens,
                            success = true
                        )
                    )
                    // 今日 token 与费用（设置页 / 统计页展示），只记 DeepSeek 的成功调用
                    AppSettings.addLlmUsage(
                        promptTokens = usage.promptTokens,
                        cacheHitTokens = usage.promptCacheHitTokens,
                        cacheMissTokens = usage.promptCacheMissTokens,
                        outputTokens = usage.completionTokens
                    )
                } else {
                    LogUtils.w("ChatViewModel", "LLM 响应无 usage，跳过用量记录")
                }

                // 更新 UI
                val messages = db.messageDao().getByConversationIdSync(conversationId)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    messages = messages,
                    error = null,
                    errorKind = ErrorKind.TRANSIENT
                )

                // AI 自动朗读（可在设置中关闭）：
                // 离线引擎不按字符计费——整条回复照读，引号示范句在原文位置顺读；
                // 云端按字符计费——默认只念双引号里的示范句，一句比整条便宜数倍，
                // 设置里改成「整条回复」才整条念
                if (AppSettings.autoSpeak) {
                    // 先停掉仍停在暂停位置的上一轮，云端引擎的互斥锁才不会被占着
                    ttsProvider.stop()
                    val textToSpeak = when {
                        !isCloudTtsActive() -> assistantMessage
                        AppSettings.cloudAutoSpeakFullReply -> assistantMessage
                        // 覆盖模式每句都带引号关键词，取最长引号会念成关键词碎片；
                        // 改读第一整句：有纠错时是纠错句，没有纠错时是第一个练习句
                        coverageMode -> extractFirstSentence(assistantMessage) ?: assistantMessage
                        else -> extractQuotedSpeech(assistantMessage) ?: assistantMessage
                    }
                    speakAndReport(textToSpeak, visualMessage = assistantMessage)
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false)
                setError(e.toUserFriendlyMessage(), errorKindOf(e))
            }
        }
    }

    /**
     * 获取 Chunk 对应的 Lesson ID
     */
    private fun getLessonIdForChunk(chunk: Chunk): Long {
        return chunk.lessonId
    }

    /**
     * 长按单词查词：本地缓存优先，未命中才请求 DeepSeek。
     * 只接受单个英文词，避免把整句发给词典提示词。
     */
    fun lookupWord(raw: String) {
        val word = raw.trim().trim { !it.isLetter() && it != '\'' && it != '-' }
        if (word.length < 2 || word.length > 40 ||
            !Regex("[A-Za-z][A-Za-z'’-]*").matches(word)
        ) {
            _uiState.value = _uiState.value.copy(
                wordLookup = WordLookupState.Error(
                    word.ifBlank { raw.trim() },
                    bi("请选择一个英文单词", "Select a single English word")
                )
            )
            return
        }
        val cacheKey = word.lowercase()
        val cached = WordLookupCache.get(getApplication(), cacheKey)
        if (cached != null) {
            _uiState.value = _uiState.value.copy(wordLookup = WordLookupState.Success(cached))
            return
        }
        _uiState.value = _uiState.value.copy(wordLookup = WordLookupState.Loading(word))
        viewModelScope.launch {
            try {
                val request = LlmRequest(
                    messages = listOf(
                        LlmMessage(
                            role = "system",
                            content = "You are an English-Chinese learner dictionary. Return only JSON, no markdown: " +
                                "{\"word\":\"...\",\"phonetic\":\"/.../\",\"meaning\":\"...\",\"examples\":[{\"en\":\"...\",\"zh\":\"...\"},{\"en\":\"...\",\"zh\":\"...\"}]}. " +
                                "Use American IPA. Give a concise Chinese meaning and exactly two short example sentences with Chinese translations."
                        ),
                        LlmMessage(role = "user", content = word)
                    ),
                    model = Constants.DEEPSEEK_CHAT_MODEL
                )
                val provider = getLlmProvider()
                val response = provider.chat(request)
                val content = response.choices.firstOrNull()?.message?.content
                    ?: throw IOException(bi("没有收到解释", "No definition received"))
                val json = extractJsonObject(content)
                    ?: throw IOException(bi("解释格式不正确", "Invalid definition format"))
                val parsed = Gson().fromJson(json, WordEntry::class.java)
                    ?: throw IOException(bi("解释格式不正确", "Invalid definition format"))
                val entry = parsed.copy(
                    word = parsed.word.ifBlank { word },
                    examples = parsed.examples.orEmpty().take(2)
                )
                if (entry.meaning.isBlank()) {
                    throw IOException(bi("没有收到词义", "No meaning received"))
                }
                WordLookupCache.put(getApplication(), cacheKey, entry)
                _uiState.value = _uiState.value.copy(wordLookup = WordLookupState.Success(entry))
                response.usage?.let { usage ->
                    db.usageRecordDao().insert(
                        UsageRecord(
                            type = "llm",
                            provider = provider.getProviderName(),
                            model = response.model,
                            inputTokens = usage.promptTokens,
                            outputTokens = usage.completionTokens,
                            success = true
                        )
                    )
                    AppSettings.addLlmUsage(
                        promptTokens = usage.promptTokens,
                        cacheHitTokens = usage.promptCacheHitTokens,
                        cacheMissTokens = usage.promptCacheMissTokens,
                        outputTokens = usage.completionTokens
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    wordLookup = WordLookupState.Error(word, e.toUserFriendlyMessage())
                )
            }
        }
    }

    fun dismissWordLookup() {
        _uiState.value = _uiState.value.copy(wordLookup = null)
    }

    /** 查词卡片的单词/例句点读：强制英文，沿用当前离线/云端引擎 */
    fun speakLookupText(text: String) {
        if (text.isBlank()) return
        ttsProvider.stop()
        viewModelScope.launch {
            try {
                ttsProvider.speak(text, language = "en-US")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(getApplication(), e.toUserFriendlyMessage(), Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * 手动朗读指定文本
     * speakingMessage 仅用于气泡播放态视觉（喇叭→暂停+光晕），不影响朗读业务逻辑
     */
    fun speakText(text: String, isUser: Boolean = false) {
        // 先停掉上一轮：云端引擎的 speak() 用互斥锁串行化，
        // 若上一轮还停在暂停状态，新朗读会一直等锁
        ttsProvider.stop()
        viewModelScope.launch { speakAndReport(text, isUser = isUser) }
    }

    /**
     * 朗读一条消息，并把云端失败原因交给 UI 弹窗（重试/切离线/知道了）
     * 失败不抛异常：提供者内部消化，这里只取原因
     * visualMessage 决定点亮哪个气泡——自动朗读只念引号那句时，气泡里存的仍是完整回复
     */
    private suspend fun speakAndReport(
        text: String,
        visualMessage: String = text,
        isUser: Boolean = false
    ) {
        _uiState.value = _uiState.value.copy(
            speakingMessage = visualMessage,
            speakingIsUser = isUser,
            speakingSource = speakingSourceLabel(),
            speakingPaused = false,
            ttsError = null,
            ttsErrorText = null,
            ttsErrorIsUser = false
        )
        try {
            ttsProvider.speak(text)
            val error = ttsProvider.takeLastError()
            if (error != null) {
                _uiState.value = _uiState.value.copy(
                    ttsError = error,
                    ttsErrorText = text,
                    ttsErrorIsUser = isUser
                )
            }
        } finally {
            if (_uiState.value.speakingMessage == visualMessage &&
                _uiState.value.speakingIsUser == isUser
            ) {
                _uiState.value = _uiState.value.copy(
                    speakingMessage = null,
                    speakingIsUser = false,
                    speakingSource = null,
                    speakingPaused = false
                )
            }
        }
    }

    private val quotedSpeech = Regex("""["“]([^"“”]+)["”]""")
    private val firstSentenceEnd = Regex("""[.!?](?:["”])?(?=\s|$)""")

    /**
     * 英文覆盖模式的云端自动朗读：只读第一整句，不读引号里的关键词。
     * 太短的 "Hi!" "Mr." 这类片段跳过，避免把缩写当整句。
     */
    private fun extractFirstSentence(text: String): String? {
        val body = text.trim()
            .removeSurrounding("\"")
            .removeSurrounding("“", "”")
            .trim()
        if (body.isEmpty()) return null
        val end = firstSentenceEnd.findAll(body)
            .map { it.range.last }
            .firstOrNull { body.substring(0, it + 1).trim().length >= 8 }
            ?: return body
        return body.substring(0, end + 1).trim().takeIf { it.isNotBlank() }
    }

    /**
     * 取回复里双引号内的示范句（AI 给出的正确说法）；没有引号返回 null，由调用方退回整条朗读
     * 先把整条回复外层的引号剥掉：三种人设的提示词里都写着「你回 "……"」，
     * 模型有时会照着把整条回复也套进引号，不剥就会把接话碎片当成示范句
     * 仍有多个候选时取最长的一段
     */
    private fun extractQuotedSpeech(text: String): String? {
        val body = text.trim()
            .removeSurrounding("\"")
            .removeSurrounding("“", "”")
        return quotedSpeech.findAll(body)
            .maxByOrNull { it.groupValues[1].length }
            ?.groupValues?.get(1)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    /** 是否正在用按字符计费的云端引擎（配了 Key 且档位选了云端） */
    private fun isCloudTtsActive(): Boolean {
        val hasKey = AppSettings.cosyVoiceApiKey.isNotBlank()
        val engine = AppSettings.ttsEngine
        return hasKey && (engine == Constants.TTS_ENGINE_MINIMAX || engine == Constants.TTS_ENGINE_COSYVOICE)
    }

    /** 朗读来源提示：引擎档位 + 陪练角色，全部用人话，不出现品牌名和音色 ID */
    private fun speakingSourceLabel(): String {
        val engine = when {
            !isCloudTtsActive() -> if (ttsProvider.getProviderName() == "SystemTTS") {
                bi("系统", "System")
            } else {
                bi("离线", "Offline")
            }
            AppSettings.ttsEngine == Constants.TTS_ENGINE_MINIMAX -> bi("云端·情感", "Cloud · Expressive")
            else -> bi("云端·标准", "Cloud · Standard")
        }
        val role = when (AppSettings.conversationMode) {
            Constants.CONV_MODE_CLASSMATE -> bi("同学", "Classmate")
            Constants.CONV_MODE_FRIEND -> bi("朋友", "Friend")
            else -> bi("老师", "Teacher")
        }
        return "$engine·$role"
    }

    /** 云端朗读失败弹窗：用同一条消息再读一次 */
    fun retryTts() {
        val text = _uiState.value.ttsErrorText ?: return
        val isUser = _uiState.value.ttsErrorIsUser
        viewModelScope.launch { speakAndReport(text, isUser = isUser) }
    }

    /** 云端朗读失败弹窗：切回离线引擎并立刻重读这条（模型未下载时落到系统语音） */
    fun switchToOfflineAndRetry() {
        AppSettings.ttsEngine = Constants.TTS_ENGINE_OFFLINE
        TtsManager.refreshProvider()
        updateTtsStatus()
        retryTts()
    }

    /** 云端朗读失败弹窗：只关弹窗，不做任何事 */
    fun dismissTtsError() {
        _uiState.value = _uiState.value.copy(
            ttsError = null,
            ttsErrorText = null,
            ttsErrorIsUser = false
        )
    }

    /**
     * 暂停当前朗读（气泡播放态点暂停时调用）：停在当前位置，再点播放从这里继续
     * 系统 TTS 兜底不支持暂停，按原来的"停止"处理
     */
    fun pauseSpeaking() {
        if (_uiState.value.speakingMessage == null) return
        if (!ttsProvider.supportsPause()) {
            stopSpeaking()
            return
        }
        ttsProvider.pause()
        _uiState.value = _uiState.value.copy(speakingPaused = true)
    }

    /** 从暂停处继续朗读 */
    fun resumeSpeaking() {
        if (_uiState.value.speakingMessage == null) return
        ttsProvider.resume()
        _uiState.value = _uiState.value.copy(speakingPaused = false)
    }

    /**
     * 停止当前朗读（气泡播放态点暂停时调用）
     */
    fun stopSpeaking() {
        ttsProvider.stop()
        _uiState.value = _uiState.value.copy(
            speakingMessage = null,
            speakingIsUser = false,
            speakingSource = null,
            speakingPaused = false
        )
    }

    /**
     * 更新 TTS 状态
     */
    private fun updateTtsStatus() {
        _uiState.value = _uiState.value.copy(
            ttsStatus = ttsProvider.getInitStatus(),
            ttsStatusMessage = ttsProvider.getInitStatusMessage()
        )
    }

    /**
     * 取消解析：真的取消任务，并让 DocumentProcessor 清掉这条文档记录
     */
    fun cancelParsing() {
        parseJob?.cancel()
    }

    /**
     * 开始语音输入（按住说话）
     * 每次按住前实时校验录音权限
     * 识别器在主线程同步启动，保证松手时 stopListening 一定生效
     */
    fun startVoiceInput() {
        val context = getApplication<Application>()

        // 实时权限校验
        if (androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.RECORD_AUDIO
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            _uiState.value = _uiState.value.copy(showPermissionDialog = true)
            return
        }

        // 暂停 TTS 播放，避免干扰识别
        ttsProvider.stop()

        _uiState.value = _uiState.value.copy(
            isSttListening = true,
            sttPartialText = null,
            recordingAmplitude = 0
        )
        dismissError()

        // 识别固定英文：混合模式只影响 AI 回复语言，用户说的仍是英语；
        // 用 zh-CN 识别器会把英文按中文近音解码，识别结果不可用
        val started = sttEngine.beginListening(Constants.STT_LANGUAGE_EN)
        if (!started) {
            _uiState.value = _uiState.value.copy(isSttListening = false, sttPartialText = null)
            return
        }

        // 协程等待本轮识别结果
        viewModelScope.launch {
            val text = normalizeSttText(sttEngine.awaitResult())

            _uiState.value = _uiState.value.copy(
                isSttListening = false,
                sttPartialText = null,
                recordingAmplitude = 0,
                sttRecognizedText = text.ifBlank { null }
            )
        }
    }

    /**
     * 规范化 STT 识别文本（系统识别引擎常返回全小写）
     * 1. 句首字母大写（含句号/问号/感叹号后的首字母）
     * 2. 英文单词 "I"（含 I'm / I'll 等缩写）大写
     */
    private fun normalizeSttText(text: String): String {
        if (text.isBlank()) return text

        var result = text.trim()

        // 句首及 . ! ? 之后的首字母大写
        result = result.replace(Regex("(^|[.!?]\\s+)([a-z])")) { match ->
            match.groupValues[1] + match.groupValues[2].uppercase()
        }

        // 独立的 i 大写（\b 为单词边界，hi 里的 i 不受影响；i'm 会变成 I'm）
        result = result.replace(Regex("\\bi\\b"), "I")
        result = result.replace(Regex("\\bi(?=')"), "I")

        return result
    }

    /**
     * 停止语音输入（松手 → 出最终结果并发送）
     */
    fun stopVoiceInput() {
        sttEngine.stopListening()
    }

    /**
     * 取消语音输入（按住时上滑再松手 → 丢弃本轮识别，不发送）
     */
    fun cancelVoiceInput() {
        sttEngine.cancelRecognition()
        _uiState.value = _uiState.value.copy(
            isSttListening = false,
            sttPartialText = null,
            sttRecognizedText = null,
            recordingAmplitude = 0
        )
    }

    /**
     * 消费 STT 识别文本（填入输入框后清空状态）
     */
    fun consumeSttText() {
        _uiState.value = _uiState.value.copy(sttRecognizedText = null)
    }

    /**
     * 隐藏权限引导对话框
     */
    fun hidePermissionDialog() {
        _uiState.value = _uiState.value.copy(showPermissionDialog = false)
    }

    /**
     * 用户在系统授权弹窗里点了拒绝：展示"去设置"引导
     */
    fun showPermissionDeniedDialog() {
        _uiState.value = _uiState.value.copy(showPermissionDialog = true)
    }

    /**
     * 切换练习语言（抽屉「练习语言」）。和切角色一样不新建会话、不清历史，
     * 新的提示词组和朗读音色从下一条回复起生效；
     * 课文则必须跟着换——另一种语言的课文不能继续进提示词
     */
    fun setPracticeLanguage(language: PracticeLanguage) {
        if (_uiState.value.practiceLanguage == language) return
        applyPracticeLanguage(language)
        viewModelScope.launch { restoreLanguageContext(language) }
    }

    /** 只落语言本身：设置项、朗读路由、离线模型清单、文档库分组 */
    private fun applyPracticeLanguage(language: PracticeLanguage) {
        AppSettings.practiceLanguage = language
        // 离线清单按语言取：练中文要额外下 dict/ 和 espeak-ng-data/，
        // 老用户只下过英文那 8 个文件时这里会判为未就绪，设置页出现"继续下载"入口
        val downloader = TtsManager.getDownloader()
        TtsManager.refreshProvider()
        _uiState.value = _uiState.value.copy(
            practiceLanguage = language,
            ttsModelReady = downloader.isModelReady(),
            modelDownloadedBytes = downloader.getDownloadedBytes(),
            modelTotalBytes = downloader.getTotalBytes()
        )
        applyDocumentLanguageFilter()
    }

    private fun fitsCurrentLanguage(document: Document): Boolean =
        document.language.isBlank() || document.language == _uiState.value.practiceLanguage.id

    /**
     * 换语言后落到该语言的会话上，不把中文课文带进英语练习：
     * 1) 当前会话本来就属于目标语言 → 保持不动
     * 2) 该语言有历史会话 → 切到最近一条，按它的课本/范围恢复
     * 3) 该语言有上次用的课文 → 只挂课文，发下一条消息时按它建会话
     * 4) 什么都没有 → 自由对话
     */
    private suspend fun restoreLanguageContext(language: PracticeLanguage) {
        val current = currentConversationId?.let { db.conversationDao().getById(it) }
        if (current != null) {
            val document = current.documentId?.let { db.documentDao().getById(it) }
            if (PracticeLanguage.of(languageFor(current, document)) == language) return
        }

        val latest = db.conversationDao().getLatestByLanguage(language.id)
        if (latest != null) {
            activateConversation(latest)
            return
        }

        val lastDocId = AppSettings.lastDocumentId
        val document = if (lastDocId != -1L) {
            db.documentDao().getById(lastDocId)?.takeIf { fitsCurrentLanguage(it) }
        } else null

        if (document != null) {
            loadDocumentIntoState(document, emptySet())
        } else {
            clearDocumentState()
        }
        conversationHistory = emptyList()
        currentConversationId = null
        _uiState.value = _uiState.value.copy(
            messages = emptyList(),
            currentConversationId = null
        )
    }

    /**
     * 显式设置讲解方式（顶栏语言胶囊下拉选择调用）
     * TARGET_ONLY=只用目标语言，NATIVE_ASSISTED=目标语言为主、母语做简短说明
     */
    fun setExplanationMode(mode: ExplanationMode) {
        AppSettings.explanationMode = mode
        _uiState.value = _uiState.value.copy(explanationMode = mode)
    }

    /**
     * 开始跟读录音（AudioRecord PCM）
     */
    fun startShadowRecording() {
        val context = getApplication<Application>()

        if (androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.RECORD_AUDIO
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            _uiState.value = _uiState.value.copy(showPermissionDialog = true)
            return
        }

        // ① 暂停 TTS ② 释放 TTS 焦点（AudioRecorder 内部 abandon）③ 请求录音焦点
        ttsProvider.stop()

        _uiState.value = _uiState.value.copy(isRecording = true)
        dismissError()
        audioRecorder.startRecording()
    }

    /**
     * 停止跟读录音
     */
    fun stopShadowRecording() {
        audioRecorder.stopRecording()
        _uiState.value = _uiState.value.copy(isRecording = false)
    }

    /**
     * 停止 TTS
     */
    fun stopTts() {
        ttsProvider.stop()
    }

    /**
     * 提交 STT 识别文本（通话模式直接发送）
     */
    fun submitSttText() {
        val text = _uiState.value.sttRecognizedText
        if (!text.isNullOrBlank()) {
            sendMessage(text)
            _uiState.value = _uiState.value.copy(sttRecognizedText = null)
        }
    }

    /**
     * 设置跟读句
     */
    fun setPracticeSentence(sentence: String) {
        currentPracticeSentence = sentence
        _uiState.value = _uiState.value.copy(currentPracticeSentence = sentence)
    }

    /**
     * 清除跟读句
     */
    fun clearPracticeSentence() {
        currentPracticeSentence = null
        _uiState.value = _uiState.value.copy(currentPracticeSentence = null)
    }

    /**
     * 新建对话：保留当前课文和勾选范围，只清空消息。
     * 会话行等第一条消息发出时再建，免得历史里塞一堆空会话
     */
    fun newConversation() {
        currentConversationId = null
        conversationHistory = emptyList()
        currentPracticeSentence = null
        _uiState.value = _uiState.value.copy(
            messages = emptyList(),
            currentConversationId = null,
            currentPracticeSentence = null,
            showConversationHistory = false
        )
    }

    /**
     * 显示会话历史
     */
    fun showConversationHistory() {
        _uiState.value = _uiState.value.copy(showConversationHistory = true)
    }

    /**
     * 隐藏会话历史
     */
    fun hideConversationHistory() {
        _uiState.value = _uiState.value.copy(showConversationHistory = false)
    }

    /**
     * 显示练习统计：先算好统计再弹出——弹层滑入一半时内容从「统计中…」换成整表、高度突变会显得卡
     */
    fun showStatistics() {
        if (_uiState.value.showStatistics) return
        viewModelScope.launch {
            val stats = PracticeStatsLoader.load(db, _uiState.value.practiceLanguage)
            _uiState.value = _uiState.value.copy(
                showStatistics = true,
                statistics = stats,
                deepSeekBalance = if (AppSettings.apiKey.isBlank()) bi("未配置", "Not set") else null,
                deepSeekBalanceFailed = false
            )
            // DeepSeek 余额：已配置就去查官方接口（失败降级显示）
            if (AppSettings.apiKey.isBlank()) return@launch
            val result = runCatching { DeepSeekBalance.query() }.getOrNull()
            if (!_uiState.value.showStatistics) return@launch
            _uiState.value = _uiState.value.copy(
                deepSeekBalance = result?.let { formatBalance(it) },
                deepSeekBalanceFailed = result == null
            )
        }
    }

    private fun formatBalance(b: DeepSeekBalance.Balance): String = when (b.currency) {
        "CNY" -> "¥${b.total}"
        "USD" -> "\$${b.total}"
        else -> "${b.total} ${b.currency}"
    }

    fun hideStatistics() {
        // 不清 statistics：关弹层时内容树若重建，整个统计页会在收起动画里重组合；
        // 下次打开会重新算新数据并覆盖，留着不影响正确性
        _uiState.value = _uiState.value.copy(showStatistics = false)
    }

    /**
     * 切换到某个历史会话：按这条会话记的课本/范围/语言整份恢复，再继续聊
     */
    fun selectConversation(id: Long) {
        viewModelScope.launch {
            val conversation = db.conversationDao().getById(id) ?: return@launch
            activateConversation(conversation)
            db.conversationDao().updateTimestamp(id, System.currentTimeMillis())
            _uiState.value = _uiState.value.copy(showConversationHistory = false)
        }
    }

    /**
     * 删除某个会话（级联删除其消息）。
     * 删的是当前会话时接同一篇课文里最近的一条；没有就保留课文和范围，下条消息自动新建
     */
    fun deleteConversation(id: Long) {
        viewModelScope.launch {
            db.conversationDao().deleteById(id)
            if (currentConversationId != id) return@launch

            val language = _uiState.value.practiceLanguage.id
            val other = currentDocumentId
                ?.let { db.conversationDao().getLatestForDocument(it, language) }
                ?: db.conversationDao().getLatestFree(language)

            if (other != null) {
                activateConversation(other)
            } else {
                currentConversationId = null
                conversationHistory = emptyList()
                _uiState.value = _uiState.value.copy(
                    messages = emptyList(),
                    currentConversationId = null
                )
            }
        }
    }

    /**
     * 由消息列表重建 (user, assistant) 上下文对
     */
    private fun buildConversationPairs(messages: List<Message>): List<Pair<String, String>> {
        val pairs = mutableListOf<Pair<String, String>>()
        var lastUser: String? = null
        for (m in messages) {
            when (m.role) {
                "user" -> lastUser = m.content
                "assistant" -> {
                    val u = lastUser
                    if (u != null) {
                        pairs.add(u to m.content)
                        lastUser = null
                    }
                }
            }
        }
        return pairs
    }

    /** 从一段回复里取出问句 */
    private fun extractQuestions(text: String): List<String> =
        Regex("[^.!?\\n]*\\?")
            .findAll(text)
            .map { it.value.trim() }
            .filter { it.length in 12..160 }
            .toList()

    /** 从最近的历史消息里回填问过的问题，按小写去重，只留最近 6 条 */
    private fun questionsFrom(messages: List<Message>): List<String> =
        messages.filter { it.role == "assistant" }
            .flatMap { extractQuestions(it.content) }
            .distinctBy { it.lowercase() }
            .takeLast(MAX_ASKED_QUESTIONS)

    /**
     * 加载文档库：Room 流给全量，界面只展示当前练习语言那一侧
     */
    fun loadDocumentLibrary() {
        viewModelScope.launch {
            db.documentDao().getAll().collect { documents ->
                allDocuments = documents
                applyDocumentLanguageFilter()
            }
        }
    }

    /**
     * 按练习语言过滤文档库。language 为空是回填还没跑完（或极老的行）的文档，
     * 两侧都显示——课文凭空从列表里消失比混排更容易让用户以为数据丢了
     */
    private fun applyDocumentLanguageFilter() {
        val language = _uiState.value.practiceLanguage.id
        _uiState.value = _uiState.value.copy(
            documents = allDocuments.filter { it.language == language || it.language.isBlank() }
        )
    }

    fun loadLastConversation() {
        // 启动时一次性恢复：最近会话带着它自己的课本/范围/语言回来
        viewModelScope.launch {
            db.conversationDao().backfillDocumentFromLesson()
            db.conversationDao().backfillLanguageFromDocument()
            db.conversationDao().markUntaggedAsEnglish()

            if (currentConversationId != null) return@launch
            val latest = db.conversationDao().getLatestByLanguage(_uiState.value.practiceLanguage.id)
            if (latest != null) {
                activateConversation(latest)
            } else {
                restoreLastDocumentForCurrentLanguage()
            }
        }
        // 持续把会话列表同步到 state，供"会话历史"页显示
        viewModelScope.launch {
            db.conversationDao().getAll().collect { list ->
                _uiState.value = _uiState.value.copy(conversations = list)
            }
        }
    }

    /**
     * 批量删除文档（文档库多选删除）
     */
    fun deleteDocuments(documents: List<Document>) {
        viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                documents.forEach { document ->
                    // 会话不能继续指向已删的课文，先解绑再删行，否则重启恢复会拿到空课文
                    db.conversationDao().clearBindingForDocument(document.id)
                    db.documentDao().deleteById(document.id)
                    // 只删数据库行会留下缓存副本，攒久了白占存储
                    DocumentProcessor.deleteCachedCopy(context, document.filePath)
                }
                // 如果当前文档被删除，退回自由对话：保留已产生的历史消息
                if (documents.any { it.id == currentDocumentId }) {
                    clearDocumentState(clearLastDocument = true)
                }
            } catch (e: Exception) {
                setError(
                    bi("删除失败：${e.message}", "Delete failed: ${e.message}"),
                    ErrorKind.RESULT
                )
            }
        }
    }

    /**
     * 清空所有数据（设置页）：文档、课程、分块、会话、消息、用量记录
     */
    fun clearAllData(onComplete: () -> Unit) {
        viewModelScope.launch {
            try {
                // clearAllTables 是阻塞调用且禁止在主线程执行，必须切到 IO
                withContext(Dispatchers.IO) {
                    db.clearAllTables()
                    DocumentProcessor.clearUploadCache(getApplication())
                }
                // 表已清空，这里只重置内存状态，绝不能再往库里插会话
                AppSettings.lastDocumentId = -1L
                currentConversationId = null
                clearDocumentState()
                conversationHistory = emptyList()
                _uiState.value = _uiState.value.copy(
                    messages = emptyList(),
                    currentConversationId = null,
                    conversations = emptyList(),
                    documents = emptyList()
                )
                onComplete()
            } catch (e: Exception) {
                setError(
                    bi("清空数据失败：${e.message}", "Failed to clear data: ${e.message}"),
                    ErrorKind.RESULT
                )
            }
        }
    }

    /**
     * 切换文档：这篇课文聊过就接着最近那条会话，没聊过才从全文档开始
     */
    fun switchDocument(document: Document) {
        viewModelScope.launch {
            try {
                if (document.id == currentDocumentId) return@launch

                val latest = db.conversationDao()
                    .getLatestForDocument(document.id, _uiState.value.practiceLanguage.id)
                if (latest != null) {
                    activateConversation(latest)
                    db.conversationDao().updateTimestamp(latest.id, System.currentTimeMillis())
                } else {
                    loadDocumentIntoState(document, emptySet())
                    conversationHistory = emptyList()
                    currentConversationId = null
                    _uiState.value = _uiState.value.copy(
                        messages = emptyList(),
                        currentConversationId = null
                    )
                }
            } catch (e: Exception) {
                setError(
                    bi("切换文档失败：${e.message}", "Failed to switch document: ${e.message}"),
                    ErrorKind.RESULT
                )
            }
        }
    }

    /**
     * 设置练习模式
     */
    fun setPracticeMode(mode: String) {
        if (mode == practiceMode) return
        practiceMode = mode
        // 持久化：重启后发送按钮的启用条件依赖练习模式，不能丢
        AppSettings.practiceMode = mode
        // 只切换练习模式，不新建对话：保留当前历史，下一条消息起按新范围规则回复
        _uiState.value = _uiState.value.copy(practiceMode = mode)
        // 跟读按句显示进度、其它模式小范围显示「全篇」，换模式要立刻刷新提示
        refreshProgressLabel()
    }

    fun setConversationMode(mode: String) {
        if (mode == _uiState.value.conversationMode) return
        // 持久化陪练角色，TTS 按模式选择音色（重启后恢复）
        AppSettings.conversationMode = mode
        _uiState.value = _uiState.value.copy(conversationMode = mode)
        // 各角色轮数和节奏不同，换角色时从本段第一轮重新开始
        practiceTurn = 0
        coverageMisses = 0
        coverageHolds = 0
        refreshProgressLabel()
        currentConversationId?.let { id ->
            viewModelScope.launch {
                db.conversationDao().updateProgress(id, conversationProgress, 0)
            }
        }
    }

    // ============================================
    // Kokoro 模型下载管理（引导页/设置页共用）
    // ============================================

    /**
     * 开始下载 Kokoro 模型（仅 Wi-Fi、断点续传，规则7）
     */
    fun startModelDownload() {
        if (_uiState.value.isModelDownloading) return
        _uiState.value = _uiState.value.copy(
            isModelDownloading = true,
            modelDownloadError = null
        )
        viewModelScope.launch {
            TtsManager.getDownloader().download()
        }
    }

    /**
     * 取消下载（已下载部分保留，下次断点续传）
     */
    fun cancelModelDownload() {
        TtsManager.getDownloader().cancel()
        _uiState.value = _uiState.value.copy(isModelDownloading = false)
    }

    /**
     * 跳过引导页（规则7：跳过则本地 TTS 不可用，降级系统 TTS）
     */
    fun skipTtsSetup() {
        AppSettings.ttsSetupDone = true
        _uiState.value = _uiState.value.copy(showTtsSetup = false)
    }

    /**
     * 删除已下载的 Kokoro 模型（设置页），并释放 Kokoro 实例回退系统 TTS
     */
    fun deleteTtsModel() {
        TtsManager.releaseKokoro()
        TtsManager.getDownloader().deleteModel()
        // 删除后回退到系统 TTS（降级）
        TtsManager.refreshProvider()
        _uiState.value = _uiState.value.copy(
            ttsModelReady = false,
            modelDownloadedBytes = 0
        )
    }

    fun toggleVoiceMode() {
        isVoiceMode = !isVoiceMode
        _uiState.value = _uiState.value.copy(isVoiceMode = isVoiceMode)
    }

    /**
     * 显示文档库
     */
    fun showDocumentLibrary() {
        _uiState.value = _uiState.value.copy(showDocumentLibrary = true)
    }

    /**
     * 隐藏文档库
     */
    fun hideDocumentLibrary() {
        _uiState.value = _uiState.value.copy(showDocumentLibrary = false)
    }

    /**
     * 统一报错入口。瞬时报错会自动淡出，其余类型留在界面上直到用户关闭。
     * 调用方若同时还要改别的状态，先 copy 别的字段再调这里（这里只做 error/errorKind）
     */
    private fun setError(message: String?, kind: ErrorKind = ErrorKind.TRANSIENT) {
        errorHideJob?.cancel()
        errorHideJob = null
        _uiState.value = _uiState.value.copy(error = message, errorKind = kind)
        if (message != null && kind == ErrorKind.TRANSIENT) {
            errorHideJob = viewModelScope.launch {
                delay(Constants.TRANSIENT_ERROR_AUTO_HIDE_MS)
                if (_uiState.value.error == message) {
                    _uiState.value = _uiState.value.copy(
                        error = null,
                        errorKind = ErrorKind.TRANSIENT
                    )
                }
            }
        }
    }

    /** 红字右侧「关闭」/ 重新发起请求时的清场 */
    fun dismissError() = setError(null)

    /**
     * 同一个 error 字段装着性质完全不同的失败，靠异常类型分流：
     * 密钥/余额类要用户去设置页处理（常驻并给入口），429 和 5xx、连不上/超时是瞬时，
     * 其余本地异常属于操作结果
     */
    private fun errorKindOf(e: Throwable): ErrorKind = when {
        e is HttpException -> when (e.code()) {
            401, 402, 403 -> ErrorKind.ACTION
            429 -> ErrorKind.TRANSIENT
            in 500..599 -> ErrorKind.TRANSIENT
            else -> ErrorKind.RESULT
        }

        e is IOException -> ErrorKind.TRANSIENT
        else -> ErrorKind.RESULT
    }

    /**
     * 监听网络恢复：断网时留下的红字必须在网好了之后自己消失，
     * 否则用户看到"连接超时"挂在已经能正常聊的界面上，以为还在断网
     */
    private fun registerNetworkListener() {
        val cm = getApplication<Application>()
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                viewModelScope.launch {
                    val state = _uiState.value
                    if (state.error != null && state.errorKind == ErrorKind.TRANSIENT) {
                        setError(
                            bi("网络已恢复，可以重试", "Back online — send again"),
                            ErrorKind.TRANSIENT
                        )
                    }
                }
            }
        }
        connectivityManager = cm
        networkCallback = callback
        try {
            cm.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
        } catch (e: Exception) {
            LogUtils.w("ChatViewModel", "注册网络监听失败: ${e.message}")
        }
    }

    private fun unregisterNetworkListener() {
        val cm = connectivityManager ?: return
        networkCallback?.let {
            try {
                cm.unregisterNetworkCallback(it)
            } catch (_: Exception) {
            }
        }
        connectivityManager = null
        networkCallback = null
    }

    override fun onCleared() {
        super.onCleared()
        // 规则10：页面销毁时停止 TTS 播放并释放音频焦点
        // Kokoro/系统朗读实例由 TtsManager 应用级缓存，此处只停止播放不销毁
        unregisterMicRecordingListener()
        unregisterNetworkListener()
        errorHideJob?.cancel()
        TtsManager.stop()
        audioRecorder.release()
        sttEngine.destroy()
    }

    /**
     * 监听全局麦克风占用：系统输入法语音输入、其他 App 录音都会触发，
     * 一旦有活动录音就停止当前朗读，避免 AI 声音盖过用户说话。
     */
    private fun registerMicRecordingListener() {
        val am = getApplication<Application>()
            .getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val callback = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
                if (configs.isNotEmpty()) {
                    Handler(Looper.getMainLooper()).post { TtsManager.stop() }
                }
            }
        }
        audioManager = am
        recordingCallback = callback
        try {
            am.registerAudioRecordingCallback(callback, Handler(Looper.getMainLooper()))
        } catch (e: Exception) {
            LogUtils.w("ChatViewModel", "注册录音监听失败: ${e.message}")
        }
    }

    private fun unregisterMicRecordingListener() {
        val am = audioManager ?: return
        recordingCallback?.let {
            try {
                am.unregisterAudioRecordingCallback(it)
            } catch (_: Exception) {
            }
        }
        audioManager = null
        recordingCallback = null
    }
}

/**
 * 英文覆盖模式防重复提问：只记最近 6 条
 */
private const val MAX_ASKED_QUESTIONS = 6

/**
 * 主界面报错的性质，决定它怎么消失、带什么操作
 *
 * TRANSIENT 瞬时（断网、超时、429、5xx、录音识别失败）：自动淡出，网络恢复时提前清
 * ACTION   要用户去处理（密钥无效、余额不足）：常驻，右侧给「去设置」入口
 * RESULT   操作结果（解析/删除/切换文档失败）：常驻，只能手动关闭
 */
enum class ErrorKind { TRANSIENT, ACTION, RESULT }

/**
 * 聊天界面 UI 状态
 */
data class ChatUiState(
    val isLoading: Boolean = false,
    val uploadedFileName: String? = null,
    val messages: List<Message> = emptyList(),
    val wordLookup: WordLookupState? = null,
    val speakingMessage: String? = null,
    val speakingIsUser: Boolean = false,
    val speakingSource: String? = null,
    val speakingPaused: Boolean = false,
    val lessons: List<Lesson> = emptyList(),
    val documents: List<Document> = emptyList(),
    val ttsStatus: TtsInitStatus = TtsInitStatus.INITIALIZING,
    val ttsStatusMessage: String = bi("TTS 初始化中...", "Starting TTS..."),
    val error: String? = null,
    val errorKind: ErrorKind = ErrorKind.TRANSIENT,
    val ttsError: String? = null,        // 云端朗读失败原因（弹窗正文）
    val ttsErrorText: String? = null,    // 失败的那条消息原文，供"重试/切离线"重读
    val ttsErrorIsUser: Boolean = false, // 失败的是不是用户气泡，重试时仍点亮同一条
    val parseStage: String = "",
    val parseProgress: Int = 0,
    val selectedLessonIds: Set<Long> = emptySet(),
    val showDocumentLibrary: Boolean = false,
    val showConversationHistory: Boolean = false,
    val showStatistics: Boolean = false,
    val statistics: PracticeStats? = null,
    val deepSeekBalance: String? = null,       // DeepSeek 余额展示文本；null=加载中/未取到
    val deepSeekBalanceFailed: Boolean = false,
    val conversations: List<Conversation> = emptyList(),
    val currentConversationId: Long? = null,
    val currentPracticeSentence: String? = null,
    val progressText: String? = null,          // 顺序练习进度（第X课 · a/b句 / 全篇）
    val isRecording: Boolean = false,
    val recordingDuration: Long = 0,
    val recordingAmplitude: Int = 0,
    val sttRecognizedText: String? = null,
    val sttPartialText: String? = null,          // 按住说话时的中间识别结果
    val isSttListening: Boolean = false,
    val showPermissionDialog: Boolean = false,
    val practiceLanguage: PracticeLanguage = PracticeLanguage.EN,
    val explanationMode: ExplanationMode = ExplanationMode.TARGET_ONLY,
    val practiceMode: String = "conversation",
    val conversationMode: String = Constants.CONV_MODE_TEACHER,
    val isVoiceMode: Boolean = false,
    // ===== Kokoro 模型下载与提示（批次6） =====
    val showTtsSetup: Boolean = false,           // 首次启动显示 TTS 引导页
    val ttsModelReady: Boolean = false,          // Kokoro 模型是否已完整下载
    val isModelDownloading: Boolean = false,     // 是否正在下载模型
    val modelDownloadedBytes: Long = 0,          // 已下载字节（真实进度）
    val modelTotalBytes: Long = 0,               // 模型总字节
    val modelDownloadingFile: String = "",       // 当前正在下载的文件名
    val modelDownloadSpeed: Long = 0,            // 当前下载速度（字节/秒）
    val modelDownloadError: String? = null,      // 下载错误信息
)
