package com.english.oralstudy.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.annotation.DrawableRes
import com.english.oralstudy.util.bi

/**
 * 聊天气泡组件（视觉美化版，业务逻辑不变）
 * - AI 气泡：surface 背景，18dp 圆角左上轻收，喇叭内嵌气泡左下角
 * - 用户气泡：primaryContainer 背景，18dp 圆角右上轻收
 * - 两种气泡外侧贴一圈同色光晕 + 向下投影（我的青蓝、AI 紫），做出悬浮感
 * - 播放态：喇叭切换为暂停图标 + 光晕加深
 *
 * @param message 消息内容
 * @param isUser 是否用户消息
 * @param onSpeakClick 朗读/暂停按钮点击回调（AI 与用户消息都显示）
 * @param isPlaying 当前气泡是否正在朗读（驱动暂停图标与光晕）
 * @param isPaused 是否停在暂停位置（图标切回播放，再点从原处继续）
 * @param sourceLabel 朗读来源提示（如「云端·情感·老师」），仅播放态显示
 * @param avatarRes 当前陪练角色的头像，仅 AI 消息显示；空则不显示头像
 * @param modifier 修饰符
 */
@Composable
fun ChatBubble(
    message: String,
    isUser: Boolean,
    onSpeakClick: (() -> Unit)? = null,
    isPlaying: Boolean = false,
    isPaused: Boolean = false,
    sourceLabel: String? = null,
    @DrawableRes avatarRes: Int? = null,
    onLookupWord: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // 按设计稿：用户气泡淡青底深字，AI 气泡白卡片 + 细描边（暗色为深卡片）
    val bubbleColor = if (isUser) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }

    val textColor = if (isUser) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    // 光晕取参考图标里的两色：我是青蓝、AI 是紫；描边同色但更实
    val accentColor = if (isUser) Color(0xFF22D3EE) else Color(0xFF8B5CF6)

    // 投影用同色系深两档的颜色，只往下投，不往四周散
    val shadowTone = if (isUser) Color(0xFF0891B2) else Color(0xFF6D28D9)

    // 描边不再用灰线，改用同色实描边勾出气泡轮廓，颜色才“鲜明”
    val rimColor = accentColor.copy(alpha = 0.5f)

    // 18dp 圆角，靠说话人一侧上角轻收，形成对话指向感
    val bubbleShape = RoundedCornerShape(
        topStart = if (isUser) 18.dp else 6.dp,
        topEnd = if (isUser) 6.dp else 18.dp,
        bottomStart = 18.dp,
        bottomEnd = 18.dp
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        // AI 消息左侧显示当前陪练角色头像，像在和真人聊
        if (!isUser && avatarRes != null) {
            Image(
                painter = painterResource(avatarRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .padding(top = 2.dp, end = 8.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape)
            )
        }
        val displayText = remember(message, isUser) {
            if (isUser) AnnotatedString(message) else markCorrectionLines(message)
        }
        val lookupToolbar = remember { LookupTextToolbarState() }
        Box(
            modifier = Modifier.widthIn(max = if (!isUser && avatarRes != null) 292.dp else 320.dp)
        ) {
            // 光效层：不裁剪、允许画到气泡范围外，气泡本体随后盖住中心
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind { drawBubbleAura(bubbleShape, accentColor, shadowTone) }
            )
            Box(
                modifier = Modifier
                    .then(
                        if (isPlaying) {
                            Modifier.shadow(
                                elevation = 10.dp,
                                shape = bubbleShape,
                                ambientColor = accentColor.copy(alpha = 0.5f),
                                spotColor = accentColor.copy(alpha = 0.5f)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clip(bubbleShape)
                    .background(bubbleColor)
                    .border(1.dp, rimColor, bubbleShape)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Column {
                    // 长按选词：系统菜单替换为“全选/复制/查词”
                    CompositionLocalProvider(LocalTextToolbar provides lookupToolbar) {
                        SelectionContainer {
                            Text(
                                text = displayText,
                                color = textColor,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                    LookupSelectionMenu(lookupToolbar, onLookupWord)

                    // 喇叭内嵌气泡左下角，播放时切暂停图标并显示朗读来源
                    if (onSpeakClick != null) {
                        val interactionSource = remember { MutableInteractionSource() }
                        val pressed by interactionSource.collectIsPressedAsState()
                        val scale by animateFloatAsState(
                            targetValue = if (pressed) 0.9f else 1f,
                            label = "speakScale"
                        )
                        Row(
                            modifier = Modifier.padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onSpeakClick,
                                interactionSource = interactionSource,
                                modifier = Modifier
                                    .size(32.dp)
                                    .scale(scale)
                            ) {
                                Icon(
                                    imageVector = when {
                                        isPaused -> Icons.Outlined.PlayArrow
                                        isPlaying -> Icons.Outlined.Pause
                                        else -> Icons.Outlined.VolumeUp
                                    },
                                    contentDescription = when {
                                        isPaused -> bi("继续播放", "Resume")
                                        isPlaying -> bi("暂停", "Pause")
                                        else -> bi("朗读", "Read aloud")
                                    },
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (isPlaying && sourceLabel != null) {
                                Text(
                                    text = sourceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(start = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 纠错正确句独占一行并用括号包住；只加粗，不改变颜色或下划线 */
private fun markCorrectionLines(message: String): AnnotatedString = buildAnnotatedString {
    val lines = message.split('\n')
    var offset = 0
    lines.forEachIndexed { index, line ->
        append(line)
        val trimmed = line.trim()
        val wrapped = trimmed.length >= 3 && (
            (trimmed.startsWith("（") && trimmed.endsWith("）")) ||
                (trimmed.startsWith("(") && trimmed.endsWith(")"))
            )
        if (wrapped) {
            val start = offset + line.indexOf(trimmed)
            addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, start + trimmed.length)
        }
        if (index < lines.lastIndex) append('\n')
        offset += line.length + 1
    }
}

/**
 * 气泡光效：贴边同色光晕 + 只向下的深色投影，做出“离桌面一点点”的悬浮感。
 * 不用 blur/彩色阴影：前者要 Android 12+，后者只有 28+ 才认颜色；
 * 逐层扩大圆角矩形在所有系统版本上都能画。
 * 光晕最外只扩 1.8dp、投影只往下方落，相邻气泡之间不会把两种颜色搅到一起。
 */
private fun DrawScope.drawBubbleAura(shape: RoundedCornerShape, accent: Color, shadowTone: Color) {
    // RoundedCornerShape 的四个角是 CornerSize，需要按当前尺寸换算成像素
    val cornerPx = listOf(shape.topStart, shape.topEnd, shape.bottomStart, shape.bottomEnd)
        .maxOf { it.toPx(size, this) }
    val dp = 1.dp.toPx()

    // 投影：横向只扩 1~1.5dp，纵向从 +0.5dp 落到 +6dp，两层层层变淡
    drawRoundRect(
        color = shadowTone.copy(alpha = 0.12f),
        topLeft = Offset(-dp, dp * 0.5f),
        size = Size(size.width + dp * 2, size.height + dp),
        cornerRadius = CornerRadius(cornerPx + dp)
    )
    drawRoundRect(
        color = shadowTone.copy(alpha = 0.07f),
        topLeft = Offset(-dp * 1.5f, dp * 2.5f),
        size = Size(size.width + dp * 3, size.height + dp * 3.5f),
        cornerRadius = CornerRadius(cornerPx + dp * 1.5f)
    )

    // 光晕：内圈亮一点压住边缘，外圈很淡收尾，总外扩 1.8dp
    drawRoundRect(
        color = accent.copy(alpha = 0.22f),
        topLeft = Offset(-dp * 0.8f, -dp * 0.8f),
        size = Size(size.width + dp * 1.6f, size.height + dp * 1.6f),
        cornerRadius = CornerRadius(cornerPx + dp * 0.8f)
    )
    drawRoundRect(
        color = accent.copy(alpha = 0.10f),
        topLeft = Offset(-dp * 1.8f, -dp * 1.8f),
        size = Size(size.width + dp * 3.6f, size.height + dp * 3.6f),
        cornerRadius = CornerRadius(cornerPx + dp * 1.8f)
    )
}