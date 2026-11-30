package com.english.oralstudy.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * 录音波形 UI
 * 使用 Canvas 绘制简单柱状图
 */
@Composable
fun RecordingWaveform(
    amplitude: Int,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val maxAmplitude = 32768f // 16bit PCM 最大值

    Canvas(modifier = modifier.fillMaxSize()) {
        val canvasWidth = size.width
        val canvasHeight = size.height
        val barWidth = 4f
        val barSpacing = 2f
        val totalBars = (canvasWidth / (barWidth + barSpacing)).toInt()

        // 归一化振幅
        val normalizedAmplitude = (amplitude / maxAmplitude).coerceIn(0f, 1f)

        // 绘制柱状图
        for (i in 0 until totalBars) {
            val x = i * (barWidth + barSpacing)
            // 模拟波形：中间高，两边低，加上随机波动
            val centerFactor = 1f - Math.abs((i.toFloat() / totalBars) - 0.5f) * 2f
            val randomFactor = 0.5f + (Math.random() * 0.5f).toFloat()
            val barHeight = canvasHeight * normalizedAmplitude * centerFactor * randomFactor

            val y = (canvasHeight - barHeight) / 2f

            drawRect(
                color = primaryColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight)
            )
        }
    }
}
