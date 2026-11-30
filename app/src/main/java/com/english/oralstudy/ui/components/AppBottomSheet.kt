package com.english.oralstudy.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

/**
 * 自绘底部弹层：420ms 展开、300ms 收起、先快后慢，和抽屉、分组展开同一套节奏；
 * 弹层滑入的同时内容再淡入上移。遮罩点击 / 返回键 / 顶部小把手下滑都能收起。
 * 用自绘代替 ModalBottomSheet：后者的弹簧动画时长不可调，和 App 其它过渡不一致
 */
@Composable
fun AppBottomSheet(
    open: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val progress = remember { Animatable(0f) }
    var visible by remember { mutableStateOf(false) }
    var sheetHeightPx by remember { mutableStateOf(1f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(open) {
        if (open) {
            visible = true
            // 首帧先把整棵树组合/测量/绘制出来，下一帧再开始滑入：
            // 否则动画开头几帧背着内容组合的成本，看起来就是一顿
            withFrameNanos { }
        }
        // 这台机器全屏重绘一帧要 20ms 上下，达不到 120Hz，切换频率固定且偏低；
        // 时长放慢后每帧位移更小，看起来反而顺——宁可慢一点，不要一顿一顿地滑
        progress.animateTo(
            targetValue = if (open) 1f else 0f,
            animationSpec = tween(
                durationMillis = if (open) 560 else 380,
                easing = FastOutSlowInEasing
            )
        )
        if (!open) visible = false
    }

    if (!visible) return

    BackHandler(enabled = open) { onDismiss() }

    Box(modifier = Modifier.fillMaxSize().zIndex(2f)) {
        // 遮罩随弹层一起淡入淡出，点一下收回。
        // 透明度直接画进矩形颜色（drawBehind），不套 graphicsLayer：整块全屏 alpha 图层
        // 会让 GPU 每帧多做一次离屏合成，120Hz 屏上正好撑破帧预算（实测每帧 22ms）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(Color.Black.copy(alpha = 0.45f * progress.value))
                }
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
        )

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { sheetHeightPx = it.height.coerceAtLeast(1).toFloat() }
                .graphicsLayer { translationY = (1f - progress.value) * size.height },
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(modifier = Modifier.navigationBarsPadding()) {
                // 顶部小把手：只在这里接收下滑手势，不和列表/内容滚动抢手势
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    val next = (progress.value - dragAmount / sheetHeightPx)
                                        .coerceIn(0f, 1f)
                                    scope.launch { progress.snapTo(next) }
                                },
                                onDragEnd = {
                                    if (progress.value >= 0.75f) {
                                        scope.launch { progress.animateTo(1f, tween(200)) }
                                    } else {
                                        onDismiss()
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                }

                // 内容跟着弹层轻微上移（只做位移，不做淡入：alpha < 1 会多一层离屏合成）
                Column(
                    modifier = Modifier.graphicsLayer {
                        translationY = (1f - progress.value) * 24f
                    },
                    content = content
                )
            }
        }
    }
}