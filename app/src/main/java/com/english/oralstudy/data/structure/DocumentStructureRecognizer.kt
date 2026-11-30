package com.english.oralstudy.data.structure

import com.english.oralstudy.Constants
import java.util.regex.Pattern

/**
 * 文档结构识别器
 * 按层级优先级匹配标题，分组切分 Lesson
 */
object DocumentStructureRecognizer {

    private val patternLevel1 = Pattern.compile(Constants.TITLE_PATTERN_LEVEL_1)
    private val patternLevel2 = Pattern.compile(Constants.TITLE_PATTERN_LEVEL_2)
    private val patternLevel3 = Pattern.compile(Constants.TITLE_PATTERN_LEVEL_3)

    /** 标题里的编号数字（用于排序）：英文 "Unit 12" 取 12 */
    private val arabicNumberPattern =
        Pattern.compile("(?i)(?:unit|lesson|chapter|module|part|section|topic|starter)\\s*(\\d+)")

    /** 中文编号："第12单元" 取 12 */
    private val chineseNumberPattern =
        Pattern.compile("第\\s*([\\d一二三四五六七八九十百零两]+)\\s*(?:单元|课|章|节|模块)")

    /**
     * 识别文档结构，返回 Lesson 列表
     * @param content 文档全文
     * @param fileName 文件名（用于无标题时的默认标题）
     * @return Lesson 结构列表
     */
    fun recognize(content: String, fileName: String): List<LessonStructure> {
        val lines = content.split("\n")
        val titleMatches = mutableListOf<TitleMatch>()

        // 扫描所有行，匹配标题
        for ((index, line) in lines.withIndex()) {
            val trimmedLine = line.trim()
            if (trimmedLine.isBlank()) continue

            val match = matchTitle(trimmedLine)
            if (match != null) {
                // 计算该行在全文中的起始位置
                val startOffset = lines.take(index).sumOf { it.length + 1 }
                titleMatches.add(
                    TitleMatch(
                        title = match.title,
                        level = match.level,
                        lineNumber = index,
                        startOffset = startOffset
                    )
                )
            }
        }

        // 如果没有匹配到任何标题，整篇视为一个 Lesson
        if (titleMatches.isEmpty()) {
            return listOf(
                LessonStructure(
                    title = fileName,
                    level = "lesson",
                    orderIndex = 0,
                    startOffset = 0,
                    endOffset = content.length,
                    textContent = content
                )
            )
        }

        // 确定切分粒度：如果同时有 module 和 unit 级，以 unit 级为切分粒度
        val hasLevel1 = titleMatches.any { it.level == "module" }
        val hasLevel2 = titleMatches.any { it.level == "unit" }

        val splitLevel = when {
            hasLevel1 && hasLevel2 -> "unit"
            hasLevel1 -> "module"
            hasLevel2 -> "unit"
            else -> titleMatches.first().level
        }

        // 按切分粒度分组
        val filteredMatches = titleMatches.filter { it.level == splitLevel || isHigherLevel(it.level, splitLevel) }

        // 构建 Lesson 结构
        val lessons = mutableListOf<LessonStructure>()
        for ((index, match) in filteredMatches.withIndex()) {
            val nextMatch = filteredMatches.getOrNull(index + 1)
            val startOffset = match.startOffset
            val endOffset = nextMatch?.startOffset ?: content.length

            val textContent = content.substring(startOffset, endOffset).trim()

            lessons.add(
                LessonStructure(
                    title = match.title,
                    level = splitLevel,
                    orderIndex = index,
                    startOffset = startOffset,
                    endOffset = endOffset,
                    textContent = textContent
                )
            )
        }

        // 按标题里的编号数字排序（Unit 2 排在 Unit 10 前面），没有编号的按原文出现顺序排在后面。
        // 切分边界仍然按文档位置算，这里只调整展示顺序，正文不会被切错
        val ordered = lessons.withIndex()
            .sortedWith(compareBy({ lessonNumber(it.value.title) ?: Int.MAX_VALUE }, { it.index }))
            .map { it.value }

        return ordered.mapIndexed { index, lesson -> lesson.copy(orderIndex = index) }
    }

    /**
     * 匹配标题
     * 三个优先级都用整行匹配（matches），命中的整行就是标题文本
     * @return TitleMatch 或 null
     */
    private fun matchTitle(line: String): TitleMatch? {
        if (!isPlausibleTitleLine(line)) return null

        // 以 module/unit/lesson/chapter/topic + 数字 开头且整行匹配，就是标题。
        // 标题末尾的句号（"Lesson 1 Waking up."）属于标题的一部分，统一去掉再展示
        if (patternLevel1.matcher(line).matches()) {
            return TitleMatch(title = stripTrailingDot(line), level = "module", lineNumber = 0, startOffset = 0)
        }
        if (patternLevel2.matcher(line).matches()) {
            return TitleMatch(title = stripTrailingDot(line), level = "unit", lineNumber = 0, startOffset = 0)
        }
        if (patternLevel3.matcher(line).matches()) {
            return TitleMatch(title = stripTrailingDot(line), level = "topic", lineNumber = 0, startOffset = 0)
        }

        return null
    }

    private fun stripTrailingDot(line: String): String =
        if (line.endsWith(".")) line.dropLast(1).trimEnd() else line

    /**
     * 这行像不像标题行：太长的是正文段落；以逗号/分号/中文句读收尾的是句子而不是标题。
     * 注意：英文句号收尾不能排除——"Lesson 1 Waking up." 这类标题就以句号结尾
     */
    private fun isPlausibleTitleLine(line: String): Boolean {
        if (line.length > Constants.TITLE_MAX_LINE_LENGTH) return false
        if (line.endsWith("。") || line.endsWith("！") || line.endsWith("？") ||
            line.endsWith("，") || line.endsWith("、") || line.endsWith("；") ||
            line.endsWith(",") || line.endsWith(";")
        ) return false
        return true
    }

    /**
     * 判断 level 是否高于 targetLevel
     */
    private fun isHigherLevel(level: String, targetLevel: String): Boolean {
        val levelOrder = mapOf("module" to 1, "unit" to 2, "lesson" to 3, "topic" to 4)
        return (levelOrder[level] ?: 99) < (levelOrder[targetLevel] ?: 99)
    }

    /** 从标题取编号；取不到返回 null */
    private fun lessonNumber(title: String): Int? {
        arabicNumberPattern.matcher(title).let { if (it.find()) return it.group(1)?.toIntOrNull() }
        chineseNumberPattern.matcher(title).let { if (it.find()) return it.group(1)?.let(::chineseToNumber) }
        return null
    }

    /** 中文数字转阿拉伯数字："十二"=12、"一百零三"=103 */
    private fun chineseToNumber(text: String): Int? {
        text.toIntOrNull()?.let { return it }
        val digits = mapOf(
            '零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3,
            '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9
        )
        var total = 0
        var current = -1
        for (c in text) {
            when (c) {
                '百' -> { total += (if (current <= 0) 1 else current) * 100; current = -1 }
                '十' -> { total += (if (current <= 0) 1 else current) * 10; current = -1 }
                else -> current = digits[c] ?: return null
            }
        }
        if (total == 0 && current <= 0) return null
        return total + current.coerceAtLeast(0)
    }
}

/**
 * 标题匹配结果
 */
data class TitleMatch(
    val title: String,
    val level: String,
    val lineNumber: Int,
    val startOffset: Int
)

/**
 * Lesson 结构
 */
data class LessonStructure(
    val title: String,
    val level: String,
    val orderIndex: Int,
    val startOffset: Int,
    val endOffset: Int,
    val textContent: String
)
