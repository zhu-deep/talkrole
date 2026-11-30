package com.english.oralstudy.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * 全屏背景装饰（按设计稿）
 * 浅色：顶部青 → 中部白 → 底部淡紫的竖向渐变，再压左上青、右上紫两团柔光，最上层铺网格点阵；
 * 暗色：近黑底 + 顶部左右两道青紫极光，底部补一层淡青光，同样铺网格点阵。
 * 只从主色/辅助色混出深浅，不引入额外色相，切主题自动跟随。
 */
@Composable
fun AppBackground(modifier: Modifier = Modifier) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() < 0.5f
    val background = colorScheme.background
    val primary = colorScheme.primary
    val secondary = colorScheme.secondary
    val dotColor = colorScheme.onSurface.copy(alpha = if (isDark) 0.06f else 0.07f)
    val gridColor = colorScheme.onSurface.copy(alpha = if (isDark) 0.05f else 0.04f)

    // 竖向渐变：设计稿顶部偏青、底部偏紫
    val topTint = lerp(background, primary, if (isDark) 0.12f else 0.12f)
    val bottomTint = lerp(background, secondary, if (isDark) 0.09f else 0.09f)

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to topTint,
                    0.45f to background,
                    1f to bottomTint
                )
            )
        )

        if (isDark) {
            // 极光：左上青、右上紫，范围大、边缘平滑
            drawGlow(primary, alpha = 0.42f, center = Offset(size.width * 0.08f, -size.height * 0.02f), radius = size.width * 1.05f)
            drawGlow(secondary, alpha = 0.32f, center = Offset(size.width * 0.92f, -size.height * 0.08f), radius = size.width * 0.95f)
            drawGlow(secondary, alpha = 0.10f, center = Offset(size.width * 0.5f, size.height * 0.5f), radius = size.width * 1.3f)
            drawGlow(primary, alpha = 0.12f, center = Offset(size.width * 0.3f, size.height * 1.08f), radius = size.width * 1.1f)
        } else {
            // 浅色：柔光更淡，但可见
            drawGlow(primary, alpha = 0.16f, center = Offset(size.width * 0.12f, 0f), radius = size.width * 1.0f)
            drawGlow(secondary, alpha = 0.14f, center = Offset(size.width * 0.95f, size.height * 0.12f), radius = size.width * 0.9f)
            drawGlow(secondary, alpha = 0.10f, center = Offset(size.width * 0.55f, size.height * 1.05f), radius = size.width * 1.1f)
        }

        // 细网格 + 交点小圆点，铺在渐变与光晕之上
        val step = 24.dp.toPx()
        val stroke = 0.6.dp.toPx()
        var gx = 0f
        while (gx <= size.width) {
            drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = stroke)
            gx += step
        }
        var gy = 0f
        while (gy <= size.height) {
            drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = stroke)
            gy += step
        }

        val points = ArrayList<Offset>()
        var py = 0f
        while (py <= size.height) {
            var px = 0f
            while (px <= size.width) {
                points.add(Offset(px, py))
                px += step
            }
            py += step
        }
        drawPoints(
            points = points,
            pointMode = PointMode.Points,
            color = dotColor,
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

/**
 * 需要和聊天界面同一套背景的容器（抽屉等）
 * 背景先铺满，内容叠在上面；AppBackground 自带不透明渐变底色，
 * 所以外层容器可以用透明色，不会透出下面的聊天内容。
 */
@Composable
fun AppBackgroundContainer(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier) {
        AppBackground(modifier = Modifier.matchParentSize())
        content()
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlow(
    color: Color,
    alpha: Float,
    center: Offset,
    radius: Float
) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), Color.Transparent),
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )
}
