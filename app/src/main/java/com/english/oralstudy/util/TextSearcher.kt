package com.english.oralstudy.util

import com.english.oralstudy.Constants
import com.english.oralstudy.data.local.entity.Chunk

/**
 * 文本搜索工具
 * 关键词匹配打分，取 Top3 片段
 *
 * 分词策略（修复中文提问永远匹配不到的问题）：
 * - 英文：按单词切分（转小写）
 * - 中文：按相邻两字组合切分（中文没有词边界，不能用 \b 正则）
 * - 全部片段得分为 0 时：从文档头/中/尾均匀取样，避免 AI 永远只看到文档开头
 */
object TextSearcher {

    /** 标点与空白正则 */
    private val PUNCTUATION_REGEX = Regex("[\\p{P}\\p{S}\\s]+")

    /**
     * 在文本块中搜索关键词，返回 Top3 匹配片段
     * @param query 搜索关键词（用户提问原文）
     * @param chunks 待搜索的文本块列表
     * @param topN 返回结果数量，默认 3
     * @return 按匹配分数排序的文本块列表
     */
    fun search(query: String, chunks: List<Chunk>, topN: Int = Constants.SEARCH_TOP_N): List<Chunk> {
        if (query.isBlank() || chunks.isEmpty()) return emptyList()

        val queryTokens = tokenize(query)
        if (queryTokens.isEmpty()) return evenSample(chunks, topN)

        // 计算每个块的匹配分数
        val scoredChunks = chunks.map { chunk ->
            chunk to calculateScore(chunk.content.lowercase(), queryTokens)
        }

        val maxScore = scoredChunks.maxOf { it.second }
        if (maxScore == 0) {
            // 一个关键词都没匹配上（如纯中文提问搜英文文档）：
            // 均匀取样代替固定取前3块，让 AI 至少看到文档的整体分布
            return evenSample(chunks, topN)
        }

        // 按分数降序排序，取 TopN
        return scoredChunks
            .sortedByDescending { it.second }
            .take(topN)
            .map { it.first }
    }

    /**
     * 提问分词：英文按单词、中文按两字组合，去重
     */
    private fun tokenize(query: String): List<String> {
        val cleaned = query.lowercase().replace(PUNCTUATION_REGEX, " ")
        val tokens = mutableListOf<String>()

        for (part in cleaned.split(" ").filter { it.isNotEmpty() }) {
            // 中英混排：按脚本切成连续段分别处理
            val run = StringBuilder()
            var runIsCjk: Boolean? = null

            for (ch in part) {
                val isCjk = ch in '\u4e00'..'\u9fff'
                if (runIsCjk != null && isCjk != runIsCjk) {
                    addRunTokens(run.toString(), runIsCjk!!, tokens)
                    run.setLength(0)
                }
                run.append(ch)
                runIsCjk = isCjk
            }
            if (run.isNotEmpty() && runIsCjk != null) {
                addRunTokens(run.toString(), runIsCjk!!, tokens)
            }
        }

        return tokens.distinct()
    }

    /**
     * 单段脚本的切分：
     * - 英文段：整词入列（≥2 个字母，过滤 a/is 等单字母噪音）
     * - 中文段：相邻两字组合入列（单字段直接入列）
     */
    private fun addRunTokens(run: String, isCjk: Boolean, tokens: MutableList<String>) {
        if (isCjk) {
            if (run.length == 1) {
                tokens.add(run)
            } else {
                for (i in 0 until run.length - 1) {
                    tokens.add(run.substring(i, i + 2))
                }
            }
        } else {
            if (run.length >= 2) {
                tokens.add(run)
            }
        }
    }

    /**
     * 从块列表头/中/尾均匀取样（全零分时的兜底策略）
     */
    private fun evenSample(chunks: List<Chunk>, topN: Int): List<Chunk> {
        if (chunks.size <= topN) return chunks
        val result = mutableListOf<Chunk>()
        for (i in 0 until topN) {
            val index = i * (chunks.size - 1) / (topN - 1)
            result.add(chunks[index])
        }
        return result
    }

    /**
     * 计算匹配分数：每个关键词在文本中出现的总次数
     * 用 indexOf 循环计数，不依赖词边界（中文无词边界）
     */
    private fun calculateScore(contentLower: String, queryTokens: List<String>): Int {
        var score = 0
        for (token in queryTokens) {
            var index = contentLower.indexOf(token)
            while (index >= 0) {
                score++
                index = contentLower.indexOf(token, index + token.length)
            }
        }
        return score
    }
}
