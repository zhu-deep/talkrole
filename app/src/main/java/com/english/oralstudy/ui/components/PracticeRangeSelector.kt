package com.english.oralstudy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.english.oralstudy.data.local.entity.Lesson
import com.english.oralstudy.ui.theme.CapsuleShape
import com.english.oralstudy.util.bi

/**
 * 练习范围选择器
 * 支持单选、多选、范围选择；标题按解析出的父子关系显示成树。
 * 选中父标题会自动选中全部子项；子项只选了一部分时父项显示半选。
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
    // 外部选择变化时重新初始化，避免弹窗拿着旧快照
    var currentSelection by remember(selectedLessonIds) { mutableStateOf(selectedLessonIds) }
    val rows = remember(lessons) { flattenLessons(lessons) }
    val descendants = remember(lessons) { buildDescendantMap(lessons) }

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
                        text = if (documentLabel != null) {
                            bi("全部内容（$documentLabel）", "All content ($documentLabel)")
                        } else {
                            bi("全文档", "Whole document")
                        },
                        style = MaterialTheme.typography.bodyLarge
                    )
                }

                // 标题树
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(rows, key = { it.lesson.id }) { row ->
                        val ids = descendants[row.lesson.id] ?: setOf(row.lesson.id)
                        val selectedCount = ids.count { it in currentSelection }
                        val checkboxState = when {
                            selectedCount == 0 -> ToggleableState.Off
                            selectedCount == ids.size -> ToggleableState.On
                            else -> ToggleableState.Indeterminate
                        }
                        val hasChildren = ids.size > 1

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    currentSelection = if (checkboxState == ToggleableState.On) {
                                        currentSelection - ids
                                    } else {
                                        currentSelection + ids
                                    }
                                }
                                .padding(
                                    start = (row.depth * 16).dp,
                                    top = 4.dp,
                                    bottom = 4.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TriStateCheckbox(
                                state = checkboxState,
                                onClick = null
                            )
                            Text(
                                text = row.lesson.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (hasChildren) FontWeight.SemiBold else FontWeight.Normal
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

/** 展平后的标题行 + 深度 */
private data class LessonRow(
    val lesson: Lesson,
    val depth: Int
)

/**
 * 按 parentId 建树并深度优先展平；parentId 指向不存在的课时按顶层处理。
 * 带环的异常数据用 visited 兜底，避免死循环。
 */
private fun flattenLessons(lessons: List<Lesson>): List<LessonRow> {
    if (lessons.isEmpty()) return emptyList()
    val byId = lessons.associateBy { it.id }
    val children = lessons.groupBy { lesson ->
        lesson.parentId?.takeIf { it in byId }
    }
    val roots = lessons
        .filter { it.parentId == null || it.parentId !in byId }
        .sortedBy { it.orderIndex }

    val rows = mutableListOf<LessonRow>()
    val visited = HashSet<Long>()

    fun visit(lesson: Lesson, depth: Int) {
        if (!visited.add(lesson.id)) return
        rows.add(LessonRow(lesson, depth))
        children[lesson.id]
            ?.sortedBy { it.orderIndex }
            ?.forEach { visit(it, depth + 1) }
    }

    roots.forEach { visit(it, 0) }
    lessons.sortedBy { it.orderIndex }.forEach { if (it.id !in visited) visit(it, 0) }
    return rows
}

/** 每个标题及其全部后代的 ID，用于父项级联选择和半选判断 */
private fun buildDescendantMap(lessons: List<Lesson>): Map<Long, Set<Long>> {
    if (lessons.isEmpty()) return emptyMap()
    val byId = lessons.associateBy { it.id }
    val children = lessons.groupBy { lesson ->
        lesson.parentId?.takeIf { it in byId }
    }
    val result = HashMap<Long, Set<Long>>()

    for (lesson in lessons) {
        val descendants = mutableSetOf<Long>()
        val stack = ArrayDeque<Long>()
        stack.add(lesson.id)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            if (!descendants.add(current)) continue
            children[current]?.forEach { child -> stack.add(child.id) }
        }
        result[lesson.id] = descendants
    }
    return result
}

/**
 * 格式化选择显示：已选父项覆盖全部子项时只显示父项标题，避免胶囊里塞满子项。
 */
private fun formatSelection(lessons: List<Lesson>, selectedIds: Set<Long>): String {
    if (selectedIds.isEmpty()) return bi("全文档", "Whole document")

    val byId = lessons.associateBy { it.id }
    val selectedLessons = lessons.filter { it.id in selectedIds }
        .sortedBy { it.orderIndex }
    if (selectedLessons.isEmpty()) return bi("全文档", "Whole document")

    fun hasSelectedAncestor(lesson: Lesson): Boolean {
        var parent = lesson.parentId
        val seen = HashSet<Long>()
        while (parent != null && seen.add(parent)) {
            if (parent in selectedIds) return true
            parent = byId[parent]?.parentId
        }
        return false
    }

    val topLevel = selectedLessons.filterNot { hasSelectedAncestor(it) }
        .ifEmpty { selectedLessons }

    if (topLevel.size <= 3) {
        return topLevel.joinToString(", ") { it.title }
    }

    val indices = topLevel.map { it.orderIndex }
    if (indices.size > 1 && indices.last() - indices.first() == indices.size - 1) {
        return "${topLevel.first().title}~${topLevel.last().title}"
    }

    return bi("${topLevel.size} 课", "${topLevel.size} lessons")
}
