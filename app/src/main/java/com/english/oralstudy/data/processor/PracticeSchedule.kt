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
     * 回复里实际引用到的最后一句，用来推进书签。
     * 大段落一次注入很多句，但 AI 每轮只带几句；按块尾提交会跳过没练的内容，
     * 所以只认回复里原句出现过的那部分，没引用到就原地不动。
     * 归一化时只留字母和数字，标点、大小写、空白都不影响匹配。
     */
    fun lastQuotedIndex(reply: String, from: Int, until: Int): Int? {
        if (reply.isBlank()) return null
        val haystack = normalizeForMatch(reply)
        val end = until.coerceAtMost(sentences.size)
        for (index in (end - 1) downTo from.coerceAtLeast(0)) {
            val needle = normalizeForMatch(sentences[index].text)
            // 太短的句子（Yes. / 好的。）容易在回复里碰巧命中，跳过不算练过
            if (needle.length < MIN_QUOTE_MATCH_CHARS) continue
            if (haystack.contains(needle)) return index
        }
        return null
    }

    /**
     * 回复是否原样引用了某一句：书签只在这个前提下才前进，
     * 防止模型从段落后面的章节开头起练、却把中间的句子记成练过。
     * 太短的句子无法可靠匹配，按放行处理，避免书签永久卡住。
     */
    fun quotes(reply: String, index: Int): Boolean {
        val sentence = sentences.getOrNull(index) ?: return true
        val needle = normalizeForMatch(sentence.text)
        if (needle.length < MIN_QUOTE_MATCH_CHARS) return true
        return normalizeForMatch(reply).contains(needle)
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

private const val MIN_QUOTE_MATCH_CHARS = 8

private fun normalizeForMatch(text: String): String = buildString {
    text.lowercase().forEach { if (it.isLetterOrDigit()) append(it) }
}

object PracticeScheduleBuilder {

    const val UNIT_CHARS = 700
    const val UNIT_MAX_SENTENCES = 10

    fun build(
        lessons: List<Lesson>,
        chunks: List<Chunk>,
        selectedLessonIds: Set<Long>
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

            val lessonSentences = splitSentences(text)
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
