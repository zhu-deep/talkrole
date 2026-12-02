package com.english.oralstudy.data

import com.english.oralstudy.data.local.db.AppDatabase
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.data.settings.PracticeLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 最近 7 天里的一天：label 形如 11/26，words 为当天发言词数，sentences 为当天发言句子数 */
data class DayStat(val label: String, val words: Int = 0, val sentences: Int = 0)

data class PracticeStats(
    val userSentences: Int = 0,
    val userWords: Int = 0,
    val todayCloudCosyChars: Int = 0,
    val todayCloudMiniMaxChars: Int = 0,
    val todayLlmInputTokens: Int = 0,
    val todayLlmOutputTokens: Int = 0,
    val todayLlmCostYuan: Double = 0.0,
    val last7Days: List<DayStat> = emptyList()
) {
    val todayCloudChars: Int get() = todayCloudCosyChars + todayCloudMiniMaxChars

    /** CosyVoice 1 元/万字符，MiniMax 2 元/万字符 */
    val todayCloudCostYuan: Double
        get() = todayCloudCosyChars * 0.0001 + todayCloudMiniMaxChars * 0.0002
}

/**
 * 统计口径（2026-12-01 精简）：
 * - 练英语与练中文各算一套，只统计该语言的用户发言
 * - 练英语按单词数统计（英文 token），不把中文字符算成单词；练中文按汉字数 + 英文单词数统计
 * - 花费类（云端朗读字符、Token、余额）按账号计，不拆语言
 */
object PracticeStatsLoader {

    private val dayFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val labelFormat = DateTimeFormatter.ofPattern("M/d")
    private val sentenceSplit = Regex("[.!?。！？]+")
    private val whitespace = Regex("\\s+")

    // 聚合里的逐条切词是 CPU 活，DAO 自己会切 IO 线程，这部分别留在调用方的主线程上
    suspend fun load(db: AppDatabase, language: PracticeLanguage): PracticeStats = withContext(Dispatchers.Default) {
        val messageDao = db.messageDao()
        val lang = language.id
        val zone = ZoneId.systemDefault()

        var sentences = 0
        var words = 0
        val dailyWords = HashMap<String, Int>()
        val dailySentences = HashMap<String, Int>()
        for (text in messageDao.userTextsByDay(lang)) {
            val sentenceCount = text.content.split(sentenceSplit).count { it.isNotBlank() }
            val tokens = text.content.split(whitespace)
            val latinWords = tokens.count { token ->
                token.any { it.isLetter() && it.code < 0x2E80 }
            }
            val dayWords = if (language == PracticeLanguage.ZH) {
                text.content.count { it.isLetter() && it.code >= 0x2E80 } + latinWords
            } else {
                latinWords
            }
            sentences += sentenceCount
            words += dayWords
            dailyWords[text.day] = (dailyWords[text.day] ?: 0) + dayWords
            dailySentences[text.day] = (dailySentences[text.day] ?: 0) + sentenceCount
        }

        val (cosyChars, miniMaxChars) = AppSettings.todayCloudUsage()
        val llmUsage = AppSettings.todayLlmUsage()

        val last7 = (6 downTo 0).map { offset ->
            val date = LocalDate.now(zone).minusDays(offset.toLong())
            val dayKey = date.format(dayFormat)
            DayStat(
                label = date.format(labelFormat),
                words = dailyWords[dayKey] ?: 0,
                sentences = dailySentences[dayKey] ?: 0
            )
        }

        PracticeStats(
            userSentences = sentences,
            userWords = words,
            todayCloudCosyChars = cosyChars,
            todayCloudMiniMaxChars = miniMaxChars,
            todayLlmInputTokens = llmUsage.inputTokens,
            todayLlmOutputTokens = llmUsage.outputTokens,
            todayLlmCostYuan = llmUsage.costYuan,
            last7Days = last7
        )
    }
}
