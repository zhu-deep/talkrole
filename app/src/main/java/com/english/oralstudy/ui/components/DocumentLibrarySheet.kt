package com.english.oralstudy.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.english.oralstudy.data.local.entity.Document
import com.english.oralstudy.data.settings.PracticeLanguage
import com.english.oralstudy.util.bi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 文档库 Bottom Sheet
 * 只做列表：切换当前文档、多选批量删除。上传入口全 App 只保留抽屉那一个。
 * 列表已由 ViewModel 按当前练习语言过滤，标题写明是哪一侧，避免用户以为文档被删了
 */
@Composable
fun DocumentLibrarySheet(
    open: Boolean,
    documents: List<Document>,
    practiceLanguage: PracticeLanguage,
    currentDocumentId: Long?,
    onDocumentSelected: (Document) -> Unit,
    onAppend: (Document) -> Unit,
    onExport: (Document) -> Unit,
    onDocumentsDeleted: (List<Document>) -> Unit,
    onDismiss: () -> Unit
) {
    val forChinese = practiceLanguage == PracticeLanguage.ZH
    // 多选模式状态
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // 收起时清掉多选/确认状态，下次打开是干净列表
    LaunchedEffect(open) {
        if (!open) {
            multiSelectMode = false
            selectedIds = emptySet()
            showDeleteConfirm = false
        }
    }

    AppBottomSheet(open = open, onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // 标题行：标题 + 多选切换
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (forChinese) {
                        bi("文档库 · 练中文", "Documents · Chinese")
                    } else {
                        bi("文档库 · 练英语", "Documents · English")
                    },
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                if (documents.isNotEmpty()) {
                    TextButton(onClick = {
                        multiSelectMode = !multiSelectMode
                        selectedIds = emptySet()
                    }) {
                        Text(
                            if (multiSelectMode) {
                                bi("完成多选", "Done")
                            } else {
                                bi("多选", "Select")
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(4.dp))

            if (documents.isEmpty()) {
                Text(
                    text = bi(
                        "还没有${if (forChinese) "中文" else "英文"}课文\n从左上角菜单点「上传文档」即可添加",
                        "No ${if (forChinese) "Chinese" else "English"} texts yet\nAdd one from the top-left menu: Upload document"
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(documents) { document ->
                        DocumentItem(
                            document = document,
                            isCurrent = document.id == currentDocumentId,
                            multiSelectMode = multiSelectMode,
                            isChecked = document.id in selectedIds,
                            onToggleCheck = {
                                selectedIds = if (document.id in selectedIds) {
                                    selectedIds - document.id
                                } else {
                                    selectedIds + document.id
                                }
                            },
                            onAppend = { onAppend(document) },
                            onExport = { onExport(document) },
                            onClick = {
                                if (multiSelectMode) {
                                    selectedIds = if (document.id in selectedIds) {
                                        selectedIds - document.id
                                    } else {
                                        selectedIds + document.id
                                    }
                                } else {
                                    onDocumentSelected(document)
                                    onDismiss()
                                }
                            }
                        )
                    }
                }

                // 多选模式下底部删除栏
                if (multiSelectMode) {
                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = bi("已选 ${selectedIds.size} 个", "${selectedIds.size} selected"),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { selectedIds = documents.map { it.id }.toSet() },
                            enabled = selectedIds.size < documents.size
                        ) {
                            Text(bi("全选", "Select all"))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { showDeleteConfirm = true },
                            enabled = selectedIds.isNotEmpty()
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(bi("删除所选", "Delete selected"))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // 批量删除确认对话框
    if (showDeleteConfirm) {
        val toDelete = documents.filter { it.id in selectedIds }
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(bi("删除文档", "Delete documents")) },
            text = {
                Text(
                    bi(
                        "确定要删除选中的 ${toDelete.size} 个文档吗？\n删除后无法恢复。",
                        "Delete the ${toDelete.size} selected documents?\nThis cannot be undone."
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDocumentsDeleted(toDelete)
                    multiSelectMode = false
                    selectedIds = emptySet()
                }) {
                    Text(bi("删除", "Delete"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(bi("取消", "Cancel"))
                }
            }
        )
    }
}

/**
 * 文档列表项
 * 多选模式显示复选框，普通模式显示当前标记
 */
@Composable
private fun DocumentItem(
    document: Document,
    isCurrent: Boolean,
    multiSelectMode: Boolean,
    isChecked: Boolean,
    onToggleCheck: () -> Unit,
    onAppend: () -> Unit,
    onExport: () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (multiSelectMode) {
            Checkbox(
                checked = isChecked,
                onCheckedChange = { onToggleCheck() }
            )
            Spacer(modifier = Modifier.width(4.dp))
        }

        // 文档图标
        Icon(
            imageVector = Icons.Default.InsertDriveFile,
            contentDescription = null,
            tint = if (isCurrent) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )

        Spacer(modifier = Modifier.width(12.dp))

        // 文档信息
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = document.fileName,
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
                text = "${formatFileSize(document.fileSize)} · ${formatDate(document.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 解析失败必须看得见，否则文档库里只剩一条"打不开、原因不明"的记录
            if (document.parseStatus == "failed") {
                Text(
                    text = bi(
                        "解析失败：${document.parseError ?: "未知原因"}",
                        "Parse failed: ${document.parseError ?: "Unknown reason"}"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        // 导出原文 / 追加内容（普通模式）
        if (!multiSelectMode) {
            TextButton(onClick = onExport) {
                Text(bi("导出", "Export"))
            }
            TextButton(onClick = onAppend) {
                Text(bi("追加", "Append"))
            }
        }

        // 当前文档标记（普通模式）
        if (!multiSelectMode && isCurrent) {
            Text(
                text = bi("✓ 当前", "✓ Current"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }

    HorizontalDivider()
}

/**
 * 格式化文件大小
 */
private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}

/**
 * 格式化日期
 */
private fun formatDate(timestamp: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
