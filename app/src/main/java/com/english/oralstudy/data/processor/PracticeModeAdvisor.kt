package com.english.oralstudy.data.processor

/**
 * 根据课文样本推荐练习目标。
 *
 * 只给推荐，不自动切换：文体判断是启发式，短文本、词表、混合材料都可能误判，
 * 最终仍由用户选择。返回 null 表示没有足够把握，不显示推荐。
 */
object PracticeModeAdvisor {

    const val CONVERSATION = "conversation"
    const val DISCUSS = "discuss"

    private const val SAMPLE_CHARS = 30_000
    private const val MIN_SPEAKER_LINES = 4
    private const val MIN_SPEAKER_RATIO = 0.25f

    /** 形如「A: Hello」「小明：你好」，标签只允许文字、空格和常见姓名符号 */
    private val speakerLine =
        Regex("""^\s*([\p{L}][\p{L} .'’\-]{0,19})\s*[:：]\s*(\S.*)$""")

    private val ignoredLabels = setOf(
        "chapter", "unit", "lesson", "part", "section", "module", "book",
        "http", "https", "www", "note", "example"
    )

    fun recommend(text: String): String? {
        val lines = text.take(SAMPLE_CHARS)
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.size < 3) return null

        val speakers = lines.mapNotNull { speakerOf(it) }
        val distinctSpeakers = speakers.map { it.lowercase() }.distinct().size
        val speakerRatio = speakers.size.toFloat() / lines.size
        if (speakers.size >= MIN_SPEAKER_LINES &&
            distinctSpeakers >= 2 &&
            speakerRatio >= MIN_SPEAKER_RATIO
        ) {
            return CONVERSATION
        }

        // 没有对话标签时，长行或「够长且带句末标点」的行占一半以上，才当作文章推荐；
        // 词表、短句列表这类材料保持不推荐，避免把「讨论课文」硬塞给用户
        val proseLines = lines.count { line ->
            line.length >= 40 || (line.length >= 20 && line.last() in ".!?。！？")
        }
        if (proseLines.toFloat() / lines.size >= 0.5f) {
            return DISCUSS
        }
        return null
    }

    private fun speakerOf(line: String): String? {
        val match = speakerLine.matchEntire(line) ?: return null
        val label = match.groupValues[1].trim()
        val rest = match.groupValues[2].trim()
        if (rest.startsWith("/")) return null
        if (label.any { it.isDigit() }) return null
        if (label.length > 20) return null
        val normalized = label.lowercase()
        if (normalized in ignoredLabels) return null
        if (normalized.startsWith("chapter ") || normalized.startsWith("unit ") ||
            normalized.startsWith("lesson ") || normalized.startsWith("part ") ||
            normalized.startsWith("section ") || normalized.startsWith("module ")
        ) {
            return null
        }
        return label
    }
}
