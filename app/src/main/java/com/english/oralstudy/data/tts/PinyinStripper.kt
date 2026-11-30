package com.english.oralstudy.data.tts

/**
 * 朗读前处理拼音标注和拉丁字母。
 *
 * 新链路优先把可识别的拼音转成汉字；这里保留删除逻辑，供无法转换的拉丁文本兜底。
 * 云端中文音色会把带声调拼音按英文字母读；Kokoro 中文词表只认汉字。
 */
object PinyinStripper {

    internal const val TONE_MARKS = "āáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜüńňǹ"

    /** 括号内含拉丁字母/声调拼音的整段（中英文括号、方括号、书名号式方括号） */
    private val PARENTHETICAL_LATIN = Regex(
        "[（(【\\[]([^（）()【】\\[\\]]*[A-Za-z$TONE_MARKS][^（）()【】\\[\\]]*)[)）】\\]]"
    )

    /** 连续拉丁字母（含 I'm 这类缩写和带声调的拼音） */
    internal val LATIN_RUN = Regex("[A-Za-z$TONE_MARKS]+[1-5]?(?:['’][A-Za-z$TONE_MARKS]+[1-5]?)*")

    private val EMPTY_BRACKETS = Regex("[（(【\\[]\\s*[)）】\\]]")
    private val SPACE_BEFORE_PUNCT = Regex("\\s+([，。！？；：、])")
    private val MULTI_SPACE = Regex("\\s{2,}")

    /**
     * 旧云端清洗逻辑：只删拼音标注，保留正常英文说明。
     * 主链路改用 PinyinSpeechConverter.convert，此方法保留作兜底和单测对照。
     */
    fun stripAnnotations(text: String): String {
        var s = text
        // 括号可能嵌套/连续出现，循环到不再变化
        while (true) {
            val next = PARENTHETICAL_LATIN.replace(s, " ")
            if (next == s) break
            s = next
        }
        s = LATIN_RUN.replace(s) { match ->
            if (match.value.any { it in TONE_MARKS }) " " else match.value
        }
        return cleanup(s)
    }

    /**
     * 离线 Kokoro 用：中文词表没有拉丁词，英文单词和拼音全部删掉，
     * 包括没写声调的拼音。
     */
    fun stripAllLatin(text: String): String = cleanup(LATIN_RUN.replace(text, " "))

    internal fun cleanup(text: String): String {
        var s = EMPTY_BRACKETS.replace(text, "")
        s = SPACE_BEFORE_PUNCT.replace(s) { it.groupValues[1] }
        s = MULTI_SPACE.replace(s, " ")
        return s.trim()
    }
}
