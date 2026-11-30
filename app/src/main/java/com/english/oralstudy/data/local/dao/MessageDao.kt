package com.english.oralstudy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.english.oralstudy.data.local.entity.Message
import kotlinx.coroutines.flow.Flow

/**
 * 消息数据访问对象
 */
@Dao
interface MessageDao {

    @Insert
    suspend fun insert(message: Message): Long

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt")
    fun getByConversationId(conversationId: Long): Flow<List<Message>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt")
    suspend fun getByConversationIdSync(conversationId: Long): List<Message>

    // ===== 统计（只读聚合）：一律按会话的练习语言过滤，练英语与练中文各算各的 =====

    /** 每个对话的首末时间，用于「有效练习时长」 */
    @Query(
        "SELECT MIN(m.createdAt) AS startAt, MAX(m.createdAt) AS endAt FROM messages m " +
                "JOIN conversations c ON c.id = m.conversationId " +
                "WHERE c.language = :language GROUP BY m.conversationId"
    )
    suspend fun conversationSpans(language: String): List<TimeSpan>

    /** 每个对话每天的跨度，用于最近 7 天柱状图（跨天对话按天拆开） */
    @Query(
        "SELECT strftime('%Y-%m-%d', m.createdAt / 1000, 'unixepoch', 'localtime') AS day, " +
                "MIN(m.createdAt) AS startAt, MAX(m.createdAt) AS endAt " +
                "FROM messages m JOIN conversations c ON c.id = m.conversationId " +
                "WHERE c.language = :language GROUP BY m.conversationId, day"
    )
    suspend fun dailySpans(language: String): List<DaySpan>

    /** 该语言的练习日（本地日期，升序），用于连续打卡与首次使用日 */
    @Query(
        "SELECT DISTINCT strftime('%Y-%m-%d', m.createdAt / 1000, 'unixepoch', 'localtime') AS day " +
                "FROM messages m JOIN conversations c ON c.id = m.conversationId " +
                "WHERE c.language = :language ORDER BY day"
    )
    suspend fun practiceDays(language: String): List<String>

    /** 按角色统计条数 */
    @Query(
        "SELECT m.role AS role, COUNT(*) AS count FROM messages m " +
                "JOIN conversations c ON c.id = m.conversationId " +
                "WHERE c.language = :language GROUP BY m.role"
    )
    suspend fun countsByRole(language: String): List<RoleCount>

    /** 用户发言原文及所在本地日期，用于本地算句数/词数（也用于最近 7 天每日词汇量） */
    @Query(
        "SELECT strftime('%Y-%m-%d', m.createdAt / 1000, 'unixepoch', 'localtime') AS day, " +
                "m.content AS content FROM messages m JOIN conversations c ON c.id = m.conversationId " +
                "WHERE m.role = 'user' AND c.language = :language"
    )
    suspend fun userTextsByDay(language: String): List<DayText>

    /** 某个时间点之后用户发了几条（今日轮次） */
    @Query(
        "SELECT COUNT(*) FROM messages m JOIN conversations c ON c.id = m.conversationId " +
                "WHERE m.role = 'user' AND m.createdAt >= :since AND c.language = :language"
    )
    suspend fun userMessagesSince(since: Long, language: String): Int
}

data class TimeSpan(val startAt: Long, val endAt: Long)

data class DaySpan(val day: String, val startAt: Long, val endAt: Long)

data class DayText(val day: String, val content: String)

data class RoleCount(val role: String, val count: Int)