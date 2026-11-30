package com.english.oralstudy.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 使用记录表 - 记录 API 调用和 token 使用情况
 */
@Entity(tableName = "usage_records")
data class UsageRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val type: String, // "llm", "tts", "asr" 等
    val provider: String = "", // "DeepSeek" 等
    val model: String,
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val durationMs: Long = 0,
    val success: Boolean = true,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)
