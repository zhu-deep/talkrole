package com.english.oralstudy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.english.oralstudy.data.dictionary.WordLookupState
import com.english.oralstudy.util.bi

@Composable
fun WordLookupDialog(
    state: WordLookupState,
    onDismiss: () -> Unit,
    onSpeak: (String) -> Unit
) {
    when (state) {
        is WordLookupState.Loading -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(bi("查词", "Dictionary")) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.width(22.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(bi("正在查询 ${state.word}…", "Looking up ${state.word}…"))
                }
            },
            confirmButton = {}
        )

        is WordLookupState.Error -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(state.word.ifBlank { bi("查词", "Dictionary") }) },
            text = { Text(state.message) },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text(bi("关闭", "Close")) }
            }
        )

        is WordLookupState.Success -> {
            val entry = state.entry
            AlertDialog(
                onDismissRequest = onDismiss,
                title = {
                    Text(entry.word.ifBlank { bi("查词", "Dictionary") })
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = entry.phonetic.ifBlank { "—" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = { onSpeak(entry.word) },
                                modifier = Modifier.padding(start = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.VolumeUp,
                                    contentDescription = bi("朗读单词", "Speak word"),
                                    tint = Color(0xFFD4AF37)
                                )
                            }
                        }
                        Text(
                            text = entry.meaning,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        entry.examples.take(2).forEachIndexed { index, example ->
                            Row(verticalAlignment = Alignment.Top) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${index + 1}. ${example.en}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (example.zh.isNotBlank()) {
                                        Text(
                                            text = example.zh,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { onSpeak(example.en) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.VolumeUp,
                                        contentDescription = bi("点读例句", "Read example"),
                                        tint = Color(0xFFD4AF37)
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text(bi("关闭", "Close")) }
                }
            )
        }
    }
}
