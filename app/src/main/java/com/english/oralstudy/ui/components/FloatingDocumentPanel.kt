package com.english.oralstudy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.english.oralstudy.util.bi
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 悬浮在当前聊天上的课文浏览/编辑窗。
 * 不铺全屏遮罩，聊天和输入框仍在后面；顶部拖动条可移动。
 */
@Composable
fun FloatingDocumentPanel(
    documentName: String,
    loadText: suspend () -> String?,
    onSave: suspend (String) -> String?,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    val hasChanges = loaded && draft != (text ?: "")

    LaunchedEffect(Unit) {
        val loadedText = runCatching { loadText() }.getOrNull()
        if (loadedText.isNullOrBlank()) {
            error = bi("找不到原文，无法打开", "Source text not found")
        } else {
            text = loadedText
            draft = loadedText
        }
        loaded = true
    }
    LaunchedEffect(expanded) { offset = Offset.Zero }

    fun requestClose() {
        if (hasChanges) showDiscardConfirm = true else onDismiss()
    }

    fun save() {
        if (saving || draft.isBlank()) return
        scope.launch {
            saving = true
            error = null
            saved = false
            val failure = runCatching { onSave(draft) }.getOrElse {
                it.message ?: bi("保存失败", "Save failed")
            }
            if (failure == null) {
                text = draft
                editing = false
                saved = true
            } else {
                error = failure
            }
            saving = false
        }
    }

    val view = LocalView.current
    Dialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        LaunchedEffect(Unit) {
            (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
        val widthFraction = if (expanded) 0.97f else 0.94f
        val heightFraction = if (expanded) 0.92f else 0.60f
        val panelWidth = maxWidth * widthFraction
        val panelHeight = maxHeight * heightFraction
        val density = LocalDensity.current
        val maxShiftX = with(density) { ((maxWidth - panelWidth) / 2).toPx() }
        val maxShiftY = with(density) { ((maxHeight - panelHeight) / 2).toPx() }

        Card(
            modifier = Modifier
                .align(Alignment.Center)
                .offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }
                .width(panelWidth)
                .height(panelHeight)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(22.dp)
                ),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 18.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .pointerInput(maxShiftX, maxShiftY) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                offset = Offset(
                                    (offset.x + dragAmount.x).coerceIn(-maxShiftX, maxShiftX),
                                    (offset.y + dragAmount.y).coerceIn(-maxShiftY, maxShiftY)
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = documentName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (loaded && text != null) {
                        TextButton(
                            onClick = {
                                if (editing) {
                                    if (hasChanges) showDiscardConfirm = true else {
                                        draft = text ?: ""
                                        editing = false
                                        error = null
                                    }
                                } else {
                                    editing = true
                                    saved = false
                                }
                            },
                            enabled = !saving
                        ) {
                            Text(if (editing) bi("浏览", "View") else bi("编辑", "Edit"))
                        }
                    }
                    TextButton(
                        onClick = { expanded = !expanded },
                        enabled = loaded
                    ) {
                        Text(if (expanded) bi("收起", "Shrink") else bi("展开", "Expand"))
                    }
                    IconButton(onClick = { requestClose() }) {
                        Icon(Icons.Outlined.Close, contentDescription = bi("关闭", "Close"))
                    }
                }

                when {
                    !loaded -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }

                    text == null -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = error ?: bi("找不到原文", "Source text not found"),
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    editing -> OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            saved = false
                            error = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    )

                    else -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp)
                    ) {
                        SelectionContainer {
                            Text(
                                text = text ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                error?.takeIf { text != null }?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = bi("${draft.length} 字符", "${draft.length} chars"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    if (saved) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = bi("已保存", "Saved"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (editing) {
                        OutlinedButton(
                            onClick = {
                                draft = text ?: ""
                                editing = false
                                error = null
                                saved = false
                            },
                            enabled = !saving
                        ) {
                            Text(bi("取消", "Cancel"))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { save() },
                            enabled = !saving && draft.isNotBlank()
                        ) {
                            Text(if (saving) bi("保存中…", "Saving…") else bi("保存", "Save"))
                        }
                    }
                }
            }
        }
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text(bi("放弃修改？", "Discard changes?")) },
            text = { Text(bi("尚未保存的修改会丢失。", "Unsaved changes will be lost.")) },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardConfirm = false
                    onDismiss()
                }) {
                    Text(bi("放弃", "Discard"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text(bi("继续编辑", "Keep editing"))
                }
            }
        )
    }
}
