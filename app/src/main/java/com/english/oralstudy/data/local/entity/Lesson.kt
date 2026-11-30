package com.english.oralstudy.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 课文表 - 从文档识别出的课文单元
 * @param level 层级：module/unit/lesson/topic
 * @param startOffset 在文档中的起始位置
 * @param endOffset 在文档中的结束位置
 * @param textContent 课文完整文本
 */
@Entity(
    tableName = "lessons",
    foreignKeys = [
        ForeignKey(
            entity = Document::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("documentId")]
)
data class Lesson(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val documentId: Long,
    val title: String,
    val orderIndex: Int,
    val level: String = "lesson", // module, unit, lesson, topic
    val startOffset: Int = 0,
    val endOffset: Int = 0,
    val textContent: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
