package com.english.oralstudy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.english.oralstudy.data.local.entity.Conversation
import kotlinx.coroutines.flow.Flow

/**
 * 会话数据访问对象
 */
@Dao
interface ConversationDao {

    @Insert
    suspend fun insert(conversation: Conversation): Long

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun getAll(): Flow<List<Conversation>>

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun getById(id: Long): Conversation?

    @Query("UPDATE conversations SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateTimestamp(id: Long, updatedAt: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteById(id: Long)

    /**
     * 给加 language 列之前的存量会话补语言标记：顺着 lessonId 找到课文，用课文的语言。
     * 必须在文档回填之后跑，否则课文自己的 language 还是空的
     */
    @Query(
        "UPDATE conversations SET language = COALESCE(" +
                "(SELECT d.language FROM lessons l JOIN documents d ON d.id = l.documentId WHERE l.id = conversations.lessonId), '') " +
                "WHERE language = '' AND lessonId IS NOT NULL"
    )
    suspend fun backfillLanguageFromDocument()

    /**
     * 顺着课文也判不出来的（升级前的自由对话）记成英语：
     * 中文练习模式是后加的，之前的自由对话只会是练英语
     */
    @Query("UPDATE conversations SET language = 'en' WHERE language = ''")
    suspend fun markUntaggedAsEnglish()

    /** 指定语言的会话数（练习统计里"对话会话"那一行） */
    @Query("SELECT COUNT(*) FROM conversations WHERE language = :language")
    suspend fun countByLanguage(language: String): Int
}
