package com.english.oralstudy.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.english.oralstudy.util.bi

/**
 * 文档追加文本（全屏页面，覆盖在聊天界面上）
 *
 * 与粘贴导入同一套全屏布局：小米等系统的 Dialog 不跟随输入法 inset，
 * 键盘一弹底部按钮就被挤出屏幕，所以做成 Activity 内全屏页 + imePadding。
 * 顶部提示当前文档名与最后一课，方便用户接着往下写。
 */
@Composable
fun AppendTextScreen(
    documentName: String,
    lastLessonTitle: String?,
    onDismiss: () -> Unit,
    onConfirm: (text: String) -> Unit
) {
    var body by remember { mutableStateOf("") }

    BackHandler { onDismiss() }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = bi("追加内容", "Append text"),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onConfirm(body) },
                    enabled = body.isNotBlank()
                ) {
                    Text(bi("追加", "Append"))
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = bi("关闭", "Close"))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 上下文提示：接到哪个文档、当前最后一课是什么
            Text(
                text = bi("文档：$documentName", "Document: $documentName"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (lastLessonTitle != null) {
                Text(
                    text = bi("文档最后一节：$lastLessonTitle", "Last section: $lastLessonTitle"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = bi(
                    "新内容请带上「Lesson 51 …」或「第51课」这样的标题行；补充上一节时不用标题",
                    "Start a new section with a title like \"Lesson 51 …\" or \"第51课\"; plain text continues the last section"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text(bi("要追加的内容（长按粘贴）", "Text to append (long-press to paste)")) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = bi("${body.length} 字", "${body.length} characters"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}
