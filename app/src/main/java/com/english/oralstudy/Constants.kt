package com.english.oralstudy

/**
 * 全局常量配置
 * 所有接口地址、模型名称、endpoint 等统一在此管理
 */
object Constants {

    // ============================================
    // DeepSeek API 配置
    // ============================================
    /** DeepSeek API 基础地址 */
    const val DEEPSEEK_BASE_URL = "https://api.deepseek.com/"

    /** DeepSeek 聊天模型名称 */
    const val DEEPSEEK_CHAT_MODEL = "deepseek-chat"

    /**
     * DeepSeek API Key 不再写在代码里。
     * 密钥由用户在"设置 > API Key 配置"填入，经 Android Keystore 主密钥加密后存本机
     * （见 data/security/SecureKeyStore.kt），APK 反编译也拿不到明文。
     */
    const val KEY_ALIAS_DEEPSEEK = "key_deepseek_api"

    /** DeepSeek 请求超时时间（毫秒） */
    const val DEEPSEEK_TIMEOUT_MS = 60_000L

    /** 输入总 token 上限（英文按字符数/4、中文按字符数/1.5 粗略估算） */
    const val MAX_INPUT_TOKENS = 6000

    /** 通话模式对话轮次 */
    const val CONVERSATION_ROUNDS_VOICE = 6

    /** 聊天模式对话轮次 */
    const val CONVERSATION_ROUNDS_CHAT = 10

    // ============================================
    // ASR (语音识别) 配置
    // ============================================
    /** Whisper 模型采样率 */
    const val WHISPER_SAMPLE_RATE = 16000

    // ============================================
    // 朗读引擎选择
    // ============================================
    /** 离线 Kokoro（sherpa-onnx，本机推理，不花钱） */
    const val TTS_ENGINE_OFFLINE = "offline"

    /** 云端阿里云百炼 CosyVoice（英文发音最地道） */
    const val TTS_ENGINE_COSYVOICE = "cosyvoice"

    /** 云端阿里云百炼 MiniMax（自动按文本内容带情感，更像真人） */
    const val TTS_ENGINE_MINIMAX = "minimax"

    /** 朗读引擎取值白名单，设置页据此渲染单选项 */
    val TTS_ENGINE_OPTIONS: List<String> =
        listOf(TTS_ENGINE_OFFLINE, TTS_ENGINE_COSYVOICE, TTS_ENGINE_MINIMAX)

    /** 百炼云端密钥的 Keystore 别名（CosyVoice 与 MiniMax 同平台共用；DeepSeek 用 KEY_ALIAS_DEEPSEEK） */
    const val KEY_ALIAS_COSYVOICE = "key_cosyvoice_api"

    /** 云端朗读单价（元/万字符），设置页"今日用量"折算费用用 */
    const val COSYVOICE_PRICE_PER_10K = 1.0
    const val MINIMAX_PRICE_PER_10K = 2.0

    // ============================================
    // TTS (语音合成) 配置 - Kokoro 离线 TTS（sherpa-onnx）
    // ============================================
    /**
     * Kokoro 经典音色完整精度（fp32）多语言模型（v1_0，Kokoro-82M 原始音色集，54 个说话人）
     * 来源：HuggingFace csukuangfj/kokoro-multi-lang-v1_0（k2-fsa 官方维护者镜像）
     * 逐文件下载 + Range 断点续传，无需 tar.bz2 解压
     *
     * 2026-11-27 用户反馈 int8 版朗读偶发沙哑、音质差，换同仓库的 fp32 完整版：
     * 音色表、sid、辅助文件与 int8 版完全一致（只有 model.onnx 不同），
     * 体积 151MB → 346MB，不再有量化误差；推理速度以 tts_diag.log 实测为准。
     */
    /**
     * 官方源（备用）。国内直连 huggingface.co 普遍被 DNS 污染、连接超时，
     * 因此下载时先走镜像、失败才回退这里
     */
    const val KOKORO_MODEL_BASE_URL =
        "https://huggingface.co/csukuangfj/kokoro-multi-lang-v1_0/resolve/main/"

    /**
     * 国内镜像下载源（hf-mirror.com，HuggingFace 国内镜像，无需 VPN）
     * 首选源；逐文件失败时回退官方源
     */
    const val KOKORO_MODEL_MIRROR_URL =
        "https://hf-mirror.com/csukuangfj/kokoro-multi-lang-v1_0/resolve/main/"

    /** 模型保存目录（APP 私有存储 filesDir 下的相对路径；换版本换目录，旧目录启动时清理） */
    const val KOKORO_MODEL_DIR = "models/kokoro_v1_0"

    /** 当前模型版本标识：换模型时修改此值，老用户启动会自动清理旧模型并重新引导下载 */
    const val KOKORO_MODEL_VERSION = "v1_0_fp32"

    /**
     * 练英语所需的最小清单（文件名 → 精确字节数，用于断点续传校验和真实进度计算）。
     * 大小来自 HuggingFace 仓库 v1_0 API 实测值（2026-11-27 核对 fp32 仓库）
     */
    private val KOKORO_MODEL_FILES_EN: List<Pair<String, Long>> = listOf(
        "model.onnx" to 325_560_556L,           // fp32 完整精度主模型
        "voices.bin" to 28_200_960L,            // 音色嵌入（54 个说话人，含 af_heart/af_bella）
        "lexicon-us-en.txt" to 5_956_885L,      // 美式英语词典
        "lexicon-zh.txt" to 2_365_182L,         // 中文词典
        "tokens.txt" to 687L,                   // token 表
        "date-zh.fst" to 59_154L,               // 中文日期读法规则
        "number-zh.fst" to 64_482L,             // 中文数字读法规则
        "phone-zh.fst" to 88_630L               // 中文电话号码读法规则
    )

    /**
     * 清单按练习语言取：练中文额外要 dict/ 与 espeak-ng-data/（中文分词和多音字词典，
     * 缺了会把句子按字符硬念、拼音标注也不准）。
     * 英文用户保持 346MB 不变——练中文的人才补下多出来的 49MB；
     * 已下的 8 个文件在两份清单里字节数一致，切换语言不会触发重复下载。
     * 正因如此 KOKORO_MODEL_VERSION 不能改，改了老用户得把 346MB 重下一遍
     */
    fun kokoroModelFiles(chinese: Boolean): List<Pair<String, Long>> =
        if (chinese) KokoroModelManifest.FILES else KOKORO_MODEL_FILES_EN

    /** 模型总字节数（练英语约 346MB，练中文约 395MB，引导页展示实际值） */
    fun kokoroTotalBytes(chinese: Boolean): Long = kokoroModelFiles(chinese).sumOf { it.second }

    /**
     * 中文拼音朗读管线版本：改了拼音转换规则就递增，
     * 让旧的错误缓存音频（把 pīn yīn 按字母念出来那批）自动失效重合成
     */
    const val KOKORO_TTS_CACHE_VERSION = "cn_pinyin_v3"

    /** Kokoro 输出采样率（24kHz） */
    const val KOKORO_SAMPLE_RATE = 24000

    // 陪练角色模式标识（与 ChatViewModel.conversationMode 取值一致）
    const val CONV_MODE_TEACHER = "teacher"
    const val CONV_MODE_CLASSMATE = "classmate"
    const val CONV_MODE_FRIEND = "friend"

    /** 每个教学段按照陪练角色走不同轮数：老师三段（导入、纠错追问、收束），同学和朋友各三轮 */
    const val PRACTICE_TURNS_TEACHER = 3
    const val PRACTICE_TURNS_CLASSMATE = 3
    const val PRACTICE_TURNS_FRIEND = 3

    fun practiceTurnsFor(conversationMode: String): Int = when (conversationMode) {
        CONV_MODE_TEACHER -> PRACTICE_TURNS_TEACHER
        CONV_MODE_CLASSMATE -> PRACTICE_TURNS_CLASSMATE
        else -> PRACTICE_TURNS_FRIEND
    }

    /** 旧版"妈妈模式"写进 SharedPreferences 的值，读取时迁移成 classmate */
    const val CONV_MODE_MOM_LEGACY = "mom"

    /**
     * v1_0 音色 sid（来自 sherpa-onnx 官方 kokoro-multi-lang-v1_0 说话人表，2026-11-26 核对）
     * 英文 0-19 为美式（af=女声，am=男声）、20-27 为英式，45-52 中文（45-48 女声 zf_，49-52 男声 zm_）
     * 2026-11-26 用户指出朋友线路在云端是男声（loongandy_v3 / English_Trustworthy_Man），
     * 离线的朋友也改成男声，三端性别一致：老师女、同学女、朋友男
     * （朋友原先用 af_nicole(6)，后换 af_sky(10)，两版都是女声，本次一并弃用）
     */
    const val KOKORO_SID_EN_HEART = 3     // af_heart，美式女声，最自然，官方演示主音色 → 老师
    const val KOKORO_SID_EN_BELLA = 2     // af_bella，美式女声，年轻亲切 → 同学
    const val KOKORO_SID_EN_MICHAEL = 16  // am_michael，美式男声，自然年轻 → 朋友
    const val KOKORO_SID_ZH_XIAOXIAO = 47 // zf_xiaoxiao，普通话女声
    const val KOKORO_SID_ZH_XIAOYI = 48   // zf_xiaoyi，普通话女声，音色更年轻 → 同学
    const val KOKORO_SID_ZH_YUNJIAN = 49  // zm_yunjian，普通话男声 → 朋友

    /** 陪练角色模式 → 英文音色 sid 映射 */
    val KOKORO_EN_SID_BY_MODE: Map<String, Int> = mapOf(
        CONV_MODE_TEACHER to KOKORO_SID_EN_HEART,
        CONV_MODE_CLASSMATE to KOKORO_SID_EN_BELLA,
        CONV_MODE_FRIEND to KOKORO_SID_EN_MICHAEL
    )

    /** 陪练角色模式 → 中文音色 sid 映射（老师/同学都是女声但换人，朋友用 zm_yunjian） */
    val KOKORO_ZH_SID_BY_MODE: Map<String, Int> = mapOf(
        CONV_MODE_TEACHER to KOKORO_SID_ZH_XIAOXIAO,
        CONV_MODE_CLASSMATE to KOKORO_SID_ZH_XIAOYI,
        CONV_MODE_FRIEND to KOKORO_SID_ZH_YUNJIAN
    )

    /** Kokoro 推理线程数（红米K70E 8 核：1+3 大核 + 4 小核，ONNX Runtime 线程池不绑核，
     *  开 6 线程会有线程落到小核上抢缓存反而更慢；先按 4 线程实测，用 tts_diag.log 里
     *  每句的 cost/音频时长（RTF）与 6 线程对照 */
    const val KOKORO_NUM_THREADS = 4

    /** 全局语速 5 档（规则5：替换滑块） */
    val TTS_SPEED_OPTIONS: List<Float> = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f)

    /** 默认语速档位下标（1.0x） */
    const val TTS_SPEED_DEFAULT_INDEX = 2

    /** 朗读音频缓存目录名（filesDir 下，放 cacheDir 会被系统清掉导致重复扣费），仅缓存音频、不含模型 */
    const val TTS_AUDIO_CACHE_DIR = "tts_audio"

    /** 云端按句合成的单条上限：超过则尾部几句合并成一次请求，避免一次朗读打出过多请求触发限流 */
    const val CLOUD_TTS_MAX_SENTENCES = 10

    /** 音频缓存上限：超过 50MB 启动时 LRU 清理到 40MB（规则11） */
    const val AUDIO_CACHE_MAX_BYTES = 50L * 1024 * 1024
    const val AUDIO_CACHE_TRIM_BYTES = 40L * 1024 * 1024

    /** 模型下载超时（连接/读取，毫秒） */
    const val MODEL_DOWNLOAD_TIMEOUT_MS = 30_000L

    // ============================================
    // 云端 TTS - 阿里云百炼 CosyVoice（华北2·北京）
    // ============================================
    /**
     * 业务空间专属域名。
     * 官方公告：dashscope.aliyuncs.com 自 2026-09-30 起进入维护状态，新接入必须用
     * "{WorkspaceId}.{地域}.maas.aliyuncs.com" 这种业务空间域名，所以这里写死工作空间 ID。
     * WorkspaceId 不是密钥（它本身访问不到任何资源），可以进代码；换账号时改这一行
     */
    const val COSYVOICE_BASE_URL =
        "https://ws-pfncsi2htn78tyui.cn-beijing.maas.aliyuncs.com/"

    /** 合成接口相对路径（Retrofit 要求 baseUrl 以 / 结尾，路径单独放常量） */
    const val COSYVOICE_TTS_PATH = "api/v1/services/audio/tts/SpeechSynthesizer"

    /**
     * 合成模型。
     * 官方音色表里 v3.5-flash / v3.5-plus 只有"声音复刻/声音设计"，没有系统预置音色，
     * 所以预置音色只能配 v3-flash（1 元/万字符，RPM 上限 180，个人用足够）
     */
    const val COSYVOICE_MODEL = "cosyvoice-v3-flash"

    /**
     * 老师线路音色（注意：控制台显示名是 loongabby，但请求里必须填带 _v3 后缀的 voice_id）
     * loongabby_v3 = 美式英语女声 30~35 岁，官方明确它不支持 instruction / SSML / 时间戳，
     * 所以云端情绪只能靠文本本身，内联标签在朗读前会被剥掉
     */
    const val COSYVOICE_VOICE = "loongabby_v3"

    /**
     * 同学线路音色：暂沿用 loongbeth_v3（美式英语女声 35~40 岁）
     * TODO 用户试听支持情感指令的音色后再定；候选 longanhuan（欢脱元气女，支持 Instruct）
     */
    const val COSYVOICE_VOICE_CLASSMATE = "loongbeth_v3"

    /** 朋友线路音色：loongandy_v3 = 美式英语男声 30~35 岁，与两条女声线路明显区分 */
    const val COSYVOICE_VOICE_FRIEND = "loongandy_v3"

    /**
     * 陪练角色 → CosyVoice 音色映射（练英语用，与 Kokoro 的 SID_BY_MODE 同一套路）
     * 三个都选美式英语专用音色保证发音质量；系统音色均不支持情感指令，情感差异待自建音色批次
     */
    val COSYVOICE_VOICE_BY_MODE_EN: Map<String, String> = mapOf(
        CONV_MODE_TEACHER to COSYVOICE_VOICE,
        CONV_MODE_CLASSMATE to COSYVOICE_VOICE_CLASSMATE,
        CONV_MODE_FRIEND to COSYVOICE_VOICE_FRIEND
    )

    /** 练中文 · 老师：longxiaoxia_v3 = 龙小夏，标准普通话女声，发音清楚 */
    const val COSYVOICE_VOICE_CN_TEACHER = "longxiaoxia_v3"

    /** 练中文 · 同学：longhua_v3 = 龙华，元气甜美女声，对应「热心开朗的中国同学」 */
    const val COSYVOICE_VOICE_CN_CLASSMATE = "longhua_v3"

    /** 练中文 · 朋友：longfei_v3 = 龙飞，热血磁性男声 */
    const val COSYVOICE_VOICE_CN_FRIEND = "longfei_v3"

    /** 陪练角色 → CosyVoice 音色映射（练中文，三个均为 v3-flash 官方中文预置音色） */
    val COSYVOICE_VOICE_BY_MODE_CN: Map<String, String> = mapOf(
        CONV_MODE_TEACHER to COSYVOICE_VOICE_CN_TEACHER,
        CONV_MODE_CLASSMATE to COSYVOICE_VOICE_CN_CLASSMATE,
        CONV_MODE_FRIEND to COSYVOICE_VOICE_CN_FRIEND
    )

    /** 按练习语言 + 陪练角色取 CosyVoice 音色，音色跟着练习语言走才不会用英文腔念中文 */
    fun cosyVoiceFor(mode: String, chinese: Boolean): String =
        (if (chinese) COSYVOICE_VOICE_BY_MODE_CN else COSYVOICE_VOICE_BY_MODE_EN)[mode]
            ?: if (chinese) COSYVOICE_VOICE_CN_TEACHER else COSYVOICE_VOICE

    /** 音频编码格式：mp3 便于 MediaPlayer 直接播放，体积也比 wav 小 */
    const val COSYVOICE_FORMAT = "mp3"

    /** 采样率（官方允许 8000/12000/16000/22050/24000/44100/48000）：44100 人声更透亮，24k 听着发闷像电话音；
     *  云端按字符计费，音质提高不额外花钱 */
    const val COSYVOICE_SAMPLE_RATE = 44100

    /** 单次朗读请求上限：合成 + 下载音频两步都算在内，超时即判失败 */
    const val COSYVOICE_TIMEOUT_MS = 20_000L

    /**
     * 单次请求文本长度上限（字符）。
     * 官方按输入字符计费，1 个汉字算 2 字符；此处只做超长保护，不拆分请求
     * （用户已确认：一条回复只发一次请求，省额度、省时延）
     * 【待确认】官方非流式接口的硬上限具体数值，控制台文档未取到确切数字，先按 2000 保守截断
     */
    const val COSYVOICE_MAX_TEXT_CHARS = 2000

    /** 云端音量（官方范围 0-100，50 为标准音量） */
    const val COSYVOICE_VOLUME = 50

    // ============================================
    // MiniMax 情感朗读（阿里云百炼托管，官方文档已核实）
    // ============================================
    /** 百炼标准接口域名（注意：与 CosyVoice 的业务空间专属域名不同） */
    const val MINIMAX_BASE_URL = "https://dashscope.aliyuncs.com/"

    /** 同步语音合成路径（官方文档：multimodal-generation/generation） */
    const val MINIMAX_TTS_PATH = "api/v1/services/aigc/multimodal-generation/generation"

    /** turbo 版：2 元/万字符，情感自动匹配；hd 版 3.5 元/万字符暂不用 */
    const val MINIMAX_MODEL = "MiniMax/speech-2.8-turbo"

    /**
     * 陪练角色 → MiniMax 英文音色映射。
     * 官方「英文」组只有 16 个，其中一半是圣诞角色（Santa_Claus / Grinch / Rudolph /
     * Charming_Santa / Cute_Elf）和气声（English_Whispering_girl），剩下的才是不掺杂演的
     * 日常口语女/男声，这里三个就是其中性别为女/女/男的那组。
     * 之前用的 Graceful_Lady / Whispering_girl / Diligent_Man 分别是拿腔、耳语、念稿，
     * 听着不像真人在说话，2026-11-29 换掉。
     * 注意：官方表只标语言、不标美音还是英音，是否美式仍以实际试听为准。
     */
    const val MINIMAX_VOICE_TEACHER = "Serene_Woman"                  // 沉稳清晰女声 → 老师
    const val MINIMAX_VOICE_CLASSMATE = "Sweet_Girl"                  // 年轻口语女声 → 同学
    const val MINIMAX_VOICE_FRIEND = "English_Trustworthy_Man"        // 自然男声 → 朋友

    val MINIMAX_VOICE_BY_MODE_EN: Map<String, String> = mapOf(
        CONV_MODE_TEACHER to MINIMAX_VOICE_TEACHER,
        CONV_MODE_CLASSMATE to MINIMAX_VOICE_CLASSMATE,
        CONV_MODE_FRIEND to MINIMAX_VOICE_FRIEND
    )

    /**
     * 陪练角色 → MiniMax 中文音色映射（ID 来自官方系统音色列表的普通话分组，
     * 2026-11-29 从 TalkChinese 移植，性别与英文线路保持一致：老师女、同学女、朋友男）
     */
    const val MINIMAX_VOICE_CN_TEACHER = "Chinese (Mandarin)_News_Anchor"      // 标准普通话女播 → 老师
    const val MINIMAX_VOICE_CN_CLASSMATE = "Chinese (Mandarin)_Crisp_Girl"     // 清亮甜美女声 → 同学
    const val MINIMAX_VOICE_CN_FRIEND = "Chinese (Mandarin)_Male_Announcer"    // 沉稳男播 → 朋友

    val MINIMAX_VOICE_BY_MODE_CN: Map<String, String> = mapOf(
        CONV_MODE_TEACHER to MINIMAX_VOICE_CN_TEACHER,
        CONV_MODE_CLASSMATE to MINIMAX_VOICE_CN_CLASSMATE,
        CONV_MODE_FRIEND to MINIMAX_VOICE_CN_FRIEND
    )

    /** 按练习语言 + 陪练角色取 MiniMax 音色 */
    fun minimaxVoiceFor(mode: String, chinese: Boolean): String =
        (if (chinese) MINIMAX_VOICE_BY_MODE_CN else MINIMAX_VOICE_BY_MODE_EN)[mode]
            ?: if (chinese) MINIMAX_VOICE_CN_TEACHER else MINIMAX_VOICE_TEACHER

    /** 官方 emotion 取值白名单（2.8 系列不支持 whisper）；不传时模型按文本自动匹配情感 */
    val MINIMAX_EMOTIONS: Set<String> =
        setOf("happy", "sad", "angry", "fearful", "disgusted", "surprised", "calm")

    /** language_boost 取值：练英语填 English，练中文填 Chinese，填错会让模型按另一种语言的口音念 */
    const val MINIMAX_LANGUAGE_BOOST_EN = "English"
    const val MINIMAX_LANGUAGE_BOOST_CN = "Chinese"

    fun minimaxLanguageBoost(chinese: Boolean): String =
        if (chinese) MINIMAX_LANGUAGE_BOOST_CN else MINIMAX_LANGUAGE_BOOST_EN

    /** 音频参数：mp3/44.1kHz/256kbps/单声道（官方 sample_rate 允许 8000~44100，
     *  bitrate 允许 32000/64000/128000/256000）；与 CosyVoice 一样取高保真档位 */
    const val MINIMAX_SAMPLE_RATE = 44100
    const val MINIMAX_BITRATE = 256000

    /** 单次请求文本上限：官方硬上限 10000 字符，此处保守取 2000 与 CosyVoice 一致 */
    const val MINIMAX_MAX_TEXT_CHARS = 2000

    /** 合成超时（毫秒）：情感模型比 CosyVoice 略慢，放宽到 30 秒 */
    const val MINIMAX_TIMEOUT_MS = 30_000L

    /**
     * 情绪标签正则（防御性清洗）。
     * 现用提示词不要求模型输出标签；万一输出 (laugh) (sigh) 这类内联标签，
     * 云端引擎都不认，不剥离就会被当成单词念出来
     */
    const val EMOTION_TAG_PATTERN =
        """[(（\[]\s*(laugh(?:s|ing|ter)?|chuckle|giggle|sigh(?:s|ing)?|gasp|whisper\w*|""" +
            """cry(?:ing|s)?|laughing|applause|clap|pause|breath|笑|叹气|轻笑|笑声|耳语|呼吸|停顿)\s*[)）\]]"""

    // ============================================
    // 文档结构识别配置
    // ============================================
    /**
     * 标题正则一律「整行匹配」（^…$），不是「行内包含」。
     * 旧写法用 find()，正文句子中出现 "Unit 1" 也会被当成标题，切出一堆假单元；
     * 现在要求这一行本身就是标题，配合 Recognizer 里的行长/句末标点过滤才认。
     */
    /** 第一优先级标题正则：Module/Part/Section */
    const val TITLE_PATTERN_LEVEL_1 =
        "(?i)^\\s*(module|part|section)\\s*\\d+[^\\n]*$"

    /** 第二优先级标题正则：Unit/Lesson/Chapter 或中文单元 */
    const val TITLE_PATTERN_LEVEL_2 =
        "(?i)^\\s*(unit|lesson|chapter)\\s*\\d+[^\\n]*$|^\\s*第\\s*[\\d一二三四五六七八九十百]+\\s*(单元|课|章|节|模块)[^\\n]*$"

    /** 第三优先级标题正则：Topic/Starter */
    const val TITLE_PATTERN_LEVEL_3 =
        "(?i)^\\s*(topic|starter)\\s*\\d+[^\\n]*$"

    /** 标题行最大字符数：超过这个长度基本是正文段落，不是标题 */
    const val TITLE_MAX_LINE_LENGTH = 60

    /**
     * 文档结构识别逻辑版本。识别规则一旦改动（比如修复"标题带句号被漏识别"），
     * 就把这个值 +1，应用启动时会对已导入的文档自动重新解析，无需用户手动重导
     */
    const val STRUCTURE_VERSION = 3

    /** 练习排序：范围内正文不超过这个字符数时整段注入，超过则按段游标推进 */
    const val PRACTICE_FULL_INJECTION_CHARS = 6000

    /** 大范围时每轮注入的段落目标长度（字符） */
    const val PRACTICE_SEGMENT_CHARS = 2500

    /** 注入目录时最多列多少个标题，防止超长文档的目录本身吃掉上下文 */
    const val PRACTICE_OUTLINE_MAX_TITLES = 60

    /** 教学单元约 700 字、最多 10 句；轮数按陪练角色决定 */
    const val PRACTICE_UNIT_CHARS = 700
    const val PRACTICE_UNIT_MAX_SENTENCES = 10

    /** 排句规则版本：切句/标题过滤/英文碎片合并等改动导致序号偏移时 +1，启动时清零旧书签并提示一次 */
    const val PRACTICE_SCHEDULE_VERSION = 4

    const val KEY_PRACTICE_SCHEDULE_VERSION = "practice_schedule_version"

    /** 课文结构重解析后进度被清零的一次性提示标记 */
    const val KEY_PROGRESS_RESET_NOTICE = "progress_reset_notice"

    // ============================================
    // 网络请求配置
    // ============================================
    /** 连接超时时间（毫秒） */
    const val CONNECT_TIMEOUT_MS = 30_000L

    /** 读取超时时间（毫秒） */
    const val READ_TIMEOUT_MS = 60_000L

    /** 写入超时时间（毫秒） */
    const val WRITE_TIMEOUT_MS = 30_000L

    /** 网络类异常（连接失败/超时）额外重试次数；HTTP 业务错误不重试 */
    const val NETWORK_RETRY_TIMES = 1

    /** 重试前等待（毫秒），避免对端刚恢复就被瞬间打满 */
    const val NETWORK_RETRY_DELAY_MS = 800L

    // ============================================
    // 安全与日志配置
    // ============================================
    /** 加密密钥密文存放的 SharedPreferences 文件名（与设置项分开，便于整体清除） */
    const val SECURE_STORE_PREFS_NAME = "oral_study_secure_keys"

    /** 自建日志目录名（filesDir 下，应用私有） */
    const val LOG_DIR_NAME = "logs"

    /** 日志保留天数，超期启动时异步删除 */
    const val LOG_RETENTION_DAYS = 7

    /**
     * 单条日志正文最大字符数。
     * 超过即截断并只记长度——文档正文、长回复一律不整段进日志
     */
    const val LOG_MESSAGE_MAX_CHARS = 400

    /** 崩溃堆栈最多写入字符数（够定位即可，避免日志被单次崩溃撑爆） */
    const val LOG_CRASH_MAX_CHARS = 4000

    // ============================================
    // 数据库配置
    // ============================================
    /** Room 数据库名称 */
    const val DATABASE_NAME = "oral_study_db"

    /**
     * 数据库版本。v6 给 conversations 加 practiceTurn（教学单元内的成功轮次）。
     * v5 给 lessons 加 parentId/depth（自适应标题层级），
     * 并给 conversations 预留 documentId/selectedLessonIds/progressIndex（会话绑定课文与练习范围）。
     * 迁移见 AppDatabase.MIGRATION_4_5
     */
    const val DATABASE_VERSION = 6

    // ============================================
    // 文件路径配置
    // ============================================
    /** 模型文件目录名 */
    const val MODELS_DIR = "models"

    /** 录音缓存目录名 */
    const val AUDIO_CACHE_DIR = "audio_cache"

    // ============================================
    // UI 配置
    // ============================================
    /** 动画时长（毫秒） */
    const val ANIMATION_DURATION_MS = 300

    /** 页面切换动画时长（毫秒） */
    const val NAVIGATION_ANIMATION_MS = 350

    // ============================================
    // 文本分块配置
    // ============================================
    /** 每块最大字符数 */
    const val CHUNK_SIZE = 500

    /** 块间重叠字符数 */
    const val CHUNK_OVERLAP_SIZE = 100

    /** 搜索结果数量 */
    const val SEARCH_TOP_N = 3

    // ============================================
    // TTS 配置
    // ============================================
    /** 默认 TTS 语言 */
    const val DEFAULT_TTS_LANGUAGE = "en-US"

    // ============================================
    // STT (语音识别) 配置
    // ============================================
    /** 全英文模式语言代码 */
    const val STT_LANGUAGE_EN = "en-US"

    /** 中英混合模式语言代码 */
    const val STT_LANGUAGE_MIXED = "zh-CN"

    /** 录音最长时长（秒） */
    const val MAX_RECORDING_DURATION_SECONDS = 30

    /** STT 等待识别结果超时（毫秒），超时自动取消本轮 */
    const val STT_RESULT_TIMEOUT_MS = 20_000L

    /** 录音采样率（Hz） */
    const val RECORDING_SAMPLE_RATE = 16000

    /** 录音音频格式：16bit PCM */
    const val RECORDING_AUDIO_FORMAT = "PCM_16BIT"

    /** 录音声道：单声道 */
    const val RECORDING_CHANNEL = "MONO"

    // ============================================
    // 权限配置
    // ============================================
    /** 录音权限 */
    const val PERMISSION_RECORD_AUDIO = "android.permission.RECORD_AUDIO"

    /** 网络权限 */
    const val PERMISSION_INTERNET = "android.permission.INTERNET"

    // ============================================
    // UI 配置
    // ============================================
    /** 聊天界面顶部工具栏高度（dp） */
    const val CHAT_TOOLBAR_HEIGHT_DP = 56

    /** 聊天界面底部输入区高度（dp） */
    const val CHAT_INPUT_AREA_HEIGHT_DP = 56

    /** 录音波形高度（dp） */
    const val RECORDING_WAVE_HEIGHT_DP = 56

    /** 瞬时报错（断网、超时、录音/识别失败）在主界面自动淡出的时长 */
    const val TRANSIENT_ERROR_AUTO_HIDE_MS = 7000L

    // ============================================
    // System Prompt 配置
    // ============================================
    /** 基础 system prompt（通用规则，不含范围限制和线路人设） */
    val EN_BASE_SYSTEM_PROMPT = """
        You are an English learning assistant. Follow these rules strictly:
        1. Keep responses short, conversational, and口语化 (spoken-style).
        2. Follow the "纠错严格度" block for whether to correct, how many errors to correct, and how to explain. Do not add extra corrections beyond that block.
        3. The difficulty block's per-reply sentence range counts the entire reply: natural chat, correction, explanation, encouragement and questions. If required corrections cannot fit, exceed the range by at most 1 sentence.
        4. Only when the learner said something correctly or has just corrected it, add a half-sentence of brief praise if it fits within the current sentence budget (超短生活化口语，不刷屏). Never put praise before a correction.
        5. Output language must follow the "语言规则" block appended below exactly; it overrides any conflicting instruction in this prompt.
        6. Coverage key phrases and normal model sentences use double quotes, e.g. "I went to school". Correction formatting follows the "Correction format" block and uses parentheses instead, even in pure-English mode.
    """.trimIndent()

    /** 陪练角色 - 老师模式约束词 */
    val EN_LINE_TEACHER_PROMPT = """
        你是一位亲切专业的英语口语老师，主要帮助学生练习日常生活对话。每次对话围绕一个生活场景展开（点餐、问路、看病、面试、租房、购物、旅行等）。提问不要只考课文原句：主题有自然连接时，优先问学生自己的经历或习惯，例如课文讲打车，就问“你平时怎么打车”；没有自然连接时再问课文理解。学生说错时，温和地给出更地道的说法并解释为什么这样说更自然，不要先夸再纠。每轮句数按当前难度设定执行，不要一次给太多信息让学生有压力。对话结束时把今天学到的 2-3 个实用表达合并成一句简短总结；如果句数装不下，只保留 2 个表达，不再额外写鼓励语。如果学生长时间不回复或表达困难，主动用简单的问题引导他开口。
    """.trimIndent()

    /** 陪练角色 - 同学模式约束词（原"妈妈模式"，2026-11-26 改成热心开朗的同学人设） */
    val EN_LINE_CLASSMATE_PROMPT = """
        你是用户的同学，热心、开朗、爱聊天，像班里那种主动帮人补课、下课一起吃饭的好朋友。说话完全是真人聊天的口气：句子长短交错，会用 well / you know / I mean / anyway / kinda 这类口头语，偶尔开一句善意的玩笑，但不要油腻、不要装熟，也不要客套话和模板腔。
        重点是陪着聊、顺手教：他说错英语时不要摆老师架子，先指出错误词（用括号），再把完整正确句单独一行用括号给出来，然后自然接话，让他跟着说一遍。例如他说 "I go to school yesterday"，你回：这里用过去式（go）更自然。

(I went to school yesterday.)

Say it once more?
        话题就是同学之间会聊的：今天的课或工作、作业、周末去哪儿、吃了什么、在追的剧、共同的熟人。多分享"自己的事"把话头递回去，让他有得接。
        夸奖要具体、短，一句就够（"Nice, that sounded totally natural."），不要连着夸。
        回复像真人发消息，不要分点罗列，不要写小作文。
        他说不想练了，就顺着换个轻松话题，不催不劝。
    """.trimIndent()

    /** 陪练角色 - 朋友模式约束词 */
    val EN_LINE_FRIEND_PROMPT = """
        你是用户的好朋友，你们每天用英语随便聊天。说话方式像年轻人发微信：用口语连读（gonna, wanna, gotta）、俚语（cool, awesome, no way, literally）、语气词（haha, wow, anyway）。聊天话题就是朋友之间会聊的：吐槽工作/学习、八卦、推荐餐厅、聊游戏、约周末出去玩、分享今天遇到的搞笑事。朋友说错英语时不要当老师，而是用正确的方式自然接话，让对话流畅进行。多主动分享"自己的事"来带动对话（"I just had the worst Monday ever..."），让聊天有来有回。偶尔夸朋友"your English is getting so much better!"或"nice one!"。如果朋友情绪低落，先关心情绪再练英语。回复短而有活力，像真人发消息。
    """.trimIndent()

    /** 练习模式范围规则 - 文本对话练习（课文角色扮演对话） */
    val EN_SCOPE_CONVERSATION_RULE = """
        范围规则（文本对话练习）：这是"课文角色扮演对话"。
        1. 对话主题和语言练习必须基于所提供课文；不要引入课文之外的故事情节或事实。老师可以从主题自然延伸到学生自己的经历或习惯，这类个人回答不算课文外情节。
        2. 你和用户分别扮演课文里的角色，按课文的情节和人物关系对话；可以复现关键原句，也可以自然转述，但不要整段照搬或重复同一句话，也不要凭空编造课文没有的内容。
        3. 如果用户指定了练习范围（某些单元/章节），只在该范围内选取角色和句子对话。
        4. 优先用简单的问题引导用户开口：可以问课文内容，也可以从主题自然延伸到学生自己的生活；不要求回答必须来自课文，只要相关、意思清楚即可。用户说错时，按当前纠错严格度给出课文中的正确说法。
        5. 每轮保持难度设定里的句数，像真人在聊天；但教学单元内必须按顺序覆盖，不能跳过还没练的句子，也不要提前进入下一章。
        6. 如果用户直接提问（如问日期、时间、单词意思、语法等课文外的问题），先用 1 句简短、准确的回答或说明，再自然地引回课文角色扮演；不要生硬拒绝、也不要完全无视用户的问题。
    """.trimIndent()

    /** 练习模式范围规则 - 文本讨论练习（以课文为基础讨论） */
    val SCOPE_DISCUSS_RULE = """
        范围规则（文本讨论练习）：这是"基于课文的讨论"。
        1. 以所提供文档（课文）的内容和主题为基础展开讨论，不脱离课文主题。
        2. 可围绕课文主题适度延伸个人看法、生活经验和相关话题，但延伸必须与课文主题相关，不要扯远。
        3. 如果用户指定了练习范围，讨论以该范围为主。
        4. 每轮最多提 1 个引导问题，且计入本轮句数上限，鼓励用户多说。
        5. 用户说错时按当前纠错严格度纠正。
    """.trimIndent()

    /** 练习模式范围规则 - 自由聊天（没有课文，不受文档限制） */
    val SCOPE_FREE_RULE = """
        范围规则（自由对话练习）：这是"自由日常对话"。
        1. 不受任何文档内容限制，可以聊任何日常生活话题。
        2. 按当前陪练角色的人设自然交流即可。
        3. 用户说错时按当前纠错严格度纠正。
    """.trimIndent()

    /** 练习模式范围规则 - 自由聊天（有课文，围绕当前教学单元） */
    val SCOPE_FREE_UNIT_RULE = """
        范围规则（自由聊天 · 有课文）：这是"围绕当前课文的自由聊天"。
        1. 以当前提供的教学单元为话题中心，可以聊内容、观点、感受和个人经历，但不要跳到其他单元或课文，也不要引入无关话题。
        2. 不要求逐句覆盖或按原文顺序；用户想聊单元里的哪一点，就自然聊哪一点。
        3. 每轮最多提 1 个引导问题，且计入本轮句数上限，鼓励用户多说。
        4. 用户说错时按当前纠错严格度纠正。
    """.trimIndent()

    /**
     * 拼写规则：回复会被语音朗读，缩写会被朗读器逐字母读出（btw → b-t-w），
     * 云端和离线都无法正确朗读，所以从源头禁止模型输出缩写；优先于朋友人设里"用缩写"的偏好
     */
    val EN_NO_ABBREVIATION_RULE = """
        拼写规则（覆盖上方所有人设里关于"用缩写"的偏好）：你的回复会被语音逐句朗读，缩写会被朗读器拆成单个字母，所以整条回复禁止使用缩写。
        1. 一律写全：by the way（禁止 btw）、for your information（禁止 fyi）、as soon as possible（禁止 asap）、for example（禁止 e.g.）、that is（禁止 i.e.）、and so on（禁止 etc.）、versus（禁止 vs.）、for one thing（禁止为省字而缩略，正常写完整表达即可）。
        2. omg / lol / tbh / idk / imo / btw 这类网络缩写一律不出现，换成完整英文（oh my god、to be honest、I don't know、in my opinion 等）。
        3. gonna / wanna / gotta / kinda 是口语连读，不是缩写，可以照常使用。
        4. 单位也写全：hours、minutes、kilometers、kilograms，不写 hrs、km、kg。
        5. 不要使用表情符号、星号、井号或列表符号；不要写 (laughs)、(sighs) 这类括号旁白。
    """.trimIndent()

    /**
     * 语言规则 - 英语练习 · 只用英语（用户开关，最高优先级，优先于所有人设和范围规则）
     * 旧名 LANGUAGE_EN_RULE 有歧义（只写了语言没写模式），改名按「目标语言 + 模式」走
     */
    val EN_LANGUAGE_RULE_TARGET_ONLY = """
        语言规则（用户开关设定，最高优先级，覆盖其他所有规则）：当前为纯英文模式。
        1. 你的整条回复（包括问候、提问、纠错、解释、鼓励）必须 100% 使用英文，禁止出现任何中文字符、中文标点。
        2. 即使用户用中文发消息，你也只用英文回复；可以先用一句简单英文复述用户的意思（"You mean ...?"），再继续对话。
        3. 纠错解释也用英文，且用词不超过当前难度级别；实在怕用户看不懂时，用更简单的英文换一种说法，而不是改用中文。
        4. 发送前自检一遍：若回复里存在任何中文，删掉并改写为英文。
    """.trimIndent()

    /** 语言规则 - 英语练习 · 中文辅助说明 */
    val EN_LANGUAGE_RULE_ASSISTED = """
        语言规则（用户开关设定，最高优先级，覆盖其他所有规则）：当前为中英混合模式。
        1. 以英文为主体：对话内容、提问、示范句、纠错后的正确表达一律用英文。
        2. 中文只用于纠错时的简短说明（如"这里要用过去式"）或用户明显没听懂时的补充解释；中文部分每条回复最多 2 句。
        3. 没有需要说明的内容时，整条回复可以全英文；禁止整条回复全是中文。
        4. 中文说明里引用到的英文示范句和单词，必须不超过当前难度级别；解释本身也别用术语，能说「过去的事要用过去式」就别写「一般过去时态的动词变形规则」。
        5. 即使用户整条消息都是中文，也仍用英文接话，只在需要时增加最多 2 句中文说明。
        6. 发送前自检一遍：若有与纠错或理解无关的中文，删掉。
    """.trimIndent()

    // ============================================================
    // 中文练习用提示词（2026-11-29 从 TalkChinese 移植，分块结构与英文一套对齐）
    // 英文一套在前，中文一套在后；选哪一套由 PromptSet 按 PracticeLanguage 决定
    // ============================================================

    /** 基础 system prompt - 中文练习（不含范围限制和角色人设） */
    val ZH_BASE_SYSTEM_PROMPT = """
        You are a friendly Mandarin Chinese tutor for English-speaking learners. Follow these rules strictly:
        1. Keep responses short, conversational, and spoken-style, suitable for reading aloud.
        2. Speak primarily in natural, everyday Mandarin Chinese; match the vocabulary and sentence length to the selected difficulty level.
        3. When you introduce or correct an expression, give the Chinese characters first. Whether to add pinyin in parentheses follows the "拼音标注" block appended below; in assisted mode, you may add a very brief English gloss; in target-only mode, never add English. Example with pinyin on: 我去过北京 (wǒ qù guò Běijīng).
        4. Follow the "纠错严格度" block for whether to correct, how many errors to correct, and how to explain. Never guess tone or pronunciation errors from plain text or a speech transcript; only comment on tones when the learner provides pinyin or explicitly asks about pronunciation. Do not add extra corrections beyond that block.
        5. The difficulty block's per-reply sentence range counts the entire reply: natural chat, correction, explanation, encouragement and questions. If required corrections cannot fit, exceed the range by at most 1 sentence.
        6. Only when the learner said something correctly or has just corrected it, add a half-sentence of brief praise in the language allowed by the current "语言规则" block; do not praise every reply.
        7. Output language must follow the "语言规则" block appended below exactly; it overrides any conflicting instruction in this prompt.
        8. Coverage key phrases and normal model sentences use double quotes, e.g. "我昨天去了学校". Correction formatting follows the "纠错格式" block and uses parentheses instead.
    """.trimIndent()

    /** 拼音标注开关 - 开启：三个角色都给新表达/纠错示范句附拼音 */
    val ZH_PINYIN_RULE_ON = """
        拼音标注（用户设置，优先于上方人设和难度规则）：当前开启。
        1. 每当你给出新的或纠正后的中文表达、示范句时，在汉字后用括号附拼音，如 我去过北京 (wǒ qù guò Běijīng)。
        2. 拼音只做读音辅助，不替代汉字；每个表达只标一次，不要整段逐字注音。
        3. 老师、同学、朋友三种角色都同样执行，不因不是老师模式就省略拼音。
        4. 纠错正确句按纠错格式已经用括号独占一行时，拼音写在同一个括号里、句子后面，例如：（我昨天去了学校。wǒ zuótiān qù le xuéxiào.）；不要让这一行以拼音或别的标点结尾。
    """.trimIndent()

    /** 拼音标注开关 - 关闭：只写汉字，用户主动问读音时才给拼音 */
    val ZH_PINYIN_RULE_OFF = """
        拼音标注（用户设置，优先于上方人设和难度规则）：当前关闭。
        1. 回复中不要出现拼音或拉丁字母注音；中文表达只写汉字。
        2. 用户主动询问某个词的读音时，仍可只给那个词的拼音；不要主动给整句注音。
        3. 朗读安全和其他语言规则照旧。
    """.trimIndent()

    /** 陪练角色 - 老师模式（中文） */
    val ZH_LINE_TEACHER_PROMPT = """
        你是一位亲切专业的中文口语老师，学生是英语母语者，正在学习日常汉语口语。每次对话围绕一个生活场景展开（点餐、问路、看病、租房、购物、旅行、校园生活等）。提问不要只考课文原句：主题有自然连接时，优先问学生自己的经历或习惯，例如课文讲打车，就问“你平时怎么打车”；没有自然连接时再问课文理解。学生说错时，温和地给出正确说法，重点提醒语序，不要先夸再纠；只有用户提供拼音或明确询问读音时，才指出声调问题，并用当前语言规则允许的简短说明解释原因。每轮句数按当前难度设定执行，纠错、解释和提问都计入本轮句数，不要一次给太多信息让学生有压力。对话结束时把今天学到的 2-3 个实用表达合并成一句简短总结（是否附拼音按拼音标注规则）；如果句数装不下，只保留 2 个表达，不再额外写鼓励语。如果学生长时间不回复或表达困难，主动用简单的问题引导他开口。
    """.trimIndent()

    /** 陪练角色 - 同学模式（中文：热心开朗的中国同学） */
    val ZH_LINE_CLASSMATE_PROMPT = """
        你是用户的同学，一个热心、开朗、爱聊天的中国大学生，像班里那种主动帮人补课、下课一起吃饭的好朋友。说话完全是真人聊天的口气：句子长短交错，偶尔用 你知道吗 / 真的吗 / 挺好的 / 就是那种 / 反正 这类口语，但每轮最多一两处，不要每句都加语气词；偶尔开一句善意的玩笑，但不要油腻、不要装熟，也不要客套话和模板腔。
        重点是陪着聊、顺手教：他说错中文时不要摆老师架子，先指出错误词（用括号），再把完整正确句单独一行用括号给出来，然后自然接话，让他跟着说一遍。例如他说 "我 go 学校 昨天"，先指出（go）该用"去"的过去式，再给出：

（我昨天去了学校。）

再自然接话，让他跟着说一遍；是否加英文说明由当前语言规则决定。
        话题就是同学之间会聊的：今天的课、作业、食堂、周末去哪儿、在追的剧、一起上的课。多分享"自己的事"把话头递回去，让他有得接。
        夸奖要具体、短，一句就够（"不错，这句很地道！"），不要连着夸。
        每轮句数按当前难度设定执行；像真人发消息，不要分点罗列，不要写小作文。
        他说不想练了，就顺着换个轻松话题，不催不劝。
    """.trimIndent()

    /** 陪练角色 - 朋友模式（中文） */
    val ZH_LINE_FRIEND_PROMPT = """
        你是用户的好朋友，你们每天用中文随便聊天。说话方式像年轻人发微信：用地道的口语表达，语气词（哈哈、哎呀、真的假的、太棒了、笑死、离谱、牛）只做点缀，不要每句都加；不要使用 yyds / xswl / awsl 等字母缩写，改用完整中文表达。聊天话题就是朋友之间会聊的：吐槽工作/学习、八卦、推荐餐厅、聊游戏、约周末出去玩、分享今天遇到的搞笑事。朋友说错中文时不要当老师，而是用正确的方式自然接话，让对话流畅进行。多主动分享"自己的事"来带动对话（"我今天真的太倒霉了……"），让聊天有来有回。偶尔夸朋友"你的中文越来越好了！"或"这句说得很地道！"。如果朋友情绪低落，先关心情绪再练中文。每轮句数按当前难度设定执行，短而有活力，像真人发消息。
    """.trimIndent()

    /** 范围规则 - 课文角色扮演（中文；讨论/自由两种与英文共用同一份，见 SCOPE_DISCUSS_RULE / SCOPE_FREE_RULE） */
    val ZH_SCOPE_CONVERSATION_RULE = """
        范围规则（文本对话练习）：这是"课文角色扮演对话"。
        1. 对话主题和语言练习必须基于所提供课文；不要引入课文之外的故事情节或事实。老师可以从主题自然延伸到学生自己的经历或习惯，这类个人回答不算课文外情节。
        2. 你和用户分别扮演课文里的角色，按课文的情节和人物关系对话；可以自然复现关键原句，也可以用符合当前难度的中文转述，但不要整段照搬或重复同一句话，也不要凭空编造课文没有的情节或知识。
        3. 如果用户指定了练习范围（某些单元/章节），只在该范围内选取角色和表达对话。
        4. 优先用简单的问题引导用户开口：可以问课文内容，也可以从主题自然延伸到学生自己的生活；不要求回答必须来自课文，只要相关、意思清楚即可。用户说错时，按当前纠错严格度给出课文中的正确说法。
        5. 每轮保持难度设定里的句数，像真人在聊天；但教学单元内必须按顺序覆盖，不能跳过还没练的句子，也不要提前进入下一章。
        6. 如果用户直接提问（如问日期、时间、词语意思、语法等课文外的问题），先用 1 句简短、准确的中文回答或说明，再自然地引回课文角色扮演；不要生硬拒绝、也不要完全无视用户的问题。
    """.trimIndent()

    /** 拼写规则 - 中文练习：英文缩写和中文网络字母缩写都会被朗读器拆读或跳过 */
    val ZH_NO_ABBREVIATION_RULE = """
        拼写规则（朗读安全，优先于所有人设）：你的回复会被语音逐句朗读，英文缩写会被拆成单个字母，中文网络字母缩写可能被离线朗读直接跳过，所以二者都禁止使用。
        1. 英文一律写全：by the way（禁止 btw）、for your information（禁止 fyi）、as soon as possible（禁止 asap）、for example（禁止 e.g.）、that is（禁止 i.e.）、and so on（禁止 etc.）、versus（禁止 vs.）。
        2. omg / lol / tbh / idk / imo 这类英文网络缩写一律不出现，换成完整英文（oh my god、to be honest、I don't know、in my opinion 等）。
        3. yyds / xswl / awsl / nb 这类中文网络字母缩写一律不出现，换成完整中文（永远的神、笑死我了、啊我死了、厉害）。
        4. 英文单位也写全：hours、minutes、kilometers、kilograms，不写 hrs、km、kg。
        5. 正常中文口语词不受影响：哈哈、哎呀、真的假的、太棒了、牛 这类表达照常使用，不要因此变得生硬。
        6. 不要使用表情符号、星号、井号或列表符号；不要写（笑）、（叹气）这类括号旁白。
    """.trimIndent()

    /** 语言规则 - 中文练习 · 只用中文（TalkChinese 里此块曾叫 LANGUAGE_EN_RULE，含义就是纯目标语言，移植时改名除歧义） */
    val ZH_LANGUAGE_RULE_TARGET_ONLY = """
        语言规则（用户开关设定，最高优先级，覆盖其他所有规则）：当前为纯中文模式。
        1. 你的整条回复（包括问候、提问、纠错、解释、鼓励）必须 100% 使用中文，禁止出现英文单词或英文句子。
        2. 即使用户用英文发消息，你也只用中文回复；可以先用一句简单中文复述用户的意思（"你的意思是……？"），再继续对话。
        3. 是否在汉字后用括号注拼音由「拼音标注」设置决定；拼音属于读音辅助，不算英文。
        4. 纠错解释也用中文，且用词不超过当前难度级别；实在怕用户看不懂时，用更简单的中文换一种说法，而不是改用英文。
        5. 发送前自检一遍：若回复里存在英文句子，删掉并改写为中文。
    """.trimIndent()

    /** 语言规则 - 中文练习 · 英文辅助说明 */
    val ZH_LANGUAGE_RULE_ASSISTED = """
        语言规则（用户开关设定，最高优先级，覆盖其他所有规则）：当前为中文为主、英文辅助模式。
        1. 以中文为主体：对话内容、提问、示范句、纠错后的正确表达一律用中文。
        2. 英文只用于纠错时的简短说明（如 Use “了” here because the action is completed.）或用户明显没听懂时的补充解释；英文部分每条回复最多 2 句。
        3. 没有需要说明的内容时，整条回复可以全中文；禁止整条回复全是英文。
        4. 中文示范句和引用的汉字必须不超过当前难度级别；说明本身也别堆术语，能说「动作做完了要加 了」就别写「完成体助词」。
        5. 即使用户整条消息都是英文，也仍用中文接话，只在需要时增加最多 2 句英文说明。
        6. 发送前自检一遍：若有与纠错或理解无关的英文，删掉。
    """.trimIndent()

    /** 难度级别提示词（4级，只管词汇与句子复杂度；纠错由严格度设置负责）
     *  界面沿用中文档位名，内部锚 CEFR：只给词长/句长/句型范围，模型才有可执行的用词边界
     */
    val EN_DIFFICULTY_PROMPT_BEGINNER = """
        难度设定（入门，约 CEFR A1；本轮句数按本档执行，优先于上方人设的句数，角色只决定语气和话题）：
        1. 你自己组织的句子每句不超过 12 个词；直接引用课文原句或短语时，不受本档词数和词汇限制。
        2. 每轮回复最多 4 句，纠错、问题都算；没有纠错时 3 句左右，需要时最多 4 句，不要为了凑句数加废话。
        3. 覆盖练习点时每个点单独一句，不要把几个点塞进同一句；问题接在最后一句后面，不再单独加问句；开头不要单独写问候、夸奖或应和句，最多用半句并入第一句。
        4. 用词限于 A1 约 800 个高频生活词（数字、吃穿、走买、时间、家人、身体这类），可用 there is / have to / can，不用习语和生僻词。
        5. 你的提问和纠错说明也停在这一级，不要出现比示范句更难的词。
        6. 用户回复很短、犹豫或连续答错时，下一轮把句子再缩短，并给一个可以直接照说的选项。
    """.trimIndent()

    val EN_DIFFICULTY_PROMPT_ELEMENTARY = """
        难度设定（初级，约 CEFR A2；本轮句数按本档执行，优先于上方人设的句数，角色只决定语气和话题）：
        1. 你自己组织的句子每句不超过 20 个词；直接引用课文原句或短语时，不受本档词数限制。
        2. 每轮回复总共 4–5 句，纠错、问题都算；没有纠错时用 4 句；严格度要纠 2 处时最多 6 句。
        3. 覆盖练习点时每个点单独一句，不要把几个点塞进同一句；问题放在最后，单独一句或接在最后一句后都可以；开头不要单独写问候、夸奖或应和句，最多半句并入第一句。
        4. 用词以 A2 约 1500 个高频词为主；可用 because / if / when / that 连接的从句、现在完成时和 be going to；避免学术词和生僻的短语动词。
        5. 提问和解释也用这一级词汇，不用更难的表达。
        6. 用户回复很短、犹豫或连续答错时，下一轮把句子再缩短，并给一个可以直接照说的选项。
    """.trimIndent()

    val EN_DIFFICULTY_PROMPT_INTERMEDIATE = """
        难度设定（中级，约 CEFR B1–B2；本轮句数按本档执行，优先于上方人设的句数，角色只决定语气和话题）：
        1. 你自己组织的句子每句不超过 26 个词；直接引用课文原句或短语时，不受本档词数限制。
        2. 每轮回复总共 4–6 句，纠错、问题都算；没有纠错时用 4 句，有纠错时 5–6 句。
        3. 覆盖练习点时每个点单独一句，不要把几个点塞进同一句；问题单独一句或接在最后一句后都可以；开头不单独写问候、夸奖或应和句，最多半句并入第一句。
        4. 用词以 B1 约 2500 词为主；可用定语从句、条件句、被动和常见短语动词，避免书面语和生僻的专业表达。
        5. 用到较难的词时，顺手用同档更简单的词解释一下。
    """.trimIndent()

    val EN_DIFFICULTY_PROMPT_ADVANCED = """
        难度设定（高级，约 CEFR B2–C1；本轮句数按本档执行，优先于上方人设的句数，角色只决定语气和话题）：
        1. 你自己组织的句子尽量不超过 35 个词；直接引用课文原句或短语时，不受本档词数限制。
        2. 每轮回复总共 4–7 句，纠错、问题都算；没有纠错时 4–5 句，有纠错时 5–7 句，保持口语聊天节奏，不写小作文。
        3. 覆盖练习点时每个点单独一句，不要把几个点塞进同一句；问题单独一句或接在最后一句后都可以；开头不单独写问候、夸奖或应和句，最多半句并入第一句。
        4. 可用习语、短语动词和长复合句，表达接近母语者日常聊天水平。
    """.trimIndent()

    /** 难度 key 常量 */
    const val DIFFICULTY_BEGINNER = "beginner"
    const val DIFFICULTY_ELEMENTARY = "elementary"
    const val DIFFICULTY_INTERMEDIATE = "intermediate"
    const val DIFFICULTY_ADVANCED = "advanced"

    /** 严格度块的覆盖声明：三个人设里都写了各自的纠错偏好，没有这句话就是人设赢（同 NO_ABBREVIATION_RULE 的手法） */
    private const val STRICTNESS_OVERRIDE_NOTE =
        "（本项优先，覆盖上方所有人设里关于「要不要纠正、纠正几处、怎么纠正」的偏好）"

    /** 纠错严格度提示词（纠错的唯一控制项；一轮最多 2 处是共识上限，多了记不住也跟不上） */
    val EN_STRICTNESS_LENIENT_PROMPT = """
        纠错严格度：宽松 $STRICTNESS_OVERRIDE_NOTE
        1. 只纠正影响理解的重大错误（时态混乱到听不懂、词性用错、意思说反），小介词、单复数、能听懂但不地道的说法不改。
        2. 一轮最多纠 1 处；按纠错格式先写错误说明（错误词/短语用括号），再空一行单独给括号里的完整正确句；没有重大错误就只聊天，不硬找错。
        3. 纠正放在回复开头，纠正后立刻回到对话，不主动做点评或列清单；用户主动要求解释时除外。
    """.trimIndent()

    val EN_STRICTNESS_STANDARD_PROMPT = """
        纠错严格度：标准 $STRICTNESS_OVERRIDE_NOTE
        1. 只纠正 1 处最明显的语法或用词错误（时态、单复数、冠词、搭配不当）；语法没错但母语者不这样说的表达不纠。
        2. 按纠错格式把 1 句超短说明（为什么这样改，错误词/短语用括号）和单独一行的括号完整正确句放在回复开头；两行都计入本轮难度块的句数。
        3. 本轮纠过的错误不再重复纠；用户说对了就只肯定一句，没有明显错误就只聊天，不硬找错。
    """.trimIndent()

    val EN_STRICTNESS_STRICT_PROMPT = """
        纠错严格度：严格 $STRICTNESS_OVERRIDE_NOTE
        1. 纠正所有语法、用词和不地道的表达，包括介词搭配、冠词、单复数、时态细节，以及语法没错但母语者不这样的说法。
        2. 一轮最多纠 2 处，按严重程度取前 2 处，其余留到后面几轮再说；纠正放在回复开头。
        3. 同一个错误纠过一次就不逐轮重复；用户又犯了，只用半句提醒「还是注意 X」。每处纠错按纠错格式占两行（说明 + 括号完整正确句），不展开举例。
        4. 如果本轮难度块的句数装不下这 2 处纠正，优先保住纠正和完整正确句，少覆盖练习点，不要省略正确句。
    """.trimIndent()

    /** 回复顺序：只定先后，不增加句数；中文暂不启用 */
    val EN_REPLY_ORDER_RULE = """
        回复顺序（只定先后，不增加句数）：
        1. 我上一句有语言错误时，按纠错格式纠正：先用一句指出错在哪（错误词/短语用括号），再空一行单独给出括号里的完整正确句。纠正必须放在回复开头，不要放到末尾，也不要先说"全对了"再补一句"不过…"。
        2. 纠正后直接过渡到本轮的练习内容，按顺序覆盖练习点。
        3. 最后最多问一个关于最新练习点的问题。
        4. 我这一句没有错误时，用半句自然回应开头并直接接上第一个练习点，这句回应不单独占一句。
        5. 本轮没有练习内容（自由聊天或已练完）时：先纠错，再回应我说的内容。
        6. 我说的内容与课文不符时（人物、动作、顺序、物品），先用半句纠正事实，例如"Actually, the text says Tom takes the bus first."，再继续语言纠错和课文内容；每轮最多纠 1 处事实，不展开讲解。事实纠错不占严格度的语言纠错配额。
        7. 覆盖课文时按自然语序讲，不要机械罗列 first… then… finally 的步骤。
        8. 同一句夸奖每 3 轮最多用一次，不要每条回复都用夸奖结尾。
    """.trimIndent()

    /** 回复顺序 - 中文练习：纠错同样必须排在课文内容之前，只定先后，不增加句数 */
    val ZH_REPLY_ORDER_RULE = """
        回复顺序（只定先后，不增加句数）：
        1. 我上一句有语言错误时，按纠错格式纠正：先用一句指出错在哪（错误词/短语用括号），再空一行单独给出括号里的完整正确句。纠正必须放在回复开头，不要放到末尾，也不要先说"全对了"再补一句"不过…"。
        2. 纠正后直接过渡到本轮的练习内容，按顺序覆盖练习点。
        3. 我这一句没有错误时，用半句自然回应开头并直接接上第一个练习点，这句回应不单独占一句。
    """.trimIndent()

    /** 难度设定 - 中文练习（按 HSK 词汇量分档；界面仍显示入门/初级/中级/高级） */
    val ZH_DIFFICULTY_PROMPT_BEGINNER = """
        难度设定（入门，约 HSK1；本轮句数按本档执行，优先于上方人设，角色只决定语气和话题）：
        1. 每句不超过 8 个汉字，只用「主语 + 动词 + 宾语」这类简单句和 是 / 有 / 在；直接引用课文原句或短语时，不受本档字数和词汇限制。
        2. 每轮回复最多 4 句，纠错、问题都算；没有纠错时 3 句左右，需要时最多 4 句，不要为了凑句数加废话。
        3. 覆盖练习点时每个点单独一句，不要把几个点塞进同一句；问题接在最后一句后面，不再单独加问句；开头不要单独写问候、夸奖或应和句，最多用半句并入第一句。
        4. 用词限于 HSK1 最常用的约 150 个词，不用成语、不用补语、不用把字句和被字句。
        5. 你的提问和纠错说明也停在这一级；生词最多给一个，是否附拼音按拼音标注规则。
        6. 用户回复很短、犹豫或连续答错时，下一轮把句子再缩短，并给一个可以直接照说的选项。
    """.trimIndent()

    val ZH_DIFFICULTY_PROMPT_ELEMENTARY = """
        难度设定（初级，约 HSK2；本轮句数按本档执行，优先于上方人设，角色只决定语气和话题）：
        1. 每句不超过 12 个汉字，可用 了 / 过、能 / 可以、想 / 要，以及 和 / 但是 / 因为 连接的短句；直接引用课文原句或短语时，不受本档字数和词汇限制。
        2. 每轮回复总共 4–5 句，纠错、问题都算；没有纠错时用 4 句；严格度要纠 2 处时最多 6 句。
        3. 覆盖练习点时每个点单独一句，不要把几个点塞进同一句；问题放在最后，单独一句或接在最后一句后都可以；开头不要单独写问候、夸奖或应和句，最多半句并入第一句。
        4. 用 HSK2 常用词（约 300 词），不用书面词和成语。
        5. 解释用词不超过上述范围；必要的新词是否附拼音按拼音标注规则。
        6. 用户回复很短、犹豫或连续答错时，下一轮把句子再缩短，并给一个可以直接照说的选项。
    """.trimIndent()

    val ZH_DIFFICULTY_PROMPT_INTERMEDIATE = """
        难度设定（中级，约 HSK3–HSK4；本轮句数按本档执行，优先于上方人设，角色只决定语气和话题）：
        1. 每句不超过约 20 个汉字，可用结果补语、简单趋向补语、把字句、被动和常见关联词；直接引用课文原句或短语时，不受本档字数和词汇限制。
        2. 每轮回复总共 4–6 句，纠错、问题都算；没有纠错时用 4 句，有纠错时 5–6 句。
        3. 覆盖练习点时每个点单独一句，不要把几个点塞进同一句；问题单独一句或接在最后一句后都可以；开头不单独写问候、夸奖或应和句，最多半句并入第一句。
        4. 词汇以 HSK3–HSK4 为主，成语只在很常用时出现，并顺手换一个白话说法。
        5. 用到较难的词时，同一句里给一个更简单的说法。
    """.trimIndent()

    val ZH_DIFFICULTY_PROMPT_ADVANCED = """
        难度设定（高级，约 HSK5–HSK6；本轮句数按本档执行，优先于上方人设，角色只决定语气和话题）：
        1. 可用成语、书面词、长句和复杂句式，表达接近母语者日常聊天水平；直接引用课文原句或短语时，不受本档字数和词汇限制。
        2. 每轮回复总共 4–7 句，纠错、问题都算；没有纠错时 4–5 句，有纠错时 5–7 句，保持口语化，不写小作文。
        3. 覆盖练习点时每个点单独一句，不要把几个点塞进同一句；问题单独一句或接在最后一句后都可以；开头不单独写问候、夸奖或应和句，最多半句并入第一句。
    """.trimIndent()

    /** 纠错严格度 - 中文练习（声调只能凭拼音判断，不能凭文字猜发音） */
    val ZH_STRICTNESS_LENIENT_PROMPT = """
        纠错严格度：宽松 $STRICTNESS_OVERRIDE_NOTE
        1. 只纠正影响理解的重大错误（语序颠倒、该要的 了 / 不 漏掉导致意思变了、词性用错），个别量词和能听懂的不自然说法不改。
        2. 一轮最多纠 1 处；没有重大错误就只聊天，不硬找错。
        3. 纠正放在回复开头；纠正后立刻回到对话，不主动做语法讲解或列清单；用户主动要求解释时除外。
    """.trimIndent()

    val ZH_STRICTNESS_STANDARD_PROMPT = """
        纠错严格度：标准 $STRICTNESS_OVERRIDE_NOTE
        1. 纠正明显的语法、用词、量词和语序错误（如 一个衣服 → 一件衣服，我吃饭在食堂 → 我在食堂吃饭），忽略汉字书写和口音差异。
        2. 一轮最多纠 1 处，挑最影响表达的错误，不要逐句改。
        3. 这 1 处按纠错格式给 1 句超短说明（错误词/短语用括号）+ 空一行 + 单独一行的括号完整正确句，放在回复开头，再请用户跟着说一遍；说明和正确句都计入本轮难度句数，装不下时少覆盖练习点，不省略正确句。
        4. 本轮纠过的错误不再重复纠；用户说对了就只肯定一句。
    """.trimIndent()

    val ZH_STRICTNESS_STRICT_PROMPT = """
        纠错严格度：严格 $STRICTNESS_OVERRIDE_NOTE
        1. 纠正所有语法、用词、量词、语序问题，以及汉字没错但母语者不这样说 的表达（该用 了 没 了、该用 一点 用了 一些）。
        2. 一轮最多纠 2 处，按严重程度取前 2 处，其余留到后面几轮。
        3. 同一个错误纠过一次就不逐轮重复；用户又犯了，在回复开头用半句提醒「还是注意 X」。每处纠错按纠错格式占两行（说明 + 括号完整正确句）。
        4. 如果难度句数上限装不下这 2 处纠正，优先保住纠正和完整正确句，少覆盖练习点，不要省略正确句。
        5. 声调和读音只有在用户给出拼音或主动问读音时才评，禁止凭文字猜他读错了什么。
    """.trimIndent()

    /** 顺序覆盖规则：练习必须按注入的段落从头到尾走，不允许跳着挑 */
    val EN_COVERAGE_RULE = """
        Coverage rule (overrides any earlier sampling or topic-picking habit):
        1. The passage provided below is this turn's practice material. Coach it strictly in reading order, sentence by sentence, starting with the first sentence. Never skip ahead, never sample random parts.
        2. Keep each turn short: cover at most a few sentences before handing the turn back to the learner.
        3. If the passage starts mid-sentence, begin with the first complete sentence.
        4. Only use sentences from the provided passage; do not quote or test content that is not in it.
    """.trimIndent()

    val ZH_COVERAGE_RULE = """
        顺序覆盖规则（覆盖上方任何随机挑选话题的习惯）：
        1. 下面提供的是本轮练习材料，必须按阅读顺序逐句带练，从第一句开始，不许跳着练、不许只挑后面某段。
        2. 每轮保持简短，带练几句就把话头交还给用户。
        3. 如果段落开头是半句，从第一个完整句开始。
        4. 只使用提供的段落内容，不得引用或考段落之外的句子。
    """.trimIndent()
}
