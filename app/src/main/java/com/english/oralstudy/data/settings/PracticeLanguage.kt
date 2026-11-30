package com.english.oralstudy.data.settings

/**
 * 练习语言：决定用哪一套提示词、哪一套离线朗读路由。
 * 和界面语言 uiLanguage 是两回事——界面是 App 自己的文字，练习语言是 AI 要说的那门语言。
 */
enum class PracticeLanguage(val id: String) {
    /** 练英语，讲解可用中文 */
    EN("en"),

    /** 练中文，讲解可用英文 */
    ZH("zh");

    companion object {
        fun of(id: String?): PracticeLanguage = entries.firstOrNull { it.id == id } ?: EN
    }
}

/**
 * 讲解方式：纯目标语言（回复里不出现用户的母语）还是母语辅助（纠错说明用母语，限 2 句）。
 * 存的还是旧的 language_mixed 布尔位，false 即纯目标语言，所以老用户不用迁移
 */
enum class ExplanationMode {
    TARGET_ONLY,
    NATIVE_ASSISTED;

    companion object {
        fun of(mixed: Boolean): ExplanationMode = if (mixed) NATIVE_ASSISTED else TARGET_ONLY
    }
}
