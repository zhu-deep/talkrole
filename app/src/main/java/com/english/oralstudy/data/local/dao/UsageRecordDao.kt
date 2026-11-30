package com.english.oralstudy.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.english.oralstudy.data.local.entity.UsageRecord
import kotlinx.coroutines.flow.Flow

/**
 * 使用记录数据访问对象
 */
@Dao
interface UsageRecordDao {

    @Insert
    suspend fun insert(record: UsageRecord): Long

    @Query("SELECT * FROM usage_records ORDER BY createdAt DESC LIMIT :limit")
    fun getRecent(limit: Int = 50): Flow<List<UsageRecord>>

    @Query("SELECT SUM(inputTokens) FROM usage_records WHERE type = :type")
    suspend fun getTotalInputTokens(type: String): Int?

    @Query("SELECT SUM(outputTokens) FROM usage_records WHERE type = :type")
    suspend fun getTotalOutputTokens(type: String): Int?
}
