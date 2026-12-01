package com.english.oralstudy.data.structure

import com.english.oralstudy.Constants
import java.util.Locale
import java.util.regex.Pattern

/**
 * 文档结构识别器
 *
 * 不预设 Unit 一定高于 Lesson：先扫出所有标题行，再按文档自身的证据推断父子关系：
 * 1. 编号路径（1 / 1.1 / 1.1.1）；
 * 2. 包夹关系（Unit → Lesson → Unit，说明 Unit 包含 Lesson）；
 * 3. 数量与编号重置（父级少、子级多；父级换号时子级从 1 重新开始）；
 * 4. 缩进（有则辅助，没有不影响）。
 *
 * 中英文标题映射到同一套类型：单元→unit、课→lesson、章→chapter、节→section、模块→module。
 * 证据不足时保持平铺，不强行嵌套。
 */
object DocumentStructureRecognizer {

    private const val TYPE_HEADING = "heading"

    /** 英文关键词 + 阿拉伯/罗马编号，如 Unit 1、Lesson 1.2、Part IV */
    private val englishHeadingPattern = Pattern.compile(
        "(?i)^\\s*(module|part|section|unit|lesson|chapter|topic|starter)\\s*" +
            "(\\d+(?:\\.\\d+)*|[IVXLCDM]+)\\b(.*)$"
    )

    /** 中文编号，如 第1单元、第十二课、第3节 */
    private val chineseHeadingPattern = Pattern.compile(
        "^\\s*第\\s*([\\d一二三四五六七八九十百零两]+)\\s*(单元|课|章|节|模块)\\s*(.*)$"
    )

    /** 纯编号标题，如 1.1、1.1.1 标题（至少要有一个点，避免把正文序号当标题） */
    private val dottedNumberPattern = Pattern.compile(
        "^\\s*(\\d+(?:\\.\\d+)+)\\s*[、.．)）:：\\-]?\\s*(.*)$"
    )

    /** 中文序号标题，如 一、标题、（一）标题（仅带分隔符的形式） */
    private val chineseNumberedPattern = Pattern.compile(
        "^\\s*([一二三四五六七八九十百零两]+)\\s*[、.．]\\s*(.+)$"
    )

    /** Markdown 标题，如 #、## */
    private val markdownHeadingPattern = Pattern.compile("^\\s*(#{1,6})\\s+(.+)$")

    private val keywordTypePattern =
        Pattern.compile("(?i)\\b(module|part|section|unit|lesson|chapter|topic|starter)\\b")

    private val chineseTypePattern = Pattern.compile("(单元|课|章|节|模块)")

    /**
     * 识别文档结构，返回 Lesson 列表（按原文顺序）。
     * @param content 文档全文
     * @param fileName 文件名（用于无标题时的默认标题）
     */
    fun recognize(content: String, fileName: String): List<LessonStructure> {
        val lines = content.split("\n")
        val headings = mutableListOf<Heading>()

        var lineStart = 0
        for ((index, rawLine) in lines.withIndex()) {
            val startOffset = lineStart
            lineStart += rawLine.length + 1

            val trimmed = rawLine.trim()
            if (trimmed.isBlank()) continue
            val match = matchTitle(trimmed) ?: continue
            headings.add(
                Heading(
                    title = match.title,
                    type = match.type,
                    numberPath = match.numberPath,
                    lineNumber = index,
                    startOffset = startOffset,
                    indent = indentOf(rawLine)
                )
            )
        }

        if (headings.isEmpty()) {
            return listOf(
                LessonStructure(
                    title = fileName,
                    level = "lesson",
                    orderIndex = 0,
                    startOffset = 0,
                    endOffset = content.length,
                    textContent = content,
                    parentIndex = null,
                    depth = 0
                )
            )
        }

        val typeRanks = inferTypeRanks(headings)
        val parents = assignParents(headings, typeRanks)
        val depths = IntArray(headings.size)
        for (i in headings.indices) {
            depths[i] = parents[i]?.let { depths[it] + 1 } ?: 0
        }

        return headings.indices.map { index ->
            val nextStart = headings.getOrNull(index + 1)?.startOffset ?: content.length
            LessonStructure(
                title = headings[index].title,
                level = headings[index].type,
                orderIndex = index,
                startOffset = headings[index].startOffset,
                endOffset = nextStart,
                textContent = content.substring(headings[index].startOffset, nextStart).trim(),
                parentIndex = parents[index],
                depth = depths[index]
            )
        }
    }

    /**
     * 识别一行是不是标题。所有正则都是整行匹配，避免正文里出现 "Unit 1" 被切成假标题。
     */
    private fun matchTitle(line: String): HeadingMatch? {
        if (!isPlausibleTitleLine(line)) return null

        markdownHeadingPattern.matcher(line).let { matcher ->
            if (matcher.matches()) {
                val level = matcher.group(1)?.length ?: 1
                val title = stripTrailingDot(matcher.group(2)?.trim().orEmpty())
                return HeadingMatch(title = title, type = "h$level", numberPath = null)
            }
        }

        englishHeadingPattern.matcher(line).let { matcher ->
            if (matcher.matches()) {
                val type = matcher.group(1)?.lowercase(Locale.ROOT) ?: TYPE_HEADING
                return HeadingMatch(
                    title = stripTrailingDot(line),
                    type = type,
                    numberPath = parseNumberPath(matcher.group(2))
                )
            }
        }

        chineseHeadingPattern.matcher(line).let { matcher ->
            if (matcher.matches()) {
                val number = chineseToNumber(matcher.group(1) ?: "")
                return HeadingMatch(
                    title = stripTrailingDot(line),
                    type = chineseTypeToCanonical(matcher.group(2)),
                    numberPath = number?.let { listOf(it) }
                )
            }
        }

        dottedNumberPattern.matcher(line).let { matcher ->
            if (matcher.matches()) {
                val remainder = matcher.group(2).orEmpty()
                return HeadingMatch(
                    title = stripTrailingDot(line),
                    type = detectTypeIn(remainder),
                    numberPath = parseNumberPath(matcher.group(1))
                )
            }
        }

        chineseNumberedPattern.matcher(line).let { matcher ->
            if (matcher.matches()) {
                val number = chineseToNumber(matcher.group(1) ?: "")
                val remainder = matcher.group(2).orEmpty()
                return HeadingMatch(
                    title = stripTrailingDot(line),
                    type = detectTypeIn(remainder),
                    numberPath = number?.let { listOf(it) }
                )
            }
        }

        return null
    }

    /**
     * 推断标题类型之间的包含关系，返回类型 → 层级（0 为顶层）。
     * 这里只使用文档自身的证据；没有证据的类型都停在 0，最终表现为平铺。
     */
    private fun inferTypeRanks(headings: List<Heading>): Map<String, Int> {
        val types = headings.map { it.type }.distinct()
        if (types.size <= 1) return types.associateWith { 0 }

        val scores = HashMap<Pair<String, String>, Double>()
        fun add(parent: String, child: String, weight: Double) {
            if (parent == child || weight <= 0.0) return
            val key = parent to child
            scores[key] = (scores[key] ?: 0.0) + weight
        }

        val indicesByType = types.associateWith { type ->
            headings.indices.filter { headings[it].type == type }
        }
        val countByType = types.associateWith { indicesByType.getValue(it).size }
        val firstIndex = types.associateWith { type ->
            headings.indexOfFirst { it.type == type }
        }

        for (parent in types) {
            for (child in types) {
                if (parent == child) continue
                val parentIndices = indicesByType.getValue(parent)
                val childIndices = indicesByType.getValue(child)

                // 1) 包夹：A ... B ... A
                var bracket = 0
                for (k in 0 until parentIndices.size - 1) {
                    val from = parentIndices[k]
                    val to = parentIndices[k + 1]
                    if (childIndices.any { it in (from + 1) until to }) bracket++
                }
                add(parent, child, bracket * 2.0)

                // 2) 数量：父级只出现少数几次，子级在其后连续出现
                if (countByType.getValue(parent) < countByType.getValue(child)) {
                    var runs = 0
                    for (k in parentIndices.indices) {
                        val from = parentIndices[k]
                        val to = parentIndices.getOrNull(k + 1) ?: headings.size
                        if (childIndices.any { it in (from + 1) until to }) runs++
                    }
                    if (runs > 0) {
                        val extra = (countByType.getValue(child) - countByType.getValue(parent))
                            .coerceAtMost(4)
                        add(parent, child, 0.5 + 0.5 * extra)
                    }
                }

                // 3) 编号重置：父级换号时，子级编号回到 1
                var resets = 0
                for (k in 0 until parentIndices.size - 1) {
                    val previous = headings[parentIndices[k]]
                    val next = headings[parentIndices[k + 1]]
                    if (!numbersChanged(previous, next)) continue
                    val firstChild = childIndices.firstOrNull {
                        it in (parentIndices[k] + 1) until parentIndices[k + 1]
                    } ?: continue
                    if (headings[firstChild].numberPath?.lastOrNull() == 1) resets++
                }
                add(parent, child, resets * 1.5)

                // 4) 缩进：有缩进时作为弱辅助
                val parentIndents = parentIndices.map { headings[it].indent }
                val childIndents = childIndices.map { headings[it].indent }
                if (parentIndents.any { it > 0 } || childIndents.any { it > 0 }) {
                    val parentMedian = median(parentIndents)
                    val childMedian = median(childIndents)
                    if (childMedian > parentMedian) add(parent, child, 0.5)
                    if (parentMedian > childMedian) add(child, parent, 0.5)
                }
            }
        }

        // 5) 编号深度：B 的编号更深，且多数 B 的编号前缀能对上 A
        for (parent in types) {
            for (child in types) {
                if (parent == child) continue
                val parentPaths = indicesByType.getValue(parent)
                    .mapNotNull { headings[it].numberPath }
                val childPaths = indicesByType.getValue(child)
                    .mapNotNull { headings[it].numberPath }
                if (parentPaths.isEmpty() || childPaths.isEmpty()) continue

                val parentAverageDepth = parentPaths.map { it.size }.average()
                val childAverageDepth = childPaths.map { it.size }.average()
                if (childAverageDepth <= parentAverageDepth + 0.5) continue

                val prefixMatches = childPaths.count { childPath ->
                    parentPaths.any { parentPath ->
                        childPath.size > parentPath.size &&
                            childPath.take(parentPath.size) == parentPath
                    }
                }
                if (prefixMatches > 0) {
                    add(parent, child, 1.0 + 0.5 * prefixMatches)
                }
            }
        }

        // 6) Markdown 标题层级是显式声明的，直接作为强证据
        for (parent in types) {
            for (child in types) {
                val parentLevel = markdownLevel(parent) ?: continue
                val childLevel = markdownLevel(child) ?: continue
                if (parentLevel < childLevel) add(parent, child, 10.0)
            }
        }

        val pairEdges = mutableListOf<TypeEdge>()
        for (i in types.indices) {
            for (j in i + 1 until types.size) {
                val a = types[i]
                val b = types[j]
                val aContainsB = scores[a to b] ?: 0.0
                val bContainsA = scores[b to a] ?: 0.0
                when {
                    aContainsB > bContainsA + 0.01 ->
                        pairEdges.add(TypeEdge(a, b, aContainsB - bContainsA))

                    bContainsA > aContainsB + 0.01 ->
                        pairEdges.add(TypeEdge(b, a, bContainsA - aContainsB))

                    aContainsB > 0.0 && bContainsA > 0.0 -> {
                        // 完全打平（例如两类标题交替出现）：先出现的那类更可能是父级
                        if (firstIndex.getValue(a) < firstIndex.getValue(b)) {
                            pairEdges.add(TypeEdge(a, b, 0.1))
                        } else {
                            pairEdges.add(TypeEdge(b, a, 0.1))
                        }
                    }
                }
            }
        }

        if (pairEdges.isEmpty()) return types.associateWith { 0 }

        // 按强度从高到低加边；会形成环的弱边直接丢弃
        val accepted = mutableListOf<TypeEdge>()
        val adjacency = HashMap<String, MutableSet<String>>()
        fun reaches(from: String, to: String): Boolean {
            if (from == to) return true
            val stack = ArrayDeque<String>()
            val visited = HashSet<String>()
            stack.add(from)
            while (stack.isNotEmpty()) {
                val current = stack.removeLast()
                if (!visited.add(current)) continue
                if (current == to) return true
                adjacency[current]?.forEach { stack.add(it) }
            }
            return false
        }

        for (edge in pairEdges.sortedByDescending { it.weight }) {
            // 已经能从 child 走到 parent，再加 parent→child 就成环
            if (reaches(edge.child, edge.parent)) continue
            accepted.add(edge)
            adjacency.getOrPut(edge.parent) { mutableSetOf() }.add(edge.child)
        }

        val level = types.associateWith { 0 }.toMutableMap()
        val indegree = types.associateWith { 0 }.toMutableMap()
        accepted.forEach { edge ->
            indegree[edge.child] = indegree.getValue(edge.child) + 1
        }

        val queue = ArrayDeque(types.filter { indegree.getValue(it) == 0 })
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            adjacency[current]?.forEach { child ->
                level[child] = maxOf(level.getValue(child), level.getValue(current) + 1)
                indegree[child] = indegree.getValue(child) - 1
                if (indegree.getValue(child) == 0) queue.add(child)
            }
        }

        return level
    }

    /**
     * 按推断出的类型层级和编号前缀挂父节点。
     * 编号前缀（1 → 1.1）优先于类型层级，这样同一类型内部的多级标题也能成树。
     */
    private fun assignParents(
        headings: List<Heading>,
        typeRanks: Map<String, Int>
    ): Array<Int?> {
        val parents = arrayOfNulls<Int>(headings.size)
        val stack = ArrayDeque<Int>()

        for (i in headings.indices) {
            val rank = typeRanks[headings[i].type] ?: 0
            while (stack.isNotEmpty()) {
                val topRank = typeRanks[headings[stack.last()].type] ?: 0
                if (topRank >= rank) stack.removeLast() else break
            }

            val explicitParent = findNumberPathParent(headings, i)
            parents[i] = explicitParent ?: stack.lastOrNull()
            stack.add(i)
        }

        return parents
    }

    /** 找编号路径的最近前缀父级：1.1 的父级是最近的 1 */
    private fun findNumberPathParent(headings: List<Heading>, index: Int): Int? {
        val path = headings[index].numberPath ?: return null
        if (path.size <= 1) return null
        for (i in index - 1 downTo 0) {
            val candidate = headings[i].numberPath ?: continue
            if (candidate.size < path.size && path.subList(0, candidate.size) == candidate) {
                return i
            }
        }
        return null
    }

    private fun numbersChanged(a: Heading, b: Heading): Boolean {
        val first = a.numberPath ?: return false
        val second = b.numberPath ?: return false
        return first != second
    }

    private fun parseNumberPath(raw: String?): List<Int>? {
        if (raw.isNullOrBlank()) return null
        if (raw.contains('.')) {
            return raw.split('.').mapNotNull { it.toIntOrNull() }
                .takeIf { it.size == raw.split('.').size }
        }
        raw.toIntOrNull()?.let { return listOf(it) }
        return romanToInt(raw)?.let { listOf(it) }
    }

    private fun detectTypeIn(text: String): String {
        keywordTypePattern.matcher(text).let { matcher ->
            if (matcher.find()) return matcher.group(1)?.lowercase(Locale.ROOT) ?: TYPE_HEADING
        }
        chineseTypePattern.matcher(text).let { matcher ->
            if (matcher.find()) return chineseTypeToCanonical(matcher.group(1))
        }
        return TYPE_HEADING
    }

    private fun chineseTypeToCanonical(word: String?): String = when (word) {
        "单元" -> "unit"
        "课" -> "lesson"
        "章" -> "chapter"
        "节" -> "section"
        "模块" -> "module"
        else -> TYPE_HEADING
    }

    private fun markdownLevel(type: String): Int? {
        if (!type.startsWith("h")) return null
        return type.drop(1).toIntOrNull()?.takeIf { it in 1..6 }
    }

    private fun median(values: List<Int>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[middle - 1] + sorted[middle]) / 2.0
        } else {
            sorted[middle].toDouble()
        }
    }

    private fun indentOf(rawLine: String): Int {
        var indent = 0
        for (c in rawLine) {
            when (c) {
                ' ' -> indent++
                '\t' -> indent += 4
                else -> return indent
            }
        }
        return indent
    }

    private fun stripTrailingDot(line: String): String =
        if (line.endsWith(".")) line.dropLast(1).trimEnd() else line

    /**
     * 这行像不像标题行：太长的是正文段落；以逗号/分号/中文句读收尾的是句子而不是标题。
     * 英文句号收尾不能排除——"Lesson 1 Waking up." 这类标题就以句号结尾。
     */
    private fun isPlausibleTitleLine(line: String): Boolean {
        if (line.length > Constants.TITLE_MAX_LINE_LENGTH) return false
        if (line.endsWith("。") || line.endsWith("！") || line.endsWith("？") ||
            line.endsWith("，") || line.endsWith("、") || line.endsWith("；") ||
            line.endsWith(",") || line.endsWith(";")
        ) return false
        return true
    }

    /** 罗马数字转阿拉伯数字（只处理标题里常见的 1~3999） */
    private fun romanToInt(text: String): Int? {
        if (text.isEmpty()) return null
        val values = mapOf(
            'I' to 1, 'V' to 5, 'X' to 10, 'L' to 50,
            'C' to 100, 'D' to 500, 'M' to 1000
        )
        var total = 0
        var previous = 0
        for (c in text.uppercase(Locale.ROOT).reversed()) {
            val value = values[c] ?: return null
            if (value < previous) total -= value else {
                total += value
                previous = value
            }
        }
        return total.takeIf { it > 0 }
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
                '百' -> {
                    total += (if (current <= 0) 1 else current) * 100
                    current = -1
                }

                '十' -> {
                    total += (if (current <= 0) 1 else current) * 10
                    current = -1
                }

                else -> current = digits[c] ?: return null
            }
        }
        if (total == 0 && current <= 0) return null
        return total + current.coerceAtLeast(0)
    }
}

/** 扫描出的标题行 */
private data class Heading(
    val title: String,
    val type: String,
    val numberPath: List<Int>?,
    val lineNumber: Int,
    val startOffset: Int,
    val indent: Int
)

/** 标题匹配结果 */
private data class HeadingMatch(
    val title: String,
    val type: String,
    val numberPath: List<Int>?
)

/** 类型包含关系边 */
private data class TypeEdge(
    val parent: String,
    val child: String,
    val weight: Double
)

/**
 * Lesson 结构
 * @param parentIndex 父标题在本列表中的下标；null 为顶层
 * @param depth 树深度，顶层为 0
 */
data class LessonStructure(
    val title: String,
    val level: String,
    val orderIndex: Int,
    val startOffset: Int,
    val endOffset: Int,
    val textContent: String,
    val parentIndex: Int? = null,
    val depth: Int = 0
)
