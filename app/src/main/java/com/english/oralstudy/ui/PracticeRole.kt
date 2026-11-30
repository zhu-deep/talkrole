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
 * 文案中英两套，界面语言切换后由 bi() 取对应一版。
 * 头像按练习语言切换：练中文用中国人外形头像，练英文用 Emma/Bella/Sky。
 */
enum class PracticeRole(
    val id: String,
    private val labelZh: String,
    private val labelEn: String,
    val englishName: String,
    @DrawableRes private val avatarEnRes: Int,
    @DrawableRes private val avatarZhRes: Int,
    private val introZh: List<String>,
    private val introEn: List<String>
) {
    TEACHER(
        id = Constants.CONV_MODE_TEACHER,
        labelZh = "老师模式",
        labelEn = "Teacher",
        englishName = "Emma",
        avatarEnRes = R.drawable.avatar_emma,
        avatarZhRes = R.drawable.avatar_zh_teacher,
        introZh = listOf(
            "纠错并提供自然表达和简短解释，每轮 3–5 句。",
            "适合：想弄清错误和改法。"
        ),
        introEn = listOf(
            "Corrects errors with natural phrasing and a short reason. 3–5 sentences per turn.",
            "Best if: you want clear corrections and explanations."
        )
    ),
    CLASSMATE(
        id = Constants.CONV_MODE_CLASSMATE,
        labelZh = "同学模式",
        labelEn = "Classmate",
        englishName = "Bella",
        avatarEnRes = R.drawable.avatar_bella,
        avatarZhRes = R.drawable.avatar_zh_classmate,
        introZh = listOf(
            "像同学一样聊日常，用自然表达接话，每轮 2–4 句。",
            "适合：想轻松开口。"
        ),
        introEn = listOf(
            "Chats like a classmate about everyday topics. 2–4 sentences per turn.",
            "Best if: you want relaxed speaking practice."
        )
    ),
    FRIEND(
        id = Constants.CONV_MODE_FRIEND,
        labelZh = "朋友模式",
        labelEn = "Friend",
        englishName = "Sky",
        avatarEnRes = R.drawable.avatar_sky,
        avatarZhRes = R.drawable.avatar_zh_friend,
        introZh = listOf(
            "像朋友发消息，口语自然，每轮 1–3 句。默认不直接纠错，用正确说法接话。",
            "适合：练日常聊天。"
        ),
        introEn = listOf(
            "Casual, natural chat. 1–3 sentences per turn. Defaults to modeling correct phrasing without direct corrections.",
            "Best if: you want everyday conversation practice."
        )
    );

    val label: String get() = bi(labelZh, labelEn)
    val avatar: Int get() = if (AppSettings.chinesePractice) avatarZhRes else avatarEnRes
    val intro: List<String>
        get() = when {
            this == FRIEND && AppSettings.chinesePractice ->
                if (AppSettings.uiLanguage == AppSettings.LANG_EN) friendChinesePracticeEn else friendChinesePracticeZh
            AppSettings.uiLanguage == AppSettings.LANG_EN -> introEn
            else -> introZh
        }
    val displayName: String get() = "$label · $englishName"

    companion object {
        private val friendChinesePracticeZh = listOf(
            "像朋友发消息，口语自然，每轮 1–3 句。默认不直接纠错，用正确说法接话。",
            "适合：练日常中文聊天。"
        )
        private val friendChinesePracticeEn = listOf(
            "Casual, natural Chinese chat. 1–3 sentences per turn. Defaults to modeling correct phrasing without direct corrections.",
            "Best if: you want everyday Chinese conversation practice."
        )

        fun of(id: String?): PracticeRole = entries.firstOrNull { it.id == id } ?: TEACHER
    }
}