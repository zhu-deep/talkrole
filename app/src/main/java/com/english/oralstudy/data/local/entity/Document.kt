package com.english.oralstudy.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 文档表 - 存储上传的 TXT 文档
 * @param parseStatus 解析状态：pending/parsing/parsed/failed
 * @param parseProgress 解析进度 0-100
 * @param parseError 解析错误信息
 * @param language 这篇课文属于哪种练习语言（en/zh），空=尚未判定。
 *        文档库按练习语言隔离，练英语时看不到中文教材，反之亦然
 */
@Entity(tableName = "documents")
data class Document(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val fileName: String,
    val filePath: String,
    val fileSize: Long,
    val fileType: String = "txt", // txt
    val content: String = "",
    val parseStatus: String = "pending", // pending, parsing, parsed, failed
    val parseProgress: Int = 0,
    val parseError: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "")
    val language: String = ""
)
