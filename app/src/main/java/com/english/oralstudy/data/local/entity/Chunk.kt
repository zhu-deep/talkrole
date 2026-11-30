package com.english.oralstudy.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 文本块表 - 文档分块后的文本片段
 * 每块500字符，块间重叠100字符
 */
@Entity(
    tableName = "chunks",
    foreignKeys = [
        ForeignKey(
            entity = Lesson::class,
            parentColumns = ["id"],
            childColumns = ["lessonId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("lessonId")]
)
data class Chunk(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val lessonId: Long,
    val content: String,
    val orderIndex: Int,
    val startOffset: Int,
    val endOffset: Int,
    val createdAt: Long = System.currentTimeMillis()
)
