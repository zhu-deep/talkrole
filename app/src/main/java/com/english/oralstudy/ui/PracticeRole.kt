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
        introZh = "亲切专业的口语老师，耐心指出错误，并解释更自然的说法。",
        introEn = "A friendly, professional speaking teacher who points out errors and explains more natural phrasing."
    ),
    CLASSMATE(
        id = Constants.CONV_MODE_CLASSMATE,
        labelZh = "同学模式",
        labelEn = "Classmate",
        englishName = "Bella",
        avatarEnRes = R.drawable.avatar_bella,
        avatarZhRes = R.drawable.avatar_zh_classmate,
        introZh = "热心开朗的同学，像下课聊天一样陪你练日常口语。",
        introEn = "A warm, outgoing classmate who practices everyday speaking with you like a chat after class."
    ),
    FRIEND(
        id = Constants.CONV_MODE_FRIEND,
        labelZh = "朋友模式",
        labelEn = "Friend",
        englishName = "Sky",
        avatarEnRes = R.drawable.avatar_sky,
        avatarZhRes = R.drawable.avatar_zh_friend,
        introZh = "随和的朋友，用轻松自然的口气和你聊日常。",
        introEn = "A relaxed friend who chats about everyday life in a casual, natural voice."
    );

    val label: String get() = bi(labelZh, labelEn)
    val avatar: Int get() = if (AppSettings.chinesePractice) avatarZhRes else avatarEnRes
    val intro: List<String>
        get() = listOf(if (AppSettings.uiLanguage == AppSettings.LANG_EN) introEn else introZh)

    val displayName: String get() = "$label · $englishName"

    companion object {
        fun of(id: String?): PracticeRole = entries.firstOrNull { it.id == id } ?: TEACHER
    }
}