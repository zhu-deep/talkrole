package com.english.oralstudy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.english.oralstudy.data.local.entity.Document
import kotlinx.coroutines.flow.Flow

/**
 * 文档数据访问对象
 */
@Dao
interface DocumentDao {

    @Insert
    suspend fun insert(document: Document): Long

    @Update
    suspend fun update(document: Document)

    @Query("UPDATE documents SET parseStatus = :status, parseProgress = :progress WHERE id = :id")
    suspend fun updateParseStatus(id: Long, status: String, progress: Int)

    @Query("UPDATE documents SET parseStatus = 'failed', parseError = :error WHERE id = :id")
    suspend fun updateParseError(id: Long, error: String)

    @Query("UPDATE documents SET language = :language WHERE id = :id")
    suspend fun updateLanguage(id: Long, language: String)

    /** 还没判定语言的旧文档（加 language 列之前的存量行），启动时回填一次 */
    @Query("SELECT * FROM documents WHERE language = ''")
    suspend fun getUntagged(): List<Document>

    @Query("SELECT * FROM documents ORDER BY createdAt DESC")
    fun getAll(): Flow<List<Document>>

    @Query("SELECT * FROM documents")
    suspend fun getAllList(): List<Document>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun getById(id: Long): Document?

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteById(id: Long)
}
