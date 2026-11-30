package com.english.oralstudy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.english.oralstudy.data.DayStat
import com.english.oralstudy.data.PracticeStats
import com.english.oralstudy.data.settings.PracticeLanguage
import com.english.oralstudy.util.bi
import java.util.Locale

/**
 * 练习统计底部弹层（和会话历史同一种呈现）
 * 口径见 PracticeStatsLoader 注释：有效时长按对话首末相加，连续打卡今天没练算到昨天。
 * 练习量按当前练习语言单算，花费类按账号全局计，标题和行名都要说清楚
 */
@Composable
fun StatisticsSheet(
    open: Boolean,
    stats: PracticeStats?,
    practiceLanguage: PracticeLanguage,
    deepSeekBalance: String?,
    balanceFailed: Boolean,
    onDismiss: () -> Unit
) {
    // 关闭时 ViewModel 会清空数据，退出动画期间保留上次算好的结果，避免闪成"统计中…"
    var lastStats by remember { mutableStateOf<PracticeStats?>(null) }
    if (stats != null) lastStats = stats
    val shown = if (open) stats else (stats ?: lastStats)

    AppBottomSheet(open = open, onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = if (practiceLanguage == PracticeLanguage.ZH) {
                    bi("练习统计 · 练中文", "Stats · Chinese practice")
                } else {
                    bi("练习统计 · 练英语", "Stats · English practice")
                },
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (shown == null) {
                Text(
                    text = bi("统计中…", "Loading…"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            } else {
                SevenDayChart(days = shown.last7Days)

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))

                StatRow(bi("有效练习时长", "Practice time"), formatDuration(shown.effectiveMinutes))
                StatRow(
                    bi("对话会话", "Conversations"),
                    bi("${shown.conversationCount} 个", "${shown.conversationCount}")
                )
                StatRow(
                    bi("我的发言", "My speech"),
                    bi(
                        "${shown.userSentences} 句 · ${shown.userWords} 字/词",
                        "${shown.userSentences} sentences · ${shown.userWords} characters/words"
                    )
                )
                StatRow(
                    bi("AI 回复", "AI replies"),
                    bi("${shown.assistantMessages} 条", "${shown.assistantMessages} messages")
                )
                StatRow(
                    bi("今日练习", "Rounds today"),
                    bi("${shown.todayRounds} 轮", "${shown.todayRounds} rounds")
                )
                StatRow(
                    bi("连续打卡", "Streak"),
                    if (shown.streakDays > 0) {
                        bi("${shown.streakDays} 天", "${shown.streakDays} days")
                    } else {
                        bi("还没有记录", "No record yet")
                    }
                )
                StatRow(
                    bi("首次使用", "First use"),
                    shown.firstUseDay ?: bi("还没有记录", "No record yet")
                )
                StatRow(bi("今日云端朗读（全部）", "Cloud speech today (all)"), formatCloudUsage(shown))
                StatRow(bi("今日 Token（全部）", "Tokens today (all)"), formatDeepSeekUsage(shown))
                StatRow(
                    bi("DeepSeek 余额", "DeepSeek balance"),
                    when {
                        balanceFailed -> bi("查询失败", "Failed")
                        deepSeekBalance != null -> deepSeekBalance
                        else -> bi("查询中…", "Loading…")
                    }
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

private enum class ChartMetric { MINUTES, WORDS }

/** 最近 7 天柱状图：可在「分钟 / 发言词汇量」间切换，柱高按相对最高一天等比缩放，蓝紫相间 */
@Composable
private fun SevenDayChart(days: List<DayStat>) {
    var metric by remember { mutableStateOf(ChartMetric.MINUTES) }
    val values = days.map { if (metric == ChartMetric.MINUTES) it.minutes else it.words }
    val maxValue = values.maxOrNull() ?: 0

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = when (metric) {
                ChartMetric.MINUTES -> bi("最近 7 天（分钟）", "Last 7 days (min)")
                ChartMetric.WORDS -> bi("最近 7 天（发言字数/词数）", "Last 7 days (characters/words)")
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        MetricToggle(metric) { metric = it }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        days.forEachIndexed { index, day ->
            val value = values[index]
            val ratio = if (maxValue == 0) 0f else value.toFloat() / maxValue
            // 蓝紫相间（主题主色 = 蓝、次色 = 同明度紫），当天没练习仍是灰柱
            val barColor = when {
                value <= 0 -> MaterialTheme.colorScheme.outlineVariant
                index % 2 == 0 -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.secondary
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                if (value > 0) {
                    Text(
                        text = value.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((10 + 70 * ratio).dp)
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(barColor)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = day.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    if (maxValue == 0) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = bi("最近 7 天还没有练习记录", "No practice in the last 7 days"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )
    }
}

/** 分钟 / 词汇量的小胶囊切换 */
@Composable
private fun MetricToggle(metric: ChartMetric, onChange: (ChartMetric) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(2.dp)
    ) {
        MetricPill(bi("分钟", "Minutes"), metric == ChartMetric.MINUTES) { onChange(ChartMetric.MINUTES) }
        MetricPill(bi("词汇量", "Words"), metric == ChartMetric.WORDS) { onChange(ChartMetric.WORDS) }
    }
}

@Composable
private fun MetricPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun formatDuration(minutes: Int): String = when {
    minutes <= 0 -> bi("还不到 1 分钟", "Under 1 min")
    minutes < 60 -> bi("$minutes 分钟", "$minutes min")
    else -> bi("${minutes / 60} 小时 ${minutes % 60} 分钟", "${minutes / 60} h ${minutes % 60} min")
}

private fun formatCloudUsage(stats: PracticeStats): String {
    if (stats.todayCloudChars == 0) return bi("今天还没用云端朗读", "No cloud speech today")
    val cost = stats.todayCloudCostYuan
    val costText = when {
        cost < 0.01 -> bi("不到 0.01 元", "Under ¥0.01")
        else -> String.format(Locale.getDefault(), bi("%.2f 元", "¥%.2f"), cost)
    }
    return bi(
        "${stats.todayCloudChars} 计费字符 ≈ $costText",
        "${stats.todayCloudChars} chars ≈ $costText"
    )
}

private fun formatDeepSeekUsage(stats: PracticeStats): String {
    val totalTokens = stats.todayLlmInputTokens + stats.todayLlmOutputTokens
    if (totalTokens == 0) return bi("今天还没对话", "No chat today")
    val costText = when {
        stats.todayLlmCostYuan < 0.01 -> bi("不到 0.01 元", "Under ¥0.01")
        else -> String.format(Locale.getDefault(), bi("%.2f 元", "¥%.2f"), stats.todayLlmCostYuan)
    }
    return "$totalTokens tokens ≈ $costText"
}