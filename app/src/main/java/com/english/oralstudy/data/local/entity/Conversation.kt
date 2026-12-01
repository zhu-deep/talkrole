package com.english.oralstudy.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 会话表 - 用户与 AI 的对话会话
 * @param language 这个会话属于哪种练习语言（en/zh），空=尚未判定。
 *        练习统计按语言分开算，靠这一列把消息归到对应语言那一侧
 * @param documentId 会话绑定的课文；null 表示自由对话。切换历史会话时据此恢复课本
 * @param selectedLessonIds 会话的练习范围（逗号分隔的 lesson id）；空串表示全文档
 * @param progressIndex 顺序覆盖练习的当前进度（指向已选范围的第几段）
 */
@Entity(tableName = "conversations")
data class Conversation(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val lessonId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "")
    val language: String = "",
    val documentId: Long? = null,
    @ColumnInfo(defaultValue = "")
    val selectedLessonIds: String = "",
    @ColumnInfo(defaultValue = "0")
    val progressIndex: Int = 0,
    @ColumnInfo(defaultValue = "0")
    val practiceTurn: Int = 0
)
