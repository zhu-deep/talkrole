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

    /** 同一篇课文最近的会话；语言为空的是升级前的存量行，也认 */
    @Query(
        "SELECT * FROM conversations WHERE documentId = :documentId " +
                "AND (language = :language OR language = '') ORDER BY updatedAt DESC LIMIT 1"
    )
    suspend fun getLatestForDocument(documentId: Long, language: String): Conversation?

    /** 某种练习语言最近的会话（切换练习语言时优先恢复） */
    @Query("SELECT * FROM conversations WHERE language = :language ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestByLanguage(language: String): Conversation?

    /** 某种练习语言最近的自由对话（没有绑课文） */
    @Query(
        "SELECT * FROM conversations WHERE documentId IS NULL " +
                "AND (language = :language OR language = '') ORDER BY updatedAt DESC LIMIT 1"
    )
    suspend fun getLatestFree(language: String): Conversation?

    @Query("UPDATE conversations SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateTimestamp(id: Long, updatedAt: Long)

    /** 会话绑定课文/范围/语言；progressIndex 不动，避免每发一条消息把顺序进度清零 */
    @Query(
        "UPDATE conversations SET documentId = :documentId, selectedLessonIds = :selectedLessonIds, " +
                "language = :language, lessonId = :lessonId, updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun updateBinding(
        id: Long,
        documentId: Long?,
        selectedLessonIds: String,
        language: String,
        lessonId: Long?,
        updatedAt: Long
    )

    /** 当前文档被编辑重解析后，其他会话的旧书签/旧课 ID 全部作废，范围退回全篇 */
    @Query(
        "UPDATE conversations SET progressIndex = 0, practiceTurn = 0, " +
                "selectedLessonIds = '', lessonId = NULL " +
                "WHERE documentId = :documentId AND id != :exceptId"
    )
    suspend fun resetOtherConversationsForDocument(documentId: Long, exceptId: Long)

    /** 用户改了练习范围：顺序覆盖进度从这一段的开头重新算 */
    @Query("UPDATE conversations SET progressIndex = 0, practiceTurn = 0 WHERE id = :id")
    suspend fun resetProgress(id: Long)

    /** 一轮练完且回复成功后，把单元位置和轮次写回会话 */
    @Query("UPDATE conversations SET progressIndex = :index, practiceTurn = :turn WHERE id = :id")
    suspend fun updateProgress(id: Long, index: Int, turn: Int)

    /** 课文重解析后课/句位置全变，所有进度一起清零；应用只在结构/排句版本升级时调用 */
    @Query("UPDATE conversations SET progressIndex = 0, practiceTurn = 0")
    suspend fun resetAllProgress()

    /** 还有多少会话带着未清零的书签，排句版本迁移时用来决定要不要提示 */
    @Query("SELECT COUNT(*) FROM conversations WHERE progressIndex > 0 OR practiceTurn > 0")
    suspend fun countWithProgress(): Int

    /** 英文排句规则变化只清英文书签，中文进度保持不动 */
    @Query("UPDATE conversations SET progressIndex = 0, practiceTurn = 0 WHERE language = 'en'")
    suspend fun resetProgressForEnglish()

    @Query(
        "SELECT COUNT(*) FROM conversations WHERE language = 'en' " +
                "AND (progressIndex > 0 OR practiceTurn > 0)"
    )
    suspend fun countWithEnglishProgress(): Int

    /** 升级前的会话只有 lessonId：顺着课找回它所属的课文 */
    @Query(
        "UPDATE conversations SET documentId = " +
                "(SELECT l.documentId FROM lessons l WHERE l.id = conversations.lessonId) " +
                "WHERE documentId IS NULL AND lessonId IS NOT NULL"
    )
    suspend fun backfillDocumentFromLesson()

    /** 删除课文前解绑：会话保留历史消息，但不再指向已不存在的课文 */
    @Query(
        "UPDATE conversations SET documentId = NULL, selectedLessonIds = '', lessonId = NULL " +
                "WHERE documentId = :documentId"
    )
    suspend fun clearBindingForDocument(documentId: Long)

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
