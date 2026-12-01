package com.english.oralstudy.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 课文表 - 从文档识别出的课文单元
 * @param level 标题的真实类型（module/unit/lesson/chapter/section 等），不再压成固定等级
 * @param parentId 父标题的本地 ID；null 表示顶层。层级由解析器按文档内容推断
 * @param depth 树深度（顶层为 0），便于选择器缩进显示
 * @param startOffset 在文档中的起始位置
 * @param endOffset 在文档中的结束位置
 * @param textContent 该标题到下一个标题之间的正文（父子不重复）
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
    val level: String = "lesson", // module/unit/lesson/chapter/section/topic/heading...
    val parentId: Long? = null,
    @ColumnInfo(defaultValue = "0")
    val depth: Int = 0,
    val startOffset: Int = 0,
    val endOffset: Int = 0,
    val textContent: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
