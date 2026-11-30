package com.english.oralstudy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.english.oralstudy.data.local.entity.Lesson
import com.english.oralstudy.ui.theme.CapsuleShape
import com.english.oralstudy.util.bi

/**
 * 练习范围选择器
 * 支持单选、多选、范围选择
 * 未选章节时胶囊直接显示当前文档名（比"全文档"更直观）
 */
@Composable
fun PracticeRangeSelector(
    lessons: List<Lesson>,
    selectedLessonIds: Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier,
    documentName: String? = null
) {
    var showDialog by remember { mutableStateOf(false) }
    val docLabel = documentName?.replace(Regex("(?i)\\.txt$"), "")?.takeIf { it.isNotBlank() }

    // 当前练习范围：低饱和蓝紫细边框胶囊（视觉美化，点击行为不变）
    Row(
        modifier = modifier
            .clip(CapsuleShape)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                shape = CapsuleShape
            )
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
            .clickable { showDialog = true }
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (selectedLessonIds.isEmpty()) {
                docLabel ?: bi("全文档", "Whole document")
            } else {
                formatSelection(lessons, selectedLessonIds)
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 220.dp)
        )
    }

    if (showDialog) {
        PracticeRangeDialog(
            lessons = lessons,
            selectedLessonIds = selectedLessonIds,
            documentLabel = docLabel,
            onDismiss = { showDialog = false },
            onConfirm = { newSelection ->
                onSelectionChange(newSelection)
                showDialog = false
            }
        )
    }
}

/**
 * 练习范围选择对话框
 */
@Composable
private fun PracticeRangeDialog(
    lessons: List<Lesson>,
    selectedLessonIds: Set<Long>,
    documentLabel: String?,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit
) {
    var currentSelection by remember { mutableStateOf(selectedLessonIds) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(bi("选择练习范围", "Select practice range")) },
        text = {
            Column {
                // 全文档选项
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { currentSelection = emptySet() }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = currentSelection.isEmpty(),
                        onCheckedChange = { checked ->
                            currentSelection = if (checked) emptySet() else currentSelection
                        }
                    )
                    Text(
                        text = if (documentLabel != null) bi("全部内容（$documentLabel）", "All content ($documentLabel)")
                        else bi("全文档", "Whole document"),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }

                // Lesson 列表
                LazyColumn {
                    items(lessons) { lesson ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    currentSelection = if (lesson.id in currentSelection) {
                                        currentSelection - lesson.id
                                    } else {
                                        currentSelection + lesson.id
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = lesson.id in currentSelection,
                                onCheckedChange = { checked ->
                                    currentSelection = if (checked) {
                                        currentSelection + lesson.id
                                    } else {
                                        currentSelection - lesson.id
                                    }
                                }
                            )
                            Text(
                                text = lesson.title,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(currentSelection) }) {
                Text(bi("确认", "OK"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(bi("取消", "Cancel"))
            }
        }
    )
}

/**
 * 格式化选择显示
 */
private fun formatSelection(lessons: List<Lesson>, selectedIds: Set<Long>): String {
    if (selectedIds.isEmpty()) return bi("全文档", "Whole document")

    val selectedLessons = lessons.filter { it.id in selectedIds }
        .sortedBy { it.orderIndex }

    if (selectedLessons.size <= 3) {
        return selectedLessons.joinToString(", ") { it.title }
    }

    // 检查是否是连续范围
    val indices = selectedLessons.map { it.orderIndex }
    if (indices.size > 1 && indices.last() - indices.first() == indices.size - 1) {
        return "${selectedLessons.first().title}~${selectedLessons.last().title}"
    }

    return bi("${selectedLessons.size} 个单元", "${selectedLessons.size} units")
}
