package com.english.oralstudy.util

import com.english.oralstudy.Constants
import com.english.oralstudy.data.local.entity.Chunk

/**
 * 文本分块工具
 * 每块500字符，块间重叠100字符
 */
object TextChunker {

    /**
     * 将文本分块
     * @param text 原始文本
     * @param lessonId 所属课文 ID
     * @return 分块列表
     */
    fun chunk(text: String, lessonId: Long): List<Chunk> {
        if (text.isEmpty()) return emptyList()

        val chunks = mutableListOf<Chunk>()
        var startIndex = 0
        var orderIndex = 0

        while (startIndex < text.length) {
            val endIndex = minOf(startIndex + Constants.CHUNK_SIZE, text.length)
            val content = text.substring(startIndex, endIndex)

            chunks.add(
                Chunk(
                    lessonId = lessonId,
                    content = content,
                    orderIndex = orderIndex,
                    startOffset = startIndex,
                    endOffset = endIndex
                )
            )

            // 移动到下一个块的起始位置（考虑重叠）
            startIndex += Constants.CHUNK_SIZE - Constants.CHUNK_OVERLAP_SIZE
            orderIndex++

            // 如果剩余内容不足一个块，直接结束
            if (startIndex >= text.length) break
        }

        return chunks
    }
}
