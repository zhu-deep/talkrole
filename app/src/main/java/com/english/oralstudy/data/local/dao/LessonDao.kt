package com.english.oralstudy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.english.oralstudy.data.local.entity.Lesson
import kotlinx.coroutines.flow.Flow

/**
 * 课文数据访问对象
 */
@Dao
interface LessonDao {

    @Insert
    suspend fun insert(lesson: Lesson): Long

    @Update
    suspend fun update(lesson: Lesson)

    /** 批量回填 parentId：批量插入拿到 ID 后，再按解析出的父子关系更新 */
    @Update
    suspend fun updateAll(lessons: List<Lesson>)

    @Insert
    suspend fun insertAll(lessons: List<Lesson>): List<Long>

    @Query("SELECT * FROM lessons WHERE documentId = :documentId ORDER BY orderIndex")
    fun getByDocumentId(documentId: Long): Flow<List<Lesson>>

    @Query("SELECT * FROM lessons WHERE documentId = :documentId ORDER BY orderIndex")
    suspend fun getByDocumentIdSync(documentId: Long): List<Lesson>

    @Query("SELECT * FROM lessons WHERE id = :id")
    suspend fun getById(id: Long): Lesson?

    @Query("SELECT * FROM lessons WHERE documentId = :documentId AND id IN (:lessonIds) ORDER BY orderIndex")
    suspend fun getByIds(documentId: Long, lessonIds: List<Long>): List<Lesson>

    @Query("DELETE FROM lessons WHERE documentId = :documentId")
    suspend fun deleteByDocumentId(documentId: Long)
}
