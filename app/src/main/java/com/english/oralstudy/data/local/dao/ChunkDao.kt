package com.english.oralstudy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.english.oralstudy.data.local.entity.Chunk
import kotlinx.coroutines.flow.Flow

/**
 * 文本块数据访问对象
 */
@Dao
interface ChunkDao {

    @Insert
    suspend fun insert(chunk: Chunk): Long

    @Insert
    suspend fun insertAll(chunks: List<Chunk>)

    @Query("SELECT * FROM chunks WHERE lessonId = :lessonId ORDER BY orderIndex")
    fun getByLessonId(lessonId: Long): Flow<List<Chunk>>

    @Query("SELECT * FROM chunks WHERE lessonId = :lessonId ORDER BY orderIndex")
    suspend fun getByLessonIdSync(lessonId: Long): List<Chunk>

    @Query("SELECT * FROM chunks WHERE lessonId IN (:lessonIds) ORDER BY lessonId, orderIndex")
    suspend fun getByLessonIds(lessonIds: List<Long>): List<Chunk>

    @Query("DELETE FROM chunks WHERE lessonId = :lessonId")
    suspend fun deleteByLessonId(lessonId: Long)

    @Query("DELETE FROM chunks WHERE lessonId IN (SELECT id FROM lessons WHERE documentId = :documentId)")
    suspend fun deleteByDocumentId(documentId: Long)
}
