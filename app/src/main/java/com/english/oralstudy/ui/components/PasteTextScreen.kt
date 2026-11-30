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
import androidx.compose.ui.unit.dp
import com.english.oralstudy.util.bi

/**
 * 粘贴文本导入（全屏页面，覆盖在聊天界面上）
 *
 * 刻意不用 Dialog：小米等系统的 Dialog 窗口不跟随输入法/手势条 inset，
 * 键盘一弹底部按钮就被挤出屏幕。做成 Activity 内的全屏页面后，
 * 与聊天输入框共用同一套 windowInsets + imePadding，键盘、导航栏都不会挡住内容。
 *
 * 输入框本身长按就能粘贴，所以不再单独放「粘贴」按钮；
 * 「导入」放在标题栏右侧，键盘弹起也永远看得见
 */
@Composable
fun PasteTextScreen(
    onDismiss: () -> Unit,
    onConfirm: (title: String, text: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var titleEdited by remember { mutableStateOf(false) }

    fun syncTitle(text: String) {
        if (!titleEdited) {
            title = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(30).orEmpty()
        }
    }

    // 系统返回手势与右上角关闭按钮行为一致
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
                    text = bi("粘贴文本", "Paste text"),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onConfirm(title, body) },
                    enabled = body.isNotBlank()
                ) {
                    Text(bi("导入", "Import"))
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = bi("关闭", "Close"))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    titleEdited = true
                },
                label = { Text(bi("标题（可留空）", "Title (optional)")) },
                supportingText = {
                    Text(bi("留空时自动取正文第一行", "Blank uses the first line of the text"))
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = body,
                onValueChange = {
                    body = it
                    syncTitle(it)
                },
                label = { Text(bi("文本内容（长按粘贴）", "Text (long-press to paste)")) },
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