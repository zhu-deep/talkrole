package com.english.oralstudy.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 会话表 - 用户与 AI 的对话会话
 * @param language 这个会话属于哪种练习语言（en/zh），空=尚未判定。
 *        练习统计按语言分开算，靠这一列把消息归到对应语言那一侧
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
    val language: String = ""
)
