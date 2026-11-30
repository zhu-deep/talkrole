package com.english.oralstudy.data.tts

import com.english.oralstudy.Constants
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.util.LogUtils

/**
 * 云端朗读共用文本清洗（CosyVoice / MiniMax 同一套规则，改这里一处即可）：
 * - 剥掉 (laugh) (sigh) [笑] 这类情绪标签——云端系统音色不认，会直接念出来
 * - 剥掉网址和 Markdown 记号（** # ` 等），这些不该发音
 * - 双引号只作定界符使用，切句后剥掉，不进合成文本
 * - 超长只截断到上限，再按句切分（见 split）
 */
object CloudTextPreparer {

    /** 短于这个长度的片段并回前一句：Mr. / e.g. / 3.5 这类缩写会被句号切歪 */
    private const val MIN_PART_CHARS = 4

    private val emotionTagRegex = Regex(Constants.EMOTION_TAG_PATTERN)
    private val urlRegex = Regex("(https?://|www\\.)\\S+", RegexOption.IGNORE_CASE)
    private val markdownRegex = Regex("[*#`>|~]")
    private val whitespaceRegex = Regex("\\s+")
    /**
     * 断句：句号/叹号/问号为界，且后一句首字符须符合下一句的语种
     * 首字符这个条件是必须的，两条各管一边：
     * - 英文句点后面只认大写字母或引号，否则 "at 3 p.m. tomorrow"、"e.g. this"、
     *   "3.5 hours" 这类写法会在缩写和小数中间被切断，读出来一句一顿
     * - 中文标点后面只认汉字，否则 "这句没问题。You should..." 会把紧跟的英文切开，
     *   混排短句各自成句后单独喂给英文音色，中文那半句会被念得别扭
     */
    private val sentenceEndRegex =
        Regex("(?<=[。！？])\\s*(?=[\\u4e00-\\u9fa5])|(?<=[.!?])\\s+(?=[\"“A-Z])")

    fun prepare(text: String, maxChars: Int, tag: String): String {
        var s = text.replace(emotionTagRegex, " ")
        s = s.replace(urlRegex, " ")
        s = s.replace(markdownRegex, " ")
        // 只有练中文时 AI 才会标注拼音，此时把拼音换成汉字再合成，否则云端中文音色会把
        // nǐ hǎo 按英文字母逐个拼读。练英语不转：转换器会连括号里的英文注释一起吃掉
        if (AppSettings.chinesePractice) {
            s = PinyinSpeechConverter.convert(s, offline = false)
        }
        s = s.replace(whitespaceRegex, " ").trim()
        return if (s.length > maxChars) {
            LogUtils.w(tag, "文本 ${s.length} 字符超过上限，截断到 $maxChars")
            s.take(maxChars)
        } else {
            s
        }
    }

    /**
     * 按句切分，供云端逐句合成：每句独立起腔、独立收音，比整段一口气念完更像真人说话
     * 计费按总字符数，拆成几句不改变总费用；句子各自进缓存，重听某一句不再扣钱
     */
    fun split(text: String, maxParts: Int, tag: String): List<String> {
        val parts = text.split(sentenceEndRegex)
            .map { it.trim().trim('"', '“', '”').trim() }
            .filter { it.isNotEmpty() }
        if (parts.isEmpty()) return emptyList()

        val merged = mutableListOf<String>()
        for (part in parts) {
            val last = merged.lastOrNull()
            if (last != null && (part.length < MIN_PART_CHARS || last.length < MIN_PART_CHARS)) {
                merged[merged.size - 1] = "$last $part"
            } else {
                merged.add(part)
            }
        }
        if (merged.size <= maxParts) return merged

        LogUtils.w(tag, "切出 ${merged.size} 句超过上限 $maxParts，尾部合并为一句")
        return merged.take(maxParts - 1) + merged.drop(maxParts - 1).joinToString(" ")
    }
}