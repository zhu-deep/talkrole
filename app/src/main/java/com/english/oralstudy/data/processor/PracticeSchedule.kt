package com.english.oralstudy.data.processor

import com.english.oralstudy.data.local.entity.Chunk
import com.english.oralstudy.data.local.entity.Lesson

/**
 * 一句练习内容，带上它在所选范围里的位置，用于「第X课 · 5/12句」这种进度显示。
 * lessonOrdinal / indexInLesson 都从 1 开始；位置按练习顺序算，不依赖数据库 ID，
 * 这样课文重解析、ID 全换之后仍能看懂进度。
 */
data class PracticeSentence(
    val text: String,
    val lessonOrdinal: Int,
    val indexInLesson: Int,
    val lessonTotal: Int
)

data class PracticeUnit(
    val startSentence: Int,
    val endSentenceExclusive: Int
) {
    val sentenceCount: Int get() = endSentenceExclusive - startSentence
}

/**
 * 选中范围的顺序练习清单：课文按文档顺序、正文按块顺序，句子按标点切开。
 * 相邻块有 100 字重叠，拼接时先裁掉重叠部分，保证同一句不会练两遍。
 */
class PracticeSchedule(
    val sentences: List<PracticeSentence>,
    val outline: List<String>
) {
    val units: List<PracticeUnit> = buildUnits(sentences)

    val total: Int get() = sentences.size

    val totalChars: Int get() = sentences.sumOf { it.text.length }

    fun fullText(): String = sentences.joinToString("\n") { it.text }

    /**
     * 回复里连续覆盖到的最后一个练习点，用来推进书签。
     * 必须从窗口第一点开始按顺序连续覆盖：只讲了第二点、没讲第一点时不算，
     * 这样模型不能跳过中间内容直接推进。先比整句，再比回复里的引号关键词，最后比实词。
     */
    fun lastCoveredIndex(reply: String, from: Int, until: Int, chinese: Boolean = false): Int? {
        if (reply.isBlank()) return null
        val replyWords = if (chinese) emptySet() else contentWords(reply).toSet()
        val replyNorm = if (chinese) normalizeChineseForMatch(reply) else normalizeForMatch(reply)
        val quotes = quotedSegments(reply)
            .map { if (chinese) normalizeChineseForMatch(it) else normalizeForMatch(it) }
            .filter {
                it.length >= if (chinese) MIN_CHINESE_COVER_MATCH_CHARS else MIN_COVER_MATCH_CHARS
            }
        var last: Int? = null
        val end = until.coerceAtMost(sentences.size)
        for (index in from.coerceAtLeast(0) until end) {
            val covered = if (chinese) {
                coversChinese(sentences[index].text, replyNorm, quotes)
            } else {
                covers(sentences[index].text, replyNorm, replyWords, quotes)
            }
            if (covered) {
                last = index
            } else {
                break
            }
        }
        return last
    }

    /**
     * 用户这一句是否至少碰到了当前批次的某个点：英文命中 2 个实词，中文命中 2 个二字组。
     * 用于决定能不能把下一批材料交给模型，避免答非所问时模型提前讲下一批。
     */
    fun mentionsBatch(
        reply: String,
        from: Int,
        until: Int,
        chinese: Boolean,
        minHits: Int = 2
    ): Boolean {
        if (reply.isBlank()) return false
        val end = until.coerceAtMost(sentences.size)
        if (chinese) {
            val replyBigrams = normalizeChineseForMatch(reply).windowed(2).toSet()
            if (replyBigrams.isEmpty()) return false
            return (from.coerceAtLeast(0) until end).any { index ->
                normalizeChineseForMatch(sentences[index].text)
                    .windowed(2)
                    .toSet()
                    .count { it in replyBigrams } >= minHits
            }
        }
        val replyWords = contentWords(reply).toSet()
        if (replyWords.isEmpty()) return false
        return (from.coerceAtLeast(0) until end).any { index ->
            contentWords(sentences[index].text).count { it in replyWords } >= minHits
        }
    }

    /**
     * 某个练习点是否被回复覆盖：短句要求整句出现，长句优先认引号里的关键词，
     * 没有引号时按实词命中率判断。门槛偏严，宁可重试一轮，也不让书签跳过内容。
     */
    fun covers(reply: String, index: Int, chinese: Boolean = false): Boolean {
        val sentence = sentences.getOrNull(index) ?: return true
        val quotes = quotedSegments(reply)
            .map { if (chinese) normalizeChineseForMatch(it) else normalizeForMatch(it) }
            .filter {
                it.length >= if (chinese) MIN_CHINESE_COVER_MATCH_CHARS else MIN_COVER_MATCH_CHARS
            }
        return if (chinese) {
            coversChinese(sentence.text, normalizeChineseForMatch(reply), quotes)
        } else {
            covers(
                sentence.text,
                normalizeForMatch(reply),
                contentWords(reply).toSet(),
                quotes
            )
        }
    }

    private fun covers(
        sentenceText: String,
        replyNorm: String,
        replyWords: Set<String>,
        quotes: List<String>
    ): Boolean {
        val needle = normalizeForMatch(sentenceText)
        if (needle.isEmpty()) return true
        if (needle.length < MIN_COVER_MATCH_CHARS) return replyNorm.contains(needle)
        if (replyNorm.contains(needle)) return true
        if (quotes.any { quote -> needle.contains(quote) || quote.contains(needle) }) return true
        val words = contentWords(sentenceText)
        if (words.isEmpty()) return false
        val hits = words.count { it in replyWords }
        // 词汇点是词表不是句子，模型举例时通常只用到其中几个词，按整表要求会一直判为未覆盖
        val requiredHits = if (sentenceText.startsWith(VOCAB_PREFIX)) {
            1
        } else when {
            words.size <= 2 -> words.size
            words.size == 3 -> 3
            words.size == 4 -> 3
            else -> maxOf(3, (words.size * COVER_MATCH_PERCENT + 99) / 100)
        }
        return hits >= requiredHits
    }

    /**
     * 中文覆盖判断：中文没有空格，不能按实词数命中，改用二元词组重叠率。
     * 短句仍要求整句出现；长句优先认引号里的关键词，没有引号时按连续二字组命中率判断。
     */
    private fun coversChinese(
        sentenceText: String,
        replyNorm: String,
        quotes: List<String>
    ): Boolean {
        val needle = normalizeChineseForMatch(sentenceText)
        if (needle.isEmpty()) return true
        if (needle.length < MIN_CHINESE_COVER_MATCH_CHARS) return replyNorm.contains(needle)
        if (replyNorm.contains(needle)) return true
        if (quotes.any { quote -> needle.contains(quote) || quote.contains(needle) }) return true
        if (needle.length < 4) return false
        val bigrams = needle.windowed(2).toSet()
        val hits = bigrams.count { replyNorm.contains(it) }
        val required = maxOf(2, (bigrams.size * CHINESE_COVER_MATCH_PERCENT + 99) / 100)
        return hits >= required
    }
}

private fun buildUnits(sentences: List<PracticeSentence>): List<PracticeUnit> {
    val units = mutableListOf<PracticeUnit>()
    var start = 0
    while (start < sentences.size) {
        val lessonOrdinal = sentences[start].lessonOrdinal
        var end = start + 1
        var chars = sentences[start].text.length
        while (end < sentences.size &&
            sentences[end].lessonOrdinal == lessonOrdinal &&
            end - start < PracticeScheduleBuilder.UNIT_MAX_SENTENCES &&
            chars + 1 + sentences[end].text.length <= PracticeScheduleBuilder.UNIT_CHARS
        ) {
            chars += 1 + sentences[end].text.length
            end++
        }
        units.add(PracticeUnit(start, end))
        start = end
    }
    return units
}

private const val MIN_COVER_MATCH_CHARS = 8
private const val COVER_MATCH_PERCENT = 55
private const val MIN_CHINESE_COVER_MATCH_CHARS = 2
private const val CHINESE_COVER_MATCH_PERCENT = 55

private val COVER_STOP_WORDS = setOf(
    "the", "and", "that", "this", "these", "those", "with", "from", "into", "then",
    "than", "they", "them", "their", "there", "here", "what", "when", "where", "which",
    "while", "your", "you", "his", "her", "she", "him", "its", "our", "are", "was",
    "were", "have", "has", "had", "not", "but", "for", "all", "can", "will", "would",
    "should", "could", "about", "after", "before", "over", "under", "again", "just",
    "some", "any", "each", "other", "more", "most", "very", "also", "only", "out",
    "off", "up", "down", "on", "in", "at", "to", "of", "a", "an", "is", "it", "he",
    "i", "we", "do", "does", "did", "be", "been", "being", "as", "by", "or", "if",
    "so", "no", "yes", "how", "why", "who", "vocabulary", "vocab"
)

private fun normalizeForMatch(text: String): String = buildString {
    text.lowercase().forEach { if (it.isLetterOrDigit()) append(it) }
}

private fun normalizeChineseForMatch(text: String): String = buildString {
    text.forEach { if (it.isCjk() || it.isDigit()) append(it) }
}

private fun contentWords(text: String): List<String> =
    Regex("[A-Za-z][A-Za-z'’-]*")
        .findAll(text.lowercase())
        .map { it.value.trim('\'', '-', '’') }
        .filter { it.length >= 3 && it !in COVER_STOP_WORDS }
        .map { stemWord(it) }
        .toList()

/**
 * 极简英文词形还原：只处理 -s/-es/-ing/-ed 这些课文里最常见的变形，
 * 让 "flushes" 能对上 "flushing"、"wearing" 能对上 "wear"。
 * 不规则变形（wore/worn）不处理，仍按原文匹配兜底。
 */
private fun stemWord(word: String): String {
    if (word.length <= 3) return word
    if (word.endsWith("ies") && word.length > 4) return word.dropLast(3) + "y"
    if (word.endsWith("es") && word.length > 4) {
        val base = word.dropLast(2)
        val endsWithSibilant = base.endsWith("s") || base.endsWith("x") || base.endsWith("z") ||
            base.endsWith("ch") || base.endsWith("sh")
        if (endsWithSibilant) return base
        return word.dropLast(1)
    }
    if (word.endsWith("s") && !word.endsWith("ss") && !word.endsWith("us") && !word.endsWith("is")) {
        return word.dropLast(1)
    }
    if (word.endsWith("ing") && word.length > 5) return dropDoubledLetter(word.dropLast(3))
    if (word.endsWith("ed") && word.length > 4) return dropDoubledLetter(word.dropLast(2))
    return word
}

/** putting -> putt -> put；running -> runn -> run */
private fun dropDoubledLetter(stem: String): String {
    if (stem.length >= 3 && stem[stem.length - 1] == stem[stem.length - 2] &&
        stem.last() !in "lsz"
    ) {
        return stem.dropLast(1)
    }
    return stem
}

private fun quotedSegments(text: String): List<String> =
    Regex("[\"“]([^\"”]{2,})[\"”]")
        .findAll(text)
        .map { it.groupValues[1] }
        .toList()

object PracticeScheduleBuilder {

    const val UNIT_CHARS = 700
    const val UNIT_MAX_SENTENCES = 10

    fun build(
        lessons: List<Lesson>,
        chunks: List<Chunk>,
        selectedLessonIds: Set<Long>,
        mergeFragments: Boolean = false
    ): PracticeSchedule {
        val selected = lessons
            .filter { selectedLessonIds.isEmpty() || it.id in selectedLessonIds }
            .sortedBy { it.orderIndex }
        if (selected.isEmpty()) return PracticeSchedule(emptyList(), emptyList())

        val chunksByLesson = chunks.groupBy { it.lessonId }
        val sentences = mutableListOf<PracticeSentence>()
        val outline = mutableListOf<String>()

        selected.forEach { lesson ->
            val lessonChunks = chunksByLesson[lesson.id]
                ?.sortedBy { it.orderIndex }
                ?.map { it.content }
                ?: emptyList()
            // 块开头常带课文标题行（Chapter 6.  Making a bed.），标题不是练习句，先去掉
            val text = stripLeadingTitle(mergeChunkTexts(lessonChunks), lesson.title)
            if (text.isBlank()) return@forEach

            val rawSentences = splitSentences(text)
            val lessonSentences = if (mergeFragments) mergePracticePoints(rawSentences) else rawSentences
            if (lessonSentences.isEmpty()) return@forEach

            outline.add(lesson.title)
            val ordinal = outline.size
            lessonSentences.forEachIndexed { sentenceIndex, sentence ->
                sentences.add(
                    PracticeSentence(
                        text = sentence,
                        lessonOrdinal = ordinal,
                        indexInLesson = sentenceIndex + 1,
                        lessonTotal = lessonSentences.size
                    )
                )
            }
        }
        return PracticeSchedule(sentences, outline)
    }

    /** 去掉块文本开头的课文标题行。标题行可能多结尾句点、与课名空格不同，按字母数字比较 */
    private fun stripLeadingTitle(text: String, title: String): String {
        val target = normalizeForMatch(title)
        if (target.isEmpty()) return text
        var start = 0
        while (true) {
            while (start < text.length && text[start].isWhitespace()) start++
            if (start >= text.length) break
            val lineEnd = text.indexOf('\n', start).let { if (it < 0) text.length else it }
            if (normalizeForMatch(text.substring(start, lineEnd)) != target) break
            start = if (lineEnd < text.length) lineEnd + 1 else text.length
        }
        return text.substring(start)
    }

    /** 拼接同课文的块：后一块开头若与前一块结尾重叠（导入时为检索留的 100 字），裁掉再拼 */
    private fun mergeChunkTexts(texts: List<String>): String {
        if (texts.isEmpty()) return ""
        val merged = StringBuilder(texts.first())
        for (index in 1 until texts.size) {
            val previous = merged.toString()
            val next = texts[index]
            val maxOverlap = minOf(100, previous.length, next.length)
            var overlap = 0
            for (length in maxOverlap downTo 1) {
                if (previous.regionMatches(previous.length - length, next, 0, length)) {
                    overlap = length
                    break
                }
            }
            merged.append(if (overlap > 0) next.substring(overlap) else next)
        }
        return merged.toString()
    }

    /**
     * 英文教材常把一句话拆成多行，词表也一行一个词（A bra. / Some socks.）。
     * 这些碎片单独当练习点会让 AI 只概括、进度却逐条计数，所以先把它们并成完整意思：
     * - 连续短碎片、A/An/Or/And/Some/You 开头的列表项并到同一个点；
     * - 括号里的词表、中文注释提取成单独的 Vocabulary 点，不混进口语句子；
     * - 纯注释行（没有英文词）直接丢掉，不占进度。
     */
    private fun mergePracticePoints(sentences: List<String>): List<String> {
        val points = mutableListOf<String>()
        val current = StringBuilder()
        var hasCurrent = false

        fun finish() {
            if (!hasCurrent) return
            var text = current.toString().trim().trimEnd(',', ';', ' ')
            if (text.isNotEmpty()) {
                if (text.last().isLetterOrDigit()) text += "."
                points.add(text)
            }
            current.setLength(0)
            hasCurrent = false
        }

        fun start(text: String) {
            finish()
            current.append(text.trim())
            hasCurrent = true
        }

        fun append(text: String) {
            val clean = text.trim().trimEnd('.', '!', '?', ',', ';')
            if (clean.isEmpty()) return
            val addition = clean.replaceFirstChar { if (it.isUpperCase()) it.lowercaseChar() else it }
            if (!hasCurrent) {
                current.append(addition)
                hasCurrent = true
                return
            }
            while (current.isNotEmpty() &&
                current.last() in charArrayOf('.', '!', '?', ',', ';', ' ')
            ) {
                current.setLength(current.length - 1)
            }
            if (current.length + addition.length + 2 > MAX_POINT_CHARS) finish()
            if (!hasCurrent) {
                current.append(addition)
                hasCurrent = true
            } else {
                current.append(", ").append(addition)
            }
        }

        sentences.forEach { raw ->
            val text = raw.trim()
            if (text.isEmpty()) return@forEach
            val terms = vocabularyTerms(text)
            if (terms.isNotEmpty()) {
                if (hasCurrent && current.startsWith(VOCAB_PREFIX) &&
                    current.length + terms.joinToString(", ").length < MAX_POINT_CHARS
                ) {
                    current.append(", ").append(terms.joinToString(", "))
                } else {
                    start(VOCAB_PREFIX + terms.joinToString(", "))
                }
                return@forEach
            }
            if (isGlossLine(text)) return@forEach
            if (hasCurrent && current.startsWith(VOCAB_PREFIX)) {
                start(text)
            } else if (isListFragment(text)) {
                append(text)
            } else {
                start(text)
            }
        }
        finish()
        return points
    }

    private fun isListFragment(text: String): Boolean {
        val clean = text.trim().trimEnd('.', '!', '?', ' ')
        val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return false
        if (words.size <= 2) return true
        return words.first().lowercase() in LIST_FRAGMENT_STARTERS
    }

    private fun isGlossLine(text: String): Boolean {
        if (text.any { it.isCjk() }) return true
        return text.startsWith("(") && text.trimEnd().endsWith(")")
    }

    private fun vocabularyTerms(text: String): List<String> {
        if (!isGlossLine(text)) return emptyList()
        val cleaned = text
            .replace(Regex("[\\u3400-\\u9fff]"), " ")
            .replace(Regex("[()]"), " ")
            .replace(Regex("\\s{2,}"), "\n")
        return cleaned
            .split(Regex("[/\\n,;]+"))
            .flatMap { segment ->
                Regex("[A-Za-z][A-Za-z'’-]*").findAll(segment).map { it.value }.toList()
            }
            .map { it.trim('\'', '-', '’') }
            .filter { it.length >= 2 && it.lowercase() !in VOCAB_STOP_WORDS }
            .distinctBy { it.lowercase() }
            .take(12)
    }

    /**
     * 按句末标点和换行切句，保留标点本身。
     * 英文句点后面必须是空白、结尾或右引号才算断句，避免把 3.14 这类小数点切开；
     * 中文句末标点直接断句。断句后紧跟的右引号/右括号并回本句，引号里的句子不会被拆散；
     * 中文省略号 …… 连续出现时只在最后一处断一次。
     */
    private fun splitSentences(text: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var pending = false

        fun flush() {
            val sentence = current.toString().trim()
            if (sentence.isNotEmpty()) result.add(sentence)
            current.setLength(0)
            pending = false
        }

        for (i in text.indices) {
            val c = text[i]
            if (pending && c !in CLOSING_PUNCTUATION) flush()
            current.append(c)
            if (pending) continue
            val next = text.getOrNull(i + 1)
            val boundary = when (c) {
                '\n' -> true
                '。', '！', '？' -> true
                '…' -> next != '…'
                '.', '!', '?' -> next == null || next.isWhitespace() || next in CLOSING_PUNCTUATION
                else -> false
            }
            if (boundary) pending = true
        }
        flush()
        return result
    }
}

private val CLOSING_PUNCTUATION = setOf(
    '"', '\'', '”', '’', '」', '』', '）', ')', '】', ']', '》', '〉', '}'
)

private const val MAX_POINT_CHARS = 220
private const val VOCAB_PREFIX = "Vocabulary: "

private val LIST_FRAGMENT_STARTERS = setOf("a", "an", "or", "and", "some", "you")

private val VOCAB_STOP_WORDS = setOf(
    "a", "an", "the", "and", "or", "of", "to", "in", "on", "at", "for", "with",
    "what", "you", "your", "do", "does", "is", "are", "it", "this", "that",
    "these", "those", "some", "any", "he", "she", "his", "her", "they", "them"
)

private fun Char.isCjk(): Boolean =
    this in '\u3400'..'\u4dbf' || this in '\u4e00'..'\u9fff'
