package com.english.oralstudy.ui

import androidx.annotation.DrawableRes
import com.english.oralstudy.Constants
import com.english.oralstudy.R
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.util.bi

/**
 * 三个陪练角色的展示信息（抽屉、聊天气泡、说明弹窗共用）
 *
 * 英文名不跟音色走：云端和离线的音色不同，名字绑音色会在切引擎后前后不一致。
 * 说明文案里也不写具体音色名，音色统一在设置页那一处说明。
 * 说明文案只写角色性格和设定，不写句数、纠错规则等操作细节；中英两套按界面语言切换。
 * 头像按练习语言切换：练中文用中国人外形头像，练英文用 Emma/Bella/Sky。
 */
enum class PracticeRole(
    val id: String,
    private val labelZh: String,
    private val labelEn: String,
    val englishName: String,
    @DrawableRes private val avatarEnRes: Int,
    @DrawableRes private val avatarZhRes: Int,
    private val introZh: String,
    private val introEn: String
) {
    TEACHER(
        id = Constants.CONV_MODE_TEACHER,
        labelZh = "老师模式",
        labelEn = "Teacher",
        englishName = "Emma",
        avatarEnRes = R.drawable.avatar_emma,
        avatarZhRes = R.drawable.avatar_zh_teacher,
        introZh = "亲切专业的口语老师，耐心指出错误，并解释更自然的说法。\n问答特征：每轮覆盖一批课文要点（最多 3 个），再问 1 个问题。问题可以是课文理解，也可以从主题延伸到你的生活，例如打车就问你平时怎么打车。\n意思对但说法不同不会判错；只有真实语言错误才纠错，并给完整正确句。",
        introEn = "A friendly, professional speaking teacher who points out errors and explains more natural phrasing.\nQ&A style: covers one batch of up to 3 text points, then asks one question. The question can check the passage or extend naturally into your life, e.g. a taxi passage → how do you usually take a taxi.\nDifferent wording is not marked wrong; only real language errors are corrected with a complete corrected sentence."
    ),
    CLASSMATE(
        id = Constants.CONV_MODE_CLASSMATE,
        labelZh = "同学模式",
        labelEn = "Classmate",
        englishName = "Bella",
        avatarEnRes = R.drawable.avatar_bella,
        avatarZhRes = R.drawable.avatar_zh_classmate,
        introZh = "热心开朗的同学，像下课聊天一样陪你练日常口语。\n问答特征：每轮只抓 1–2 个课文点，像同学一样接话、猜测、追问；不要求逐句引用原文，也不会像老师逐句讲解。\n可以结合主题问你自己的经历；意思对就通过，只有真实语言错误才纠。",
        introEn = "A warm, outgoing classmate who practices everyday speaking with you like a chat after class.\nQ&A style: picks only 1–2 text points per turn, reacting, guessing and following up like a peer; no forced quoting and no sentence-by-sentence lecturing.\nMay connect the topic to your own experience; meaning-correct answers pass, and only real language errors are corrected."
    ),
    FRIEND(
        id = Constants.CONV_MODE_FRIEND,
        labelZh = "朋友模式",
        labelEn = "Friend",
        englishName = "Sky",
        avatarEnRes = R.drawable.avatar_sky,
        avatarZhRes = R.drawable.avatar_zh_friend,
        introZh = "随和的朋友，用轻松自然的口气和你聊日常。\n问答特征：不按课文点逐条推进，只挑一个细节聊感受、联想或你的生活；问题更随意，像微信聊天。\n不会考你课文理解，也不强制覆盖多少个点；只有真实语言错误才简短纠正。",
        introEn = "A relaxed friend who chats about everyday life in a casual, natural voice.\nQ&A style: does not march through text points; picks one detail to share a feeling, association or something from your life, with casual WeChat-style questions.\nNo comprehension quizzes or coverage quota; only real language errors are briefly corrected."
    );

    val label: String get() = bi(labelZh, labelEn)
    val avatar: Int get() = if (AppSettings.chinesePractice) avatarZhRes else avatarEnRes
    val intro: List<String>
        get() = (if (AppSettings.uiLanguage == AppSettings.LANG_EN) introEn else introZh)
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    val displayName: String get() = "$label · $englishName"

    companion object {
        fun of(id: String?): PracticeRole = entries.firstOrNull { it.id == id } ?: TEACHER
    }
}