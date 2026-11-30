package com.english.oralstudy.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.english.oralstudy.data.local.entity.Lesson
import com.english.oralstudy.util.bi

/**
 * 跟读句选择面板
 * 默认只显示当前练习范围内的文本句子
 */
@Composable
fun SentencePickerDialog(
    lessons: List<Lesson>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    // 按标点切分句子
    val sentences = remember(lessons) {
        lessons.flatMap { lesson ->
            lesson.textContent
                .split(Regex("(?<=[.!?。！？])\\s*"))
                .map { it.trim() }
                .filter { it.isNotBlank() && it.length in 5..200 }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(bi("选择跟读句", "Pick a sentence")) },
        text = {
            if (sentences.isEmpty()) {
                Text(bi("当前练习范围内没有可选句子", "No sentences in this practice range"))
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                ) {
                    items(sentences) { sentence ->
                        Text(
                            text = sentence,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(sentence) }
                                .padding(vertical = 10.dp, horizontal = 4.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(bi("关闭", "Close"))
            }
        }
    )
}
