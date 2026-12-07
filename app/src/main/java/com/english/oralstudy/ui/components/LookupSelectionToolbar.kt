package com.english.oralstudy.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.english.oralstudy.util.bi
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlin.math.roundToInt

/** 替换系统选择菜单：保留全选/复制，并增加查词 */
class LookupTextToolbarState : TextToolbar {
    var visible by mutableStateOf(false)
        private set
    var rect by mutableStateOf(Rect.Zero)
        private set

    private var copyAction: (() -> Unit)? = null
    private var selectAllAction: (() -> Unit)? = null

    override val status: TextToolbarStatus
        get() = if (visible) TextToolbarStatus.Shown else TextToolbarStatus.Hidden

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        this.rect = rect
        copyAction = onCopyRequested
        selectAllAction = onSelectAllRequested
        visible = true
    }

    override fun hide() {
        visible = false
    }

    fun performCopy() = copyAction?.invoke()

    fun performSelectAll() = selectAllAction?.invoke()
}

@Composable
fun LookupSelectionMenu(
    state: LookupTextToolbarState,
    onLookupWord: ((String) -> Unit)?
) {
    if (!state.visible) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Popup(
        popupPositionProvider = object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val x = state.rect.left.roundToInt()
                    .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
                val y = (state.rect.bottom.roundToInt() + 8)
                    .coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))
                return IntOffset(x, y)
            }
        },
        onDismissRequest = { state.hide() },
        properties = PopupProperties(focusable = true)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            tonalElevation = 8.dp,
            shadowElevation = 8.dp
        ) {
            Row(modifier = Modifier.padding(horizontal = 4.dp)) {
                TextButton(onClick = {
                    state.performSelectAll()
                    state.hide()
                }) {
                    Text(bi("全选", "Select all"), style = MaterialTheme.typography.labelLarge)
                }
                TextButton(onClick = {
                    state.performCopy()
                    state.hide()
                }) {
                    Text(bi("复制", "Copy"), style = MaterialTheme.typography.labelLarge)
                }
                if (onLookupWord != null) {
                    TextButton(onClick = {
                        state.performCopy()
                        state.hide()
                        scope.launch {
                            yield()
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val selected = clipboard.primaryClip
                                ?.takeIf { it.itemCount > 0 }
                                ?.getItemAt(0)
                                ?.coerceToText(context)
                                ?.toString()
                                .orEmpty()
                            onLookupWord(selected)
                        }
                    }) {
                        Text(bi("查词", "Define"), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
