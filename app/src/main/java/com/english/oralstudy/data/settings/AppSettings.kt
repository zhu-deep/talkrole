package com.english.oralstudy.data.settings

import android.content.Context
import android.content.SharedPreferences
import com.english.oralstudy.Constants
import com.english.oralstudy.data.llm.DeepSeekPricing
import com.english.oralstudy.data.security.SecureKeyStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 应用设置存储（SharedPreferences）
 * 在 Application.onCreate 中调用 init() 后全局可用
 */
object AppSettings {

    private const val PREFS_NAME = "oral_study_settings"

    private const val KEY_TTS_SPEED_LEVEL = "tts_speed_level"
    private const val KEY_AUTO_SPEAK = "auto_speak"
    private const val KEY_CLOUD_AUTO_SPEAK_FULL = "cloud_auto_speak_full"
    private const val KEY_CORRECTION_STRICTNESS = "correction_strictness"
    private const val KEY_DIFFICULTY = "difficulty"
    private const val KEY_TTS_SETUP_DONE = "tts_setup_done"
    private const val KEY_KOKORO_MODEL_VERSION = "kokoro_model_version"
    private const val KEY_STRUCTURE_VERSION = "structure_version"
    private const val KEY_ALLOW_MOBILE_DATA_DOWNLOAD = "allow_mobile_data_download"
    private const val KEY_PRACTICE_MODE = "practice_mode"
    private const val KEY_LAST_DOCUMENT_ID = "last_document_id"
    private const val KEY_CONVERSATION_MODE = "conversation_mode"
    private const val KEY_TTS_ENGINE = "tts_engine"
    private const val KEY_LANGUAGE_MIXED = "language_mixed"
    private const val KEY_PRACTICE_LANGUAGE = "practice_language"
    private const val KEY_CHINESE_PINYIN = "chinese_pinyin"
    private const val KEY_USAGE_DATE = "cloud_usage_date"
    private const val KEY_USAGE_COSYVOICE = "cloud_usage_cosyvoice"
    private const val KEY_USAGE_MINIMAX = "cloud_usage_minimax"
    private const val KEY_LLM_USAGE_DATE = "llm_usage_date"
    private const val KEY_LLM_IN_HIT = "llm_usage_in_hit"
    private const val KEY_LLM_IN_MISS = "llm_usage_in_miss"
    private const val KEY_LLM_OUT = "llm_usage_out"
    private const val KEY_LLM_COST = "llm_usage_cost"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_UI_LANGUAGE = "ui_language"
    private const val KEY_LEGAL_ACCEPTED_VERSION = "legal_accepted_version"

    /** 界面语言取值（只影响界面文案，不影响 AI 回复语言） */
    const val LANG_ZH = "zh"
    const val LANG_EN = "en"

    /** 外观模式取值 */
    const val THEME_SYSTEM = "system"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"
    val THEME_OPTIONS = setOf(THEME_SYSTEM, THEME_LIGHT, THEME_DARK)

    /** 纠错严格度取值 */
    const val STRICTNESS_LENIENT = "lenient"
    const val STRICTNESS_STANDARD = "standard"
    const val STRICTNESS_STRICT = "strict"

    private lateinit var prefs: SharedPreferences

    /** 外观模式：让 Compose 能观察，改完立即换主题 */
    private val _themeMode = MutableStateFlow(THEME_SYSTEM)
    val themeModeFlow: StateFlow<String> get() = _themeMode

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        // 旧版本把 API Key 明文写在这里，改用 Keystore 后必须清掉这份残留，
        // 否则 /data/data/.../shared_prefs 里仍能读到明文 Key
        prefs.edit().remove("deepseek_api_key").apply()
        // 记忆注入功能已移除，清掉旧版本留下的本地兴趣/习惯数据
        context.getSharedPreferences("user_memory", Context.MODE_PRIVATE)
            .edit().clear().apply()
        // 旧版本只有一个全局文档指针，一次性搬到当前练习语言那一份，否则升级后"上次的课文"丢了
        if (prefs.contains(KEY_LAST_DOCUMENT_ID)) {
            prefs.edit()
                .putLong(lastDocumentKey(), prefs.getLong(KEY_LAST_DOCUMENT_ID, -1L))
                .remove(KEY_LAST_DOCUMENT_ID)
                .apply()
        }
        _themeMode.value = themeMode
    }

    /**
     * DeepSeek API Key
     * 明文不落 SharedPreferences：写入前用 Keystore 主密钥加密，读取时解密
     */
    val apiKey: String
        get() = SecureKeyStore.getString(Constants.KEY_ALIAS_DEEPSEEK) ?: ""

    /** 保存 DeepSeek Key；加密失败返回 false，设置页据此提示而不是假报"已保存" */
    fun saveApiKey(value: String): Boolean =
        SecureKeyStore.putString(Constants.KEY_ALIAS_DEEPSEEK, value)

    /**
     * CosyVoice（阿里云百炼）API Key
     * 与 DeepSeek Key 各用独立的 Keystore 别名，互不影响：
     * 换百炼 Key 不会动到 DeepSeek 的密文
     */
    val cosyVoiceApiKey: String
        get() = SecureKeyStore.getString(Constants.KEY_ALIAS_COSYVOICE) ?: ""

    /** 云端 TTS Key 必须是可放进 HTTP 头的可见 ASCII；中文、空格、换行都会让 OkHttp 崩溃 */
    fun isValidCloudTtsKey(value: String): Boolean =
        value.isNotBlank() && value.length >= 8 && value.all { it.code in 33..126 }

    /** 已保存的百炼 Key 是否仍可用于云端朗读 */
    val hasValidCloudTtsKey: Boolean
        get() = isValidCloudTtsKey(cosyVoiceApiKey)

    /** 保存百炼 Key；格式非法或加密失败返回 false */
    fun saveCosyVoiceKey(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isNotEmpty() && !isValidCloudTtsKey(trimmed)) return false
        return SecureKeyStore.putString(Constants.KEY_ALIAS_COSYVOICE, trimmed)
    }

    /**
     * 朗读引擎：offline=本机离线（不花钱、无需网络）/ cosyvoice=云端标准 / minimax=云端情感
     * 默认离线——云端要 Key 和外网，用户没配好之前不该静默走网络
     */
    var ttsEngine: String
        get() = prefs.getString(KEY_TTS_ENGINE, Constants.TTS_ENGINE_OFFLINE)
            ?: Constants.TTS_ENGINE_OFFLINE
        set(value) = prefs.edit()
            .putString(KEY_TTS_ENGINE, if (value in Constants.TTS_ENGINE_OPTIONS) value else Constants.TTS_ENGINE_OFFLINE)
            .apply()

    /** 朗读语速档位下标（对应 Constants.TTS_SPEED_OPTIONS 的 5 档：0.5/0.75/1.0/1.25/1.5） */
    var ttsSpeedLevel: Int
        get() = prefs.getInt(KEY_TTS_SPEED_LEVEL, Constants.TTS_SPEED_DEFAULT_INDEX)
            .coerceIn(0, Constants.TTS_SPEED_OPTIONS.size - 1)
        set(value) = prefs.edit()
            .putInt(KEY_TTS_SPEED_LEVEL, value.coerceIn(0, Constants.TTS_SPEED_OPTIONS.size - 1))
            .apply()

    /** 当前全局语速倍率 */
    val ttsSpeed: Float
        get() = Constants.TTS_SPEED_OPTIONS[ttsSpeedLevel]

    /** TTS 引导页是否已完成/跳过（规则7：仅首次启动显示） */
    var ttsSetupDone: Boolean
        get() = prefs.getBoolean(KEY_TTS_SETUP_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_TTS_SETUP_DONE, value).apply()

    /**
     * 本机已装 Kokoro 模型版本（与 Constants.KOKORO_MODEL_VERSION 比对）。
     * 换模型版本时用于触发一次"清旧模型 + 重新引导下载"，
     * 记下新版本号后即使用户跳过下载也不会每次启动都弹引导页
     */
    var kokoroModelVersion: String
        get() = prefs.getString(KEY_KOKORO_MODEL_VERSION, "") ?: ""
        set(value) = prefs.edit().putString(KEY_KOKORO_MODEL_VERSION, value).apply()

    /** 文档结构识别逻辑版本：识别规则改动后递增，触发对已导入文档的自动重解析 */
    var structureVersion: Int
        get() = prefs.getInt(KEY_STRUCTURE_VERSION, 0)
        set(value) = prefs.edit().putInt(KEY_STRUCTURE_VERSION, value).apply()

    /** 结构升级导致练习进度被清零：下次打开聊天页提示一次，免得用户以为进度丢了 */
    var progressResetNotice: Boolean
        get() = prefs.getBoolean(Constants.KEY_PROGRESS_RESET_NOTICE, false)
        set(value) = prefs.edit().putBoolean(Constants.KEY_PROGRESS_RESET_NOTICE, value).apply()

    /** 排句规则版本：切句/标题过滤改动后句子序号含义变化，旧书签需清零 */
    var practiceScheduleVersion: Int
        get() = prefs.getInt(Constants.KEY_PRACTICE_SCHEDULE_VERSION, 0)
        set(value) = prefs.edit().putInt(Constants.KEY_PRACTICE_SCHEDULE_VERSION, value).apply()

    /**
     * 是否允许用移动流量下载离线语音模型（默认关）。
     * 模型 362MB，默认只在 Wi-Fi 下下载；打开开关后不再拦截，也不再逐次询问
     */
    var allowMobileDataDownload: Boolean
        get() = prefs.getBoolean(KEY_ALLOW_MOBILE_DATA_DOWNLOAD, false)
        set(value) = prefs.edit().putBoolean(KEY_ALLOW_MOBILE_DATA_DOWNLOAD, value).apply()

    /** 练习模式（重启后恢复，避免发送按钮因状态丢失而禁用） */
    var practiceMode: String
        get() = prefs.getString(KEY_PRACTICE_MODE, "conversation") ?: "conversation"
        set(value) = prefs.edit().putString(KEY_PRACTICE_MODE, value).apply()

    /** 最近使用的文档 ID（-1 表示无），按练习语言各存一份：
     *  文档库已按语言分组，共用一个指针会让切到练中文时仍恢复那篇英文课文 */
    var lastDocumentId: Long
        get() = prefs.getLong(lastDocumentKey(), -1L)
        set(value) = prefs.edit().putLong(lastDocumentKey(), value).apply()

    private fun lastDocumentKey(): String = "${KEY_LAST_DOCUMENT_ID}_${practiceLanguage.id}"

    /** 当前陪练角色（teacher/classmate/friend），朗读按角色选择音色，重启后恢复 */
    var conversationMode: String
        get() {
            val saved = prefs.getString(KEY_CONVERSATION_MODE, Constants.CONV_MODE_TEACHER)
                ?: Constants.CONV_MODE_TEACHER
            // 旧存档里的"妈妈模式"自动迁移成"同学模式"，历史会话不受影响
            if (saved == Constants.CONV_MODE_MOM_LEGACY) {
                prefs.edit().putString(KEY_CONVERSATION_MODE, Constants.CONV_MODE_CLASSMATE).apply()
                return Constants.CONV_MODE_CLASSMATE
            }
            return saved
        }
        set(value) = prefs.edit().putString(KEY_CONVERSATION_MODE, value).apply()

    /** AI 回复后是否自动朗读 */
    var autoSpeak: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SPEAK, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SPEAK, value).apply()

    /** 云端引擎自动朗读是否整条念（默认只念引号里的示范句，省钱） */
    var cloudAutoSpeakFullReply: Boolean
        get() = prefs.getBoolean(KEY_CLOUD_AUTO_SPEAK_FULL, false)
        set(value) = prefs.edit().putBoolean(KEY_CLOUD_AUTO_SPEAK_FULL, value).apply()

    /** 界面语言：zh 中文 / en English（切换后重建 Activity 生效） */
    var uiLanguage: String
        get() = prefs.getString(KEY_UI_LANGUAGE, LANG_ZH)
            ?.takeIf { it == LANG_EN } ?: LANG_ZH
        set(value) = prefs.edit()
            .putString(KEY_UI_LANGUAGE, if (value == LANG_EN) LANG_EN else LANG_ZH)
            .apply()

    /** 已阅读并同意的版本标识；每次安装/更新版本变化时重新展示说明与免责声明 */
    var legalAcceptedVersion: String
        get() = prefs.getString(KEY_LEGAL_ACCEPTED_VERSION, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LEGAL_ACCEPTED_VERSION, value).apply()

    /** 纠错严格度：lenient / standard / strict */
    var correctionStrictness: String
        get() = prefs.getString(KEY_CORRECTION_STRICTNESS, STRICTNESS_STANDARD) ?: STRICTNESS_STANDARD
        set(value) = prefs.edit().putString(KEY_CORRECTION_STRICTNESS, value).apply()

    /** 难度级别：beginner / elementary / intermediate / advanced */
    var difficulty: String
        get() = prefs.getString(KEY_DIFFICULTY, Constants.DIFFICULTY_ELEMENTARY) ?: Constants.DIFFICULTY_ELEMENTARY
        set(value) = prefs.edit().putString(KEY_DIFFICULTY, value).apply()

    /** 讲解方式：纯目标语言 / 母语辅助，存的还是 language_mixed 那个布尔位，老用户无需迁移 */
    var explanationMode: ExplanationMode
        get() = ExplanationMode.of(prefs.getBoolean(KEY_LANGUAGE_MIXED, false))
        set(value) = prefs.edit()
            .putBoolean(KEY_LANGUAGE_MIXED, value == ExplanationMode.NATIVE_ASSISTED)
            .apply()

    /** 练习语言：en 练英语 / zh 练中文，决定提示词组和离线朗读路由 */
    var practiceLanguage: PracticeLanguage
        get() = PracticeLanguage.of(prefs.getString(KEY_PRACTICE_LANGUAGE, null))
        set(value) = prefs.edit().putString(KEY_PRACTICE_LANGUAGE, value.id).apply()

    /** 中文回复是否附拼音；与陪练角色无关，默认开启以保留老师模式的阅读辅助 */
    var chinesePinyin: Boolean
        get() = prefs.getBoolean(KEY_CHINESE_PINYIN, true)
        set(value) = prefs.edit().putBoolean(KEY_CHINESE_PINYIN, value).apply()

    /** 音色、languageHints、系统 Locale 都按这个开关选中文那一套，避免每处重复写比较 */
    val chinesePractice: Boolean get() = practiceLanguage == PracticeLanguage.ZH

    /** 外观模式：system=跟随系统 / light=浅色 / dark=深色（重启后恢复） */
    var themeMode: String
        get() = prefs.getString(KEY_THEME_MODE, THEME_SYSTEM)
            ?.takeIf { it in THEME_OPTIONS } ?: THEME_SYSTEM
        set(value) {
            val safe = if (value in THEME_OPTIONS) value else THEME_SYSTEM
            prefs.edit().putString(KEY_THEME_MODE, safe).apply()
            _themeMode.value = safe
        }

    /**
     * 累计今日云端朗读计费字符数（本地统计，跨天自动清零）。
     * 只统计真实合成成功的请求；缓存命中重听不计费也不累计
     */
    fun addCloudUsage(engine: String, characters: Int) {
        if (characters <= 0) return
        val today = java.time.LocalDate.now().toString()
        val newDay = prefs.getString(KEY_USAGE_DATE, "") != today
        val key = if (engine == Constants.TTS_ENGINE_MINIMAX) KEY_USAGE_MINIMAX else KEY_USAGE_COSYVOICE
        val base = if (newDay) 0 else prefs.getInt(key, 0)
        prefs.edit()
            .putString(KEY_USAGE_DATE, today)
            .putInt(KEY_USAGE_COSYVOICE, if (newDay) 0 else prefs.getInt(KEY_USAGE_COSYVOICE, 0))
            .putInt(KEY_USAGE_MINIMAX, if (newDay) 0 else prefs.getInt(KEY_USAGE_MINIMAX, 0))
            .putInt(key, base + characters)
            .apply()
    }

    /** 今日用量：first=CosyVoice 字符数，second=MiniMax 字符数（跨天读时自动视为 0） */
    fun todayCloudUsage(): Pair<Int, Int> {
        val today = java.time.LocalDate.now().toString()
        if (prefs.getString(KEY_USAGE_DATE, "") != today) return 0 to 0
        return prefs.getInt(KEY_USAGE_COSYVOICE, 0) to prefs.getInt(KEY_USAGE_MINIMAX, 0)
    }

    /**
     * 记录一次 DeepSeek 对话的 token 用量与费用（本地统计，跨天自动清零）。
     * 费用按调用当时的高峰/空闲价直接累加，避免一天里跨时段后统一重算失真；
     * 服务端没返回缓存命中字段时按全部未命中估算，宁可显示偏高也不漏算
     */
    fun addLlmUsage(
        promptTokens: Int,
        cacheHitTokens: Int,
        cacheMissTokens: Int,
        outputTokens: Int
    ) {
        if (promptTokens <= 0 && outputTokens <= 0) return
        var hit = cacheHitTokens.coerceAtLeast(0)
        var miss = cacheMissTokens.coerceAtLeast(0)
        val input = promptTokens.coerceAtLeast(0)
        if (hit + miss < input) miss += input - hit - miss

        val today = java.time.LocalDate.now().toString()
        val newDay = prefs.getString(KEY_LLM_USAGE_DATE, "") != today
        val hitBase = if (newDay) 0 else prefs.getInt(KEY_LLM_IN_HIT, 0)
        val missBase = if (newDay) 0 else prefs.getInt(KEY_LLM_IN_MISS, 0)
        val outBase = if (newDay) 0 else prefs.getInt(KEY_LLM_OUT, 0)
        val costBase = if (newDay) 0.0 else prefs.getFloat(KEY_LLM_COST, 0f).toDouble()
        val cost = DeepSeekPricing.costYuan(hit, miss, outputTokens, DeepSeekPricing.isPeakNow())

        prefs.edit()
            .putString(KEY_LLM_USAGE_DATE, today)
            .putInt(KEY_LLM_IN_HIT, hitBase + hit)
            .putInt(KEY_LLM_IN_MISS, missBase + miss)
            .putInt(KEY_LLM_OUT, outBase + outputTokens.coerceAtLeast(0))
            .putFloat(KEY_LLM_COST, (costBase + cost).toFloat())
            .apply()
    }

    /** 今日 DeepSeek 用量（跨天读时自动视为 0） */
    fun todayLlmUsage(): LlmDailyUsage {
        val today = java.time.LocalDate.now().toString()
        if (prefs.getString(KEY_LLM_USAGE_DATE, "") != today) return LlmDailyUsage()
        return LlmDailyUsage(
            inputHitTokens = prefs.getInt(KEY_LLM_IN_HIT, 0),
            inputMissTokens = prefs.getInt(KEY_LLM_IN_MISS, 0),
            outputTokens = prefs.getInt(KEY_LLM_OUT, 0),
            costYuan = prefs.getFloat(KEY_LLM_COST, 0f).toDouble()
        )
    }
}

/** 今日 DeepSeek 用量快照；费用已按每次调用当时的高峰/空闲价累加 */
data class LlmDailyUsage(
    val inputHitTokens: Int = 0,
    val inputMissTokens: Int = 0,
    val outputTokens: Int = 0,
    val costYuan: Double = 0.0
) {
    val inputTokens: Int get() = inputHitTokens + inputMissTokens
    val isEmpty: Boolean get() = inputTokens == 0 && outputTokens == 0
}
