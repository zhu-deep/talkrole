package com.english.oralstudy.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Material 3 形状定义
 * 卡片/气泡统一 18dp 圆角；胶囊控件使用 100dp 全圆角。
 */
val Shapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

// 胶囊形（语言切换、Chapter 标签等），100dp 足够覆盖任意高度形成全圆角
val CapsuleShape = RoundedCornerShape(100.dp)