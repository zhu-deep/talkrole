package com.english.oralstudy.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.english.oralstudy.Constants
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.ui.viewmodel.ChatViewModel
import com.english.oralstudy.util.bi
import com.english.oralstudy.util.formatSpeed

/**
 * TTS 离线模型引导页（规则7）
 * 仅首次启动显示；文案固定；进度条按实际下载字节计算，不显示预估时间
 * 仅 Wi-Fi 下载、断点续传；跳过则本地离线朗读不可用（降级系统 TTS）
 */
@Composable
fun TtsSetupScreen(viewModel: ChatViewModel) {
    val uiState by viewModel.uiState.collectAsState()

    val totalBytes = if (uiState.modelTotalBytes > 0) {
        uiState.modelTotalBytes
    } else {
        Constants.kokoroTotalBytes(AppSettings.chinesePractice)
    }
    val progress = if (totalBytes > 0) {
        uiState.modelDownloadedBytes.toFloat() / totalBytes.toFloat()
    } else {
        0f
    }

    Scaffold { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.GraphicEq,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = bi("下载离线语音模型", "Download voice model"),
                style = MaterialTheme.typography.headlineSmall
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 固定文案（规则7）：模型大小按实际清单总量展示，不写死预估下载时间。
            // 音色清单和下载渠道都跟着练习语言走：练英语只下 8 个文件，
            // 写"英文 + 中文音色"会让人以为要多等那 49MB
            val purposeLine = if (AppSettings.chinesePractice) {
                bi(
                    "为了获得自然的中文朗读效果，需要下载本地离线语音模型（英文 + 中文音色）。",
                    "For natural Chinese speech, download the offline voice model (English + Chinese voices)."
                )
            } else {
                bi(
                    "为了获得自然的英语朗读效果，需要下载本地离线语音模型（英文音色）。",
                    "For natural English speech, download the offline voice model (English voices)."
                )
            }
            val sizeLine = if (AppSettings.allowMobileDataDownload) {
                bi(
                    "\n\n模型大小约 ${formatMb(totalBytes)}，Wi-Fi 和移动流量都能下，中断后接着下。",
                    "\n\nAbout ${formatMb(totalBytes)}. Works over Wi-Fi or mobile data, and resumes where it stopped."
                )
            } else {
                bi(
                    "\n\n模型大小约 ${formatMb(totalBytes)}，默认只走 Wi-Fi（设置里可允许移动流量），中断后接着下。",
                    "\n\nAbout ${formatMb(totalBytes)}. Wi-Fi only by default (mobile data can be allowed in Settings), and it resumes where it stopped."
                )
            }
            Text(
                text = purposeLine + sizeLine,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(32.dp))

            if (uiState.isModelDownloading) {
                // 进度条按实际下载字节计算
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${formatMb(uiState.modelDownloadedBytes)} / ${formatMb(totalBytes)}" +
                            bi(
                                "（${(progress * 100).toInt()}%）",
                                " (${(progress * 100).toInt()}%)"
                            ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Text(
                    text = bi("速度 ${formatSpeed(uiState.modelDownloadSpeed)}", "Speed ${formatSpeed(uiState.modelDownloadSpeed)}"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                if (uiState.modelDownloadingFile.isNotBlank()) {
                    Text(
                        text = bi("正在下载：${uiState.modelDownloadingFile}", "Downloading: ${uiState.modelDownloadingFile}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
                OutlinedButton(
                    onClick = { viewModel.cancelModelDownload() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(bi("暂停下载", "Pause download"))
                }
            } else {
                Button(
                    onClick = { viewModel.startModelDownload() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (uiState.modelDownloadedBytes > 0) bi("继续下载", "Resume")
                        else bi("开始下载", "Start download")
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { viewModel.skipTtsSetup() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(bi("跳过", "Skip"))
                }
            }

            // 下载错误提示
            uiState.modelDownloadError?.let { error ->
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = bi(
                    "跳过后只能用系统朗读（较机械），之后可在 设置 → 离线语音模型 下载。",
                    "If you skip, the phone's built-in voice (more robotic) is used. " +
                            "You can download it later in Settings → Offline voice model."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * 字节数格式化为 MB（十进制，与 HuggingFace 页面显示口径一致）
 */
private fun formatMb(bytes: Long): String {
    return String.format(java.util.Locale.getDefault(), "%.0fMB", bytes / 1_000_000.0)
}
