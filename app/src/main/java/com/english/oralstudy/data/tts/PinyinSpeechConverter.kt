package com.english.oralstudy.data.tts

import com.english.oralstudy.util.LogUtils

/**
 * 把老师文本里的拼音转成可朗读的汉字。
 *
 * 云端中文音色会把 pinyin 当成英文字母读；离线 Kokoro 的中文词表也不认拉丁拼音。
 * 这里在合成前做三件事：
 * - “汉字 (pīn yīn)”：拼音只是注释，删除注释，保留前面的汉字正常朗读
 * - 独立拼音：转成同音常用汉字，例如 nǐ hǎo ma → 你好吗
 * - 无法转换的带声调拼音：云端也删掉，避免被按字母读
 */
internal object PinyinSpeechConverter {

    private const val TAG = "PinyinSpeechConverter"

    private val LATIN_SEQUENCE = Regex(
        "[A-Za-z${PinyinStripper.TONE_MARKS}]+[1-5]?" +
            "(?:[\\s'’-]+[A-Za-z${PinyinStripper.TONE_MARKS}]+[1-5]?)*"
    )
    private val PARENTHETICAL_LATIN = Regex(
        "[（(【\\[]([^（）()【】\\[\\]]*[A-Za-z${PinyinStripper.TONE_MARKS}][^（）()【】\\[\\]]*)[)）】\\]]"
    )
    private val NUMERIC_TONE = Regex("[1-5]\\b")

    private val syllables: Set<String> by lazy {
        PinyinSpeechData.SYLLABLES.lineSequence()
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    private val exactChars: Map<String, Char> by lazy {
        parseCharTable(PinyinSpeechData.COMMON_CHARS)
    }

    private val tonelessChars: Map<String, Char> by lazy {
        parseCharTable(PinyinSpeechData.COMMON_CHARS_TONELESS)
    }

    private val exactPhrases: Map<String, String> by lazy {
        parsePhraseTable(PinyinSpeechData.COMMON_PHRASES)
    }

    private data class PinyinSyllable(val base: String, val tone: Int)

    private fun parseCharTable(raw: String): Map<String, Char> {
        val table = LinkedHashMap<String, Char>(1500)
        raw.lineSequence().forEach { line ->
            val parts = line.trim().split(' ', '\t').filter { it.isNotEmpty() }
            if (parts.size >= 2) {
                val syllable = parts[0].lowercase()
                val ch = parts[1].firstOrNull()
                if (syllable.isNotEmpty() && ch != null) table[syllable] = ch
            }
        }
        return table
    }

    private fun parsePhraseTable(raw: String): Map<String, String> {
        val table = LinkedHashMap<String, String>(8000)
        raw.lineSequence().forEach { line ->
            val parts = line.trim().split(' ', '\t').filter { it.isNotEmpty() }
            if (parts.size >= 2) {
                val syllables = parts[0].lowercase()
                val hanzi = parts.drop(1).joinToString("")
                if (syllables.isNotEmpty() && hanzi.isNotEmpty()) table[syllables] = hanzi
            }
        }
        return table
    }

    fun convert(text: String, offline: Boolean): String {
        var result = convertAnnotations(text)
        result = convertStandaloneSequences(result, offline)
        result = if (offline) {
            PinyinStripper.stripAllLatin(result)
        } else {
            stripTonedLatin(result)
        }
        return PinyinStripper.cleanup(result)
    }

    private fun convertAnnotations(text: String): String {
        var current = text
        repeat(4) {
            val next = PARENTHETICAL_LATIN.replace(current) { match ->
                val inside = match.groupValues[1]
                val sequence = LATIN_SEQUENCE
                    .findAll(inside)
                    .joinToString(" ") { it.value }
                val syllableList = parseSequence(sequence)
                if (syllableList != null && syllableList.isNotEmpty()) {
                    val precedingHanzi = countHanziBefore(current, match.range.first)
                    if (precedingHanzi >= syllableList.size) " "
                    else pinyinToChars(syllableList) ?: " "
                } else {
                    " "
                }
            }
            if (next == current) return@repeat
            current = next
        }
        return current
    }

    private fun convertStandaloneSequences(text: String, offline: Boolean): String {
        return LATIN_SEQUENCE.replace(text) { match ->
            val raw = match.value
            if (!hasToneHint(raw)) return@replace raw
            val converted = parseSequence(raw)?.let { pinyinToChars(it) }
            if (converted != null) {
                converted
            } else if (offline) {
                " "
            } else {
                PinyinStripper.LATIN_RUN.replace(raw) { word ->
                    if (hasToneHint(word.value) &&
                        parseSequence(word.value)?.let { pinyinToChars(it) == null } != false
                    ) {
                        " "
                    } else {
                        word.value
                    }
                }
            }
        }
    }

    private fun stripTonedLatin(text: String): String =
        PinyinStripper.LATIN_RUN.replace(text) { match ->
            if (hasToneHint(match.value)) " " else match.value
        }

    private fun hasToneHint(text: String): Boolean =
        text.any { it in PinyinStripper.TONE_MARKS } || NUMERIC_TONE.containsMatchIn(text)

    private fun parseSequence(raw: String): List<PinyinSyllable>? {
        val chunks = raw.split(Regex("[\\s'’-]+")).filter { it.isNotEmpty() }
        if (chunks.isEmpty()) return null
        val result = ArrayList<PinyinSyllable>()
        for (chunk in chunks) {
            val syllables = segmentChunk(chunk) ?: return null
            result += syllables
        }
        return result
    }

    private fun segmentChunk(chunk: String): List<PinyinSyllable>? {
        val normalized = normalizeChunk(chunk) ?: return null
        val length = normalized.text.length
        if (length == 0) return null

        val best = arrayOfNulls<List<PinyinSyllable>>(length + 1)
        best[length] = emptyList()

        for (start in length - 1 downTo 0) {
            var selected: List<PinyinSyllable>? = null
            for (size in 1..minOf(7, length - start)) {
                val end = start + size
                val base = canonicalBase(normalized.text.substring(start, end))
                if (base !in syllables) continue

                val tones = normalized.tones.copyOfRange(start, end)
                val nonZero = tones.filter { it != 0 }.distinct()
                if (nonZero.size > 1) continue

                val tail = best[end] ?: continue
                val candidate = listOf(PinyinSyllable(base, nonZero.firstOrNull() ?: 0)) + tail
                val old = selected
                if (old == null || candidate.size < old.size) {
                    selected = candidate
                }
            }
            best[start] = selected
        }
        return best[0]
    }

    private class NormalizedPinyin(val text: String, val tones: IntArray)

    private fun normalizeChunk(chunk: String): NormalizedPinyin? {
        val text = StringBuilder(chunk.length)
        val tones = ArrayList<Int>(chunk.length)
        for (ch in chunk.lowercase()) {
            if (ch in '0'..'5') {
                if (text.isEmpty()) return null
                val previous = tones.last()
                if (previous != 0 && previous != (ch - '0').let { if (it == 0) 5 else it }) return null
                if (previous == 0) {
                    tones[tones.size - 1] = if (ch == '0') 5 else ch - '0'
                }
                continue
            }
            val normalized = normalizeChar(ch) ?: return null
            if (text.isNotEmpty() && tones.last() != 0 && normalized.second != 0) return null
            text.append(normalized.first)
            tones += normalized.second
        }
        if (text.isEmpty()) return null
        return NormalizedPinyin(text.toString(), tones.toIntArray())
    }

    private fun normalizeChar(ch: Char): Pair<Char, Int>? = when (ch) {
        'ā' -> 'a' to 1
        'á' -> 'a' to 2
        'ǎ' -> 'a' to 3
        'à' -> 'a' to 4
        'ē' -> 'e' to 1
        'é' -> 'e' to 2
        'ě' -> 'e' to 3
        'è' -> 'e' to 4
        'ī' -> 'i' to 1
        'í' -> 'i' to 2
        'ǐ' -> 'i' to 3
        'ì' -> 'i' to 4
        'ō' -> 'o' to 1
        'ó' -> 'o' to 2
        'ǒ' -> 'o' to 3
        'ò' -> 'o' to 4
        'ū' -> 'u' to 1
        'ú' -> 'u' to 2
        'ǔ' -> 'u' to 3
        'ù' -> 'u' to 4
        'ǖ' -> 'ü' to 1
        'ǘ' -> 'ü' to 2
        'ǚ' -> 'ü' to 3
        'ǜ' -> 'ü' to 4
        'ü' -> 'ü' to 0
        'ń' -> 'n' to 2
        'ň' -> 'n' to 3
        'ǹ' -> 'n' to 4
        in 'a'..'z' -> ch to 0
        else -> null
    }

    private fun canonicalBase(raw: String): String {
        val base = if ('ü' in raw) raw.replace('ü', 'v') else raw
        return when {
            base == "v" -> "yu"
            base.length >= 2 && base[0] in "jqxyv" && base[1] == 'v' ->
                base[0] + "u" + base.substring(2)
            base.startsWith("v") -> "yu" + base.substring(1)
            else -> base
        }
    }

    private fun pinyinToChars(list: List<PinyinSyllable>): String? {
        if (list.isEmpty()) return null
        val phraseKey = list.joinToString("") {
            val tone = if (it.tone == 0) 5 else it.tone
            "${it.base}$tone"
        }
        // 优先用词组表拿到发音正确的汉字串，再逐字拆开，
        // 这样既保留 北京/希望 这类正确字，又能按音节一个一个读
        val hanzi = if (exactPhrases[phraseKey]?.length == list.size) {
            exactPhrases.getValue(phraseKey)
        } else {
            buildString(list.size) {
                for (item in list) {
                    val ch = charFor(item) ?: run {
                        LogUtils.w(TAG, "拼音 ${item.base}${item.tone} 没有可用汉字映射")
                        return null
                    }
                    append(ch)
                }
            }
        }
        return hanzi.toList().joinToString("，")
    }

    private fun charFor(item: PinyinSyllable): Char? {
        val tone = if (item.tone == 0) 5 else item.tone
        return exactChars["${item.base}$tone"] ?: tonelessChars[item.base]
    }

    private const val ANNOTATION_GAP =
        "”“‟\"'’‘「」『』〈〉《》（）()，。、：；！？,.:;!?…—·~-"

    /**
     * 括号前的引号、逗号都会挡住"这是注释"的判断："买单” (mǎi dān) 夹了 ”，
     * “服务员，买单” (fú wù yuán, mǎi dān) 连汉字都被逗号断开，
     * 一碰不到汉字就被当独立拼音转成同音字，朗读时多念一遍。
     * 所以往前数汉字时，引号和标点直接跨过，碰到英文或句首才停。
     */
    private fun countHanziBefore(text: String, beforeIndex: Int): Int {
        var index = beforeIndex - 1
        var count = 0
        while (index >= 0) {
            val ch = text[index]
            when {
                isChineseChar(ch) -> count++
                ch.isWhitespace() || ch in ANNOTATION_GAP -> Unit
                else -> return count
            }
            index--
        }
        return count
    }

    private fun isChineseChar(ch: Char): Boolean {
        val code = ch.code
        return code in 0x3400..0x4DBF || code in 0x4E00..0x9FFF
    }
}
