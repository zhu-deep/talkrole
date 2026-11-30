package com.english.oralstudy.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.english.oralstudy.data.local.entity.Conversation
import com.english.oralstudy.util.bi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 会话历史 Bottom Sheet
 * 列出所有历史会话（按最近更新排序），点击切换到该会话继续；每条可删除（级联删消息）
 */
@Composable
fun ConversationHistorySheet(
    open: Boolean,
    conversations: List<Conversation>,
    currentConversationId: Long?,
    onSelect: (Conversation) -> Unit,
    onDelete: (Conversation) -> Unit,
    onDismiss: () -> Unit
) {
    var pendingDelete by remember { mutableStateOf<Conversation?>(null) }

    // 收起时清掉待删除确认，免得下次打开或关闭动画中弹窗还挂着
    LaunchedEffect(open) {
        if (!open) pendingDelete = null
    }

    AppBottomSheet(open = open, onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = bi("会话历史", "History"),
                style = MaterialTheme.typography.titleLarge
            )

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(4.dp))

            if (conversations.isEmpty()) {
                Text(
                    text = bi("暂无历史会话", "No history yet"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(conversations) { conversation ->
                        val isCurrent = conversation.id == currentConversationId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(conversation) }
                                .padding(vertical = 8.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = conversation.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = formatRelativeTime(conversation.updatedAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (isCurrent) {
                                Text(
                                    text = bi("当前", "Current"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }

                            IconButton(onClick = { pendingDelete = conversation }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = bi("删除会话", "Delete chat"),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider()
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // 删除确认对话框
    pendingDelete?.let { conversation ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(bi("删除会话", "Delete chat")) },
            text = {
                Text(
                    bi(
                        "确定删除「${conversation.title}」吗？\n该会话的所有消息将一并删除，无法恢复。",
                        "Delete \"${conversation.title}\"?\nAll messages will be deleted too. This cannot be undone."
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    onDelete(conversation)
                }) {
                    Text(bi("删除", "Delete"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(bi("取消", "Cancel"))
                }
            }
        )
    }
}

/**
 * 相对时间显示：刚刚 / N分钟前 / N小时前 / N天前 / 具体日期
 */
private fun formatRelativeTime(timestamp: Long): String {
    val diff = System.currentTimeMillis() - timestamp
    val minute = diff / 60_000
    val hour = diff / 3_600_000
    val day = diff / 86_400_000
    return when {
        diff < 60_000 -> bi("刚刚", "Just now")
        minute < 60 -> bi("${minute}分钟前", "${minute}m ago")
        hour < 24 -> bi("${hour}小时前", "${hour}h ago")
        day < 7 -> bi("${day}天前", "${day}d ago")
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(timestamp))
    }
}