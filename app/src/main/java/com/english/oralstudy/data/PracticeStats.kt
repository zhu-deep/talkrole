package com.english.oralstudy.data

import com.english.oralstudy.data.local.db.AppDatabase
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.data.settings.PracticeLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 最近 7 天里的一天：label 形如 11/26，minutes 为当天有效练习分钟，words 为当天发言词汇量 */
data class DayStat(val label: String, val minutes: Int, val words: Int = 0)

data class PracticeStats(
    val conversationCount: Int = 0,
    val userSentences: Int = 0,
    val userWords: Int = 0,
    val assistantMessages: Int = 0,
    val todayRounds: Int = 0,
    val firstUseDay: String? = null,
    val streakDays: Int = 0,
    val effectiveMinutes: Int = 0,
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
 * 统计口径（用户 2026-11-26 确认，2026-11-29 补充分语言）：
 * - 练英语与练中文各算一套：时长、会话数、发言量、打卡、7 天柱状图都只统计该语言的会话
 * - 有效练习时长 = 每个对话「首条消息 → 末条消息」的跨度相加，多次对话之间的空闲不算
 * - 连续打卡 = 有消息的天数连续到今天；今天还没练就从昨天往前数
 * - 最近 7 天柱状图 = 同一对话同一天的首末跨度相加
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

        val spans = messageDao.conversationSpans(lang)
        val effectiveMs = spans.sumOf { (it.endAt - it.startAt).coerceAtLeast(0) }

        val dailyMinutes = messageDao.dailySpans(lang)
            .groupBy { it.day }
            .mapValues { (_, list) -> (list.sumOf { (it.endAt - it.startAt).coerceAtLeast(0) } / 60_000L).toInt() }

        val days = messageDao.practiceDays(lang)
        val daySet = days.toSet()
        var cursor = LocalDate.now(zone)
        if (cursor.format(dayFormat) !in daySet) cursor = cursor.minusDays(1)
        var streak = 0
        while (cursor.format(dayFormat) in daySet) {
            streak++
            cursor = cursor.minusDays(1)
        }

        var sentences = 0
        var words = 0
        val dailyWords = HashMap<String, Int>()
        for (text in messageDao.userTextsByDay(lang)) {
            sentences += text.content.split(sentenceSplit).count { it.isNotBlank() }
            val hanChars = text.content.count { it.isLetter() && it.code >= 0x2E80 }
            val dayWords = hanChars + text.content.split(whitespace).count { token ->
                token.any { it.isLetter() && it.code < 0x2E80 }
            }
            words += dayWords
            dailyWords[text.day] = (dailyWords[text.day] ?: 0) + dayWords
        }

        val counts = messageDao.countsByRole(lang).associate { it.role to it.count }
        val startOfToday = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        val (cosyChars, miniMaxChars) = AppSettings.todayCloudUsage()
        val llmUsage = AppSettings.todayLlmUsage()

        val last7 = (6 downTo 0).map { offset ->
            val date = LocalDate.now(zone).minusDays(offset.toLong())
            val dayKey = date.format(dayFormat)
            DayStat(
                label = date.format(labelFormat),
                minutes = dailyMinutes[dayKey] ?: 0,
                words = dailyWords[dayKey] ?: 0
            )
        }

        PracticeStats(
            conversationCount = db.conversationDao().countByLanguage(lang),
            userSentences = sentences,
            userWords = words,
            assistantMessages = counts["assistant"] ?: 0,
            todayRounds = messageDao.userMessagesSince(startOfToday, lang),
            firstUseDay = days.firstOrNull(),
            streakDays = streak,
            effectiveMinutes = (effectiveMs / 60_000L).toInt(),
            todayCloudCosyChars = cosyChars,
            todayCloudMiniMaxChars = miniMaxChars,
            todayLlmInputTokens = llmUsage.inputTokens,
            todayLlmOutputTokens = llmUsage.outputTokens,
            todayLlmCostYuan = llmUsage.costYuan,
            last7Days = last7
        )
    }
}