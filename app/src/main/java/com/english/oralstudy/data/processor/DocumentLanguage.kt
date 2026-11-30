package com.english.oralstudy.data.processor

import com.english.oralstudy.data.settings.PracticeLanguage

/**
 * 判定一篇课文属于哪种练习语言。文档库按语言隔离，所以每篇必须有明确归属，
 * 否则练中文时会话被塞进英文教材的片段，AI 拿英文课文当中文话题讲。
 *
 * 只看正文里的汉字与拉丁字母占比：中文教材会夹生词表、音标、阿拉伯数字，
 * 英文教材会夹中文注释，阈值取 0.3 —— 汉字占到三成就算中文课文，
 * 让"英文为主+中文注解"的书留在英语侧。
 */
object DocumentLanguage {

    private const val HANZI_RATIO_FOR_ZH = 0.3f

    /** 判定用不着整篇，前 20 万字足够定下主体语言，省下大文件的一次全量遍历 */
    private const val SAMPLE_CHARS = 200_000

    /** @return PracticeLanguage 的 id（"zh"/"en"） */
    fun detect(text: String, fallback: PracticeLanguage): String {
        var hanzi = 0
        var latin = 0
        for (ch in text.take(SAMPLE_CHARS)) {
            when {
                isHanzi(ch) -> hanzi++
                ch.code < 128 && ch.isLetter() -> latin++
            }
        }
        val letters = hanzi + latin
        // 一篇符号/数字为主的文本没有语言线索，只能沿用用户当前选的练习语言
        if (letters == 0) return fallback.id
        return if (hanzi.toFloat() / letters >= HANZI_RATIO_FOR_ZH) {
            PracticeLanguage.ZH.id
        } else {
            PracticeLanguage.EN.id
        }
    }

    /** CJK 统一表意文字（含扩展 A、兼容区），不含假名/谚文——本 App 只处理中英两种 */
    private fun isHanzi(ch: Char): Boolean {
        val code = ch.code
        return code in 0x3400..0x4DBF || code in 0x4E00..0x9FFF || code in 0xF900..0xFAFF
    }
}
