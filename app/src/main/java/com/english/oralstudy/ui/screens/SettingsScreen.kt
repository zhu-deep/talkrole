package com.english.oralstudy.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.english.oralstudy.Constants
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.data.settings.PracticeLanguage
import com.english.oralstudy.data.tts.TtsManager
import com.english.oralstudy.data.update.UpdateInfo
import com.english.oralstudy.data.update.UpdateManager
import com.english.oralstudy.ui.PracticeRole
import com.english.oralstudy.ui.viewmodel.ChatViewModel
import com.english.oralstudy.util.bi
import com.english.oralstudy.util.formatSpeed
import kotlinx.coroutines.launch

/**
 * 设置页
 * 按使用频率排序：界面语言、朗读引擎/语速/模型、自动朗读、纠错与难度、
 * API Key 与用量、数据、关于
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    // 本地编辑状态（初始值来自 AppSettings）
    var apiKeyInput by remember { mutableStateOf(AppSettings.apiKey) }
    var apiKeySaved by remember { mutableStateOf(false) }
    var apiKeyVisible by remember { mutableStateOf(false) }
    var apiKeySaveFailed by remember { mutableStateOf(false) }
    var ttsEngine by remember { mutableStateOf(AppSettings.ttsEngine) }
    var cosyKeyInput by remember { mutableStateOf(AppSettings.cosyVoiceApiKey) }
    var cosyKeySaved by remember { mutableStateOf(false) }
    var cosyKeyVisible by remember { mutableStateOf(false) }
    var cosyKeySaveFailed by remember { mutableStateOf(false) }
    var cosyKeyInvalid by remember { mutableStateOf(false) }
    var speedLevel by remember { mutableIntStateOf(AppSettings.ttsSpeedLevel) }
    var autoSpeak by remember { mutableStateOf(AppSettings.autoSpeak) }
    var cloudAutoSpeakFull by remember { mutableStateOf(AppSettings.cloudAutoSpeakFullReply) }
    var allowMobileData by remember { mutableStateOf(AppSettings.allowMobileDataDownload) }
    var strictness by remember { mutableStateOf(AppSettings.correctionStrictness) }
    var difficulty by remember { mutableStateOf(AppSettings.difficulty) }
    var chinesePinyin by remember { mutableStateOf(AppSettings.chinesePinyin) }
    var sectionInfo by remember { mutableStateOf<SettingsInfo?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var dataCleared by remember { mutableStateOf(false) }
    var showDeleteModelConfirm by remember { mutableStateOf(false) }
    var previewRole by remember { mutableStateOf<String?>(null) }
    val previewScope = rememberCoroutineScope()
    DisposableEffect(Unit) {
        onDispose { TtsManager.stop() }
    }

    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
                ?: bi("未知", "Unknown")
        } catch (e: Exception) {
            bi("未知", "Unknown")
        }
    }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateChecking by remember { mutableStateOf(false) }
    var updateDownloading by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var updateMessage by remember { mutableStateOf<String?>(null) }
    var downloadedApk by remember { mutableStateOf<java.io.File?>(null) }

    fun checkUpdate() {
        if (updateChecking) return
        updateChecking = true
        updateMessage = null
        previewScope.launch {
            try {
                val info = UpdateManager.check(versionName)
                if (info == null) {
                    updateMessage = bi("已是最新版本", "You're up to date")
                } else {
                    downloadedApk = null
                    updateInfo = info
                }
            } catch (e: Exception) {
                updateMessage = bi(
                    "检查更新失败，请检查网络后重试",
                    "Update check failed. Check your network and retry."
                )
            } finally {
                updateChecking = false
            }
        }
    }

    fun startDownloadAndInstall(info: UpdateInfo) {
        val cached = downloadedApk
        if (cached != null && cached.exists()) {
            UpdateManager.install(context, cached)
            return
        }
        if (!context.packageManager.canRequestPackageInstalls()) {
            updateMessage = bi(
                "请先允许本应用安装未知应用，返回后再次点“下载并安装”",
                "Allow installing unknown apps for TalkRole, then tap Download again."
            )
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
            )
            return
        }
        if (updateDownloading) return
        updateDownloading = true
        updateProgress = 0L to info.sizeBytes
        previewScope.launch {
            try {
                val apk = UpdateManager.download(context, info) { done, total ->
                    updateProgress = done to total
                }
                downloadedApk = apk
                updateInfo = null
                UpdateManager.install(context, apk)
            } catch (e: Exception) {
                updateMessage = bi(
                    "下载失败，请检查网络后重试",
                    "Download failed. Check your network and retry."
                )
            } finally {
                updateDownloading = false
                updateProgress = null
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(bi("设置", "Settings")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = bi("返回", "Back"))
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            // ========== 界面语言（只影响按钮/菜单/提示，不影响 AI 回复语言） ==========
            SettingsSectionTitle(bi("界面语言", "App language"))
            // 一行两个选项，省出首屏空间
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = AppSettings.uiLanguage == AppSettings.LANG_ZH,
                        onClick = {
                            if (AppSettings.uiLanguage != AppSettings.LANG_ZH) {
                                AppSettings.uiLanguage = AppSettings.LANG_ZH
                                (context as? android.app.Activity)?.recreate()
                            }
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "中文", style = MaterialTheme.typography.bodyLarge)
                }
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = AppSettings.uiLanguage == AppSettings.LANG_EN,
                        onClick = {
                            if (AppSettings.uiLanguage != AppSettings.LANG_EN) {
                                AppSettings.uiLanguage = AppSettings.LANG_EN
                                (context as? android.app.Activity)?.recreate()
                            }
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "English", style = MaterialTheme.typography.bodyLarge)
                }
            }

            SettingsDivider()

            // ========== 朗读引擎（离线 / 云端·标准 / 云端·情感） ==========
            SettingsSectionTitle(bi("朗读引擎", "Voice engine"))
            SettingsRadioRow(
                text = bi("离线朗读（免费·无需网络）", "Offline (free, no network needed)"),
                selected = ttsEngine == Constants.TTS_ENGINE_OFFLINE,
                onClick = {
                    ttsEngine = Constants.TTS_ENGINE_OFFLINE
                    AppSettings.ttsEngine = Constants.TTS_ENGINE_OFFLINE
                    TtsManager.refreshProvider()
                }
            )
            SettingsRadioRow(
                text = bi("云端朗读·标准（发音地道，1 元/万字符）", "Cloud standard · ¥1/10k chars"),
                selected = ttsEngine == Constants.TTS_ENGINE_COSYVOICE,
                onClick = {
                    ttsEngine = Constants.TTS_ENGINE_COSYVOICE
                    AppSettings.ttsEngine = Constants.TTS_ENGINE_COSYVOICE
                    TtsManager.refreshProvider()
                }
            )
            SettingsRadioRow(
                text = bi("云端朗读·情感（自动带感情，2 元/万字符）", "Cloud emotive · ¥2/10k chars"),
                selected = ttsEngine == Constants.TTS_ENGINE_MINIMAX,
                onClick = {
                    ttsEngine = Constants.TTS_ENGINE_MINIMAX
                    AppSettings.ttsEngine = Constants.TTS_ENGINE_MINIMAX
                    TtsManager.refreshProvider()
                }
            )
            if (ttsEngine == Constants.TTS_ENGINE_MINIMAX) {
                Text(
                    text = bi(
                        "情感朗读会根据回复内容自动带上高兴、温柔、耐心等语气，更像真人。",
                        "Emotive voice matches happy, gentle or patient tones to the reply, sounding more human. "
                    ) + if (AppSettings.chinesePractice) {
                        bi(
                            "音色随陪练角色自动切换：老师=普通话女播、同学=清亮女声、朋友=沉稳男播。",
                            "Voice follows the tutor role: teacher = Mandarin news anchor, classmate = crisp female, friend = steady male announcer."
                        )
                    } else {
                        bi(
                            "音色随陪练角色自动切换：老师=优雅女声、同学=轻柔女声、朋友=稳重男声。请逐角色试听确认口音。",
                            "Voice follows the tutor role: teacher = graceful female, classmate = soft female, friend = steady male. Preview each role to confirm the accent."
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            if (ttsEngine != Constants.TTS_ENGINE_OFFLINE) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = cosyKeyInput,
                    onValueChange = {
                        cosyKeyInput = it
                        cosyKeySaved = false
                        cosyKeySaveFailed = false
                        cosyKeyInvalid = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(bi("百炼 API Key（云端朗读共用）", "Bailian API key (for cloud speech)")) },
                    placeholder = { Text("sk-...") },
                    singleLine = true,
                    visualTransformation = if (cosyKeyVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { cosyKeyVisible = !cosyKeyVisible }) {
                            Icon(
                                imageVector = if (cosyKeyVisible) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = if (cosyKeyVisible) bi("隐藏", "Hide") else bi("显示", "Show")
                            )
                        }
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = {
                        val candidate = cosyKeyInput.trim()
                        cosyKeyInvalid = candidate.isNotEmpty() &&
                            !AppSettings.isValidCloudTtsKey(candidate)
                        cosyKeySaved = !cosyKeyInvalid &&
                            AppSettings.saveCosyVoiceKey(candidate)
                        cosyKeySaveFailed = !cosyKeySaved && !cosyKeyInvalid
                        if (cosyKeySaved) TtsManager.refreshProvider()
                    }) {
                        Text(bi("保存", "Save"))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            AppSettings.saveCosyVoiceKey("")
                            cosyKeyInput = ""
                            cosyKeySaved = false
                            cosyKeyInvalid = false
                            cosyKeySaveFailed = false
                            TtsManager.refreshProvider()
                        },
                        enabled = cosyKeyInput.isNotEmpty()
                    ) {
                        Text(bi("清除", "Clear"))
                    }
                    if (cosyKeySaved) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = bi("已保存", "Saved"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (cosyKeyInvalid || cosyKeySaveFailed) {
                    Text(
                        text = if (cosyKeyInvalid) {
                            bi(
                                "Key 格式不正确：只能包含英文、数字和常见符号，不能有中文、空格或换行",
                                "Invalid key: use ASCII letters, digits and common symbols only; no Chinese, spaces or line breaks."
                            )
                        } else {
                            bi(
                                "保存失败：本机加密出错，请重试",
                                "Save failed: encryption error, please retry"
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Text(
                    text = if (ttsEngine == Constants.TTS_ENGINE_MINIMAX) {
                        bi(
                            "按字符计费，2 元/万字符（一条 300 字符的回复约 0.06 元）；已缓存的句子重听不扣费。" +
                                    "Key 经系统加密只存本机；没填 Key 时会自动退回离线朗读。",
                            "¥2 per 10k characters (a 300-character reply ≈ ¥0.06); cached sentences replay free. " +
                                    "The key is stored encrypted on this device only; without it, offline voice is used."
                        )
                    } else {
                        // 云端音色分中英文两套，只报英文那套名字会让练中文的人以为要用英文腔
                        val roleVoices = if (AppSettings.chinesePractice) {
                            bi(
                                "音色随陪练角色自动切换：老师=标准普通话女声、同学=甜美女声、朋友=磁性男声。",
                                "Voice follows the tutor role: teacher = standard Mandarin female, " +
                                        "classmate = sweet female, friend = resonant male. "
                            )
                        } else {
                            bi(
                                "音色随陪练角色自动切换：老师=明亮美式女声、同学=偏低美式女声、朋友=美式男声。",
                                "Voice follows the tutor role: teacher = bright American female, " +
                                        "classmate = lower American female, friend = American male. "
                            )
                        }
                        roleVoices + bi(
                            "按字符计费，1 元/万字符（一条 300 字符的回复约 0.03 元）；已缓存的句子重听不扣费。" +
                                    "Key 经系统加密只存本机；没填 Key 时会自动退回离线朗读。",
                            "¥1 per 10k characters (a 300-character reply ≈ ¥0.03); cached sentences replay free. " +
                                    "The key is stored encrypted on this device only; without it, offline voice is used."
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            // 试听：不用发消息就能比较当前引擎的声音。句子跟着练习语言走，
            // 练中文时用英文句子试听等于没试听（中文音色根本不会被读到）
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = bi("分别试听三个角色的当前引擎音色", "Preview each role's current engine voice"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            Spacer(modifier = Modifier.height(4.dp))
            PracticeRole.entries.forEach { role ->
                OutlinedButton(
                    onClick = {
                        TtsManager.stop()
                        previewRole = role.id
                        previewScope.launch {
                            try {
                                TtsManager.getProvider().speak(
                                    if (AppSettings.chinesePractice)
                                        "你好！今天说得很好，我们再练一遍这句中文吧。"
                                    else
                                        "Hello! You did a great job today. Let's practice English together, okay?",
                                    roleOverride = role.id
                                )
                            } finally {
                                if (previewRole == role.id) previewRole = null
                            }
                        }
                    },
                    enabled = previewRole == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Text(
                        if (previewRole == role.id) bi("正在试听…", "Previewing…")
                        else bi("试听${role.label}", "Preview ${role.englishName}")
                    )
                }
            }

            SettingsDivider()

            // ========== 朗读语速（5 档，规则5） ==========
            SettingsSectionTitle(bi("朗读语速", "Speech speed"))
            Constants.TTS_SPEED_OPTIONS.forEachIndexed { index, speed ->
                SettingsRadioRow(
                    text = String.format(java.util.Locale.getDefault(), "%.2fx", speed) +
                            if (index == Constants.TTS_SPEED_DEFAULT_INDEX) bi("（正常）", " (normal)") else "",
                    selected = speedLevel == index,
                    onClick = {
                        speedLevel = index
                        AppSettings.ttsSpeedLevel = index
                    }
                )
            }

            SettingsDivider()

            // ========== 离线语音模型（Kokoro 下载/删除，规则7/8） ==========
            SettingsSectionTitle(bi("离线语音模型", "Offline voice model"))
            if (uiState.ttsModelReady) {
                Text(
                    // 已下载的音色范围跟着练习语言走，和下载页说法一致
                    text = if (AppSettings.chinesePractice) bi(
                        "离线语音模型已下载（英文 + 中文音色）",
                        "Offline voice model downloaded (English + Chinese voices)"
                    ) else bi(
                        "离线语音模型已下载（英文音色）",
                        "Offline voice model downloaded (English voices)"
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                // 规则8：降级方案在设置页提示。下过一部分（含切到练中文要补词典）时
                // 不能说"未下载"，否则用户以为之前白下了
                val done = uiState.modelDownloadedBytes / 1_000_000
                val total = uiState.modelTotalBytes / 1_000_000
                Text(
                    text = if (uiState.modelDownloadedBytes > 0) bi(
                        "离线模型还没下完（已下 $done/$total MB），完成后可使用离线朗读",
                        "Offline model isn't complete ($done of $total MB done); offline voice will be available when finished"
                    ) else bi(
                        "未下载离线语音模型，可使用云端或系统朗读",
                        "Offline voice model not downloaded; use cloud or system speech"
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (uiState.isModelDownloading) {
                val total = uiState.modelTotalBytes.coerceAtLeast(1)
                val progress = uiState.modelDownloadedBytes.toFloat() / total.toFloat()
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = bi(
                        "下载中 ${uiState.modelDownloadedBytes / 1_000_000}MB / " +
                                "${total / 1_000_000}MB（${(progress * 100).toInt()}%）· ${formatSpeed(uiState.modelDownloadSpeed)}",
                        "Downloading ${uiState.modelDownloadedBytes / 1_000_000}MB / " +
                                "${total / 1_000_000}MB (${(progress * 100).toInt()}%) · ${formatSpeed(uiState.modelDownloadSpeed)}"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(top = 4.dp)
                )
                uiState.modelDownloadError?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { viewModel.cancelModelDownload() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(bi("暂停下载", "Pause download"))
                }
            } else if (!uiState.ttsModelReady) {
                Button(
                    onClick = { viewModel.startModelDownload() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (uiState.modelDownloadedBytes > 0) bi(
                            "继续下载模型（还需约${((uiState.modelTotalBytes - uiState.modelDownloadedBytes) / 1_000_000).coerceAtLeast(1)}MB）",
                            "Resume download (~${((uiState.modelTotalBytes - uiState.modelDownloadedBytes) / 1_000_000).coerceAtLeast(1)}MB left)"
                        )
                        else if (allowMobileData) bi(
                            "下载模型（约${uiState.modelTotalBytes / (1024 * 1024)}MB，可用移动流量）",
                            "Download model (~${uiState.modelTotalBytes / (1024 * 1024)}MB, mobile data allowed)"
                        )
                        else bi(
                            "下载模型（约${uiState.modelTotalBytes / (1024 * 1024)}MB，仅Wi-Fi）",
                            "Download model (~${uiState.modelTotalBytes / (1024 * 1024)}MB, Wi-Fi only)"
                        )
                    )
                }
                uiState.modelDownloadError?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            } else {
                Button(
                    onClick = { showDeleteModelConfirm = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        bi(
                            "删除模型（释放约${uiState.modelTotalBytes / 1_000_000}MB 空间）",
                            "Delete model (frees ~${uiState.modelTotalBytes / 1_000_000}MB)"
                        )
                    )
                }
            }

            // 模型 362MB，默认只允许 Wi-Fi 下载；打开后允许走移动流量，不再逐次询问
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(bi("允许使用移动流量下载", "Allow mobile data download"), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = bi(
                            "打开后可用移动流量下载离线模型（约${uiState.modelTotalBytes / (1024 * 1024)}MB）；" +
                                    "关闭时只在 Wi-Fi 下下载",
                            "When on, the voice model (~${uiState.modelTotalBytes / (1024 * 1024)}MB) may download over mobile data; " +
                                    "when off, Wi-Fi only"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Switch(
                    checked = allowMobileData,
                    onCheckedChange = {
                        allowMobileData = it
                        AppSettings.allowMobileDataDownload = it
                    }
                )
            }

            SettingsDivider()

            // ========== AI 自动朗读 ==========
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(bi("AI 自动朗读", "Auto-read AI replies"), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = bi(
                            "离线读整条回复；云端默认优先读双引号里的示范句，没有示范句时读整条。" +
                                    "点气泡上的喇叭可整条重读，云端按整条字符计费",
                            "Offline reads the whole reply; cloud prefers quoted sample sentences, or reads the whole reply if none are quoted. " +
                                    "Tap a bubble's speaker to replay it all; cloud bills the full text"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Switch(
                    checked = autoSpeak,
                    onCheckedChange = {
                        autoSpeak = it
                        AppSettings.autoSpeak = it
                    }
                )
            }

            // 云端按字符计费，给一个"整条念"的开关；离线免费无需此项
            if (autoSpeak && ttsEngine != Constants.TTS_ENGINE_OFFLINE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(bi("云端也念整条回复", "Read full replies in cloud too"), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = bi(
                                "关闭时只念示范句（省钱，默认）；打开后每轮回复整条朗读，" +
                                        "一条 300 字符的回复约多花 0.03~0.06 元",
                                "Off means sample sentences only (cheaper, default); on reads every reply in full, " +
                                        "costing about ¥0.03~0.06 more per 300-character reply"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    Switch(
                        checked = cloudAutoSpeakFull,
                        onCheckedChange = {
                            cloudAutoSpeakFull = it
                            AppSettings.cloudAutoSpeakFullReply = it
                        }
                    )
                }
            }

            SettingsDivider()

            // ========== 纠错严格度 ==========
            val effectiveStrictness = if (difficulty == Constants.DIFFICULTY_BEGINNER) {
                AppSettings.STRICTNESS_LENIENT
            } else {
                strictness
            }
            SettingsSectionTitle(bi("纠错严格度", "Correction strictness"), onInfoClick = { sectionInfo = strictnessInfo() })
            SettingsRadioRow(
                text = bi(
                    "宽松（只纠重大错误，多鼓励）${if (difficulty == Constants.DIFFICULTY_BEGINNER) bi(" · 入门时生效", " · Active for Beginner") else ""}",
                    "Lenient (major errors, more encouragement)${if (difficulty == Constants.DIFFICULTY_BEGINNER) " · Active for Beginner" else ""}"
                ),
                selected = effectiveStrictness == AppSettings.STRICTNESS_LENIENT,
                onClick = {
                    strictness = AppSettings.STRICTNESS_LENIENT
                    AppSettings.correctionStrictness = strictness
                }
            )
            SettingsRadioRow(
                text = bi("标准（纠正明显语法和用词错误）", "Standard (fix grammar and wording)"),
                selected = effectiveStrictness == AppSettings.STRICTNESS_STANDARD,
                enabled = difficulty != Constants.DIFFICULTY_BEGINNER,
                onClick = {
                    strictness = AppSettings.STRICTNESS_STANDARD
                    AppSettings.correctionStrictness = strictness
                }
            )
            SettingsRadioRow(
                text = bi("严格（纠正所有错误和不地道表达）", "Strict (all errors and phrasing)"),
                selected = effectiveStrictness == AppSettings.STRICTNESS_STRICT,
                enabled = difficulty != Constants.DIFFICULTY_BEGINNER,
                onClick = {
                    strictness = AppSettings.STRICTNESS_STRICT
                    AppSettings.correctionStrictness = strictness
                }
            )
            if (difficulty == Constants.DIFFICULTY_BEGINNER) {
                Text(
                    text = bi(
                        "入门难度实际按「宽松」纠正。你之前选择的严格度会保留，切回其他难度后恢复。",
                        "Beginner practice actually uses Lenient corrections. Your previous choice is saved and returns when you select another difficulty."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            SettingsDivider()

            // ========== 难度选择 ==========
            SettingsSectionTitle(bi("难度选择", "Difficulty"), onInfoClick = { sectionInfo = difficultyInfo() })
            SettingsRadioRow(
                text = bi("入门（基础词汇 · 短句）", "Beginner (basic vocabulary, short sentences)"),
                selected = difficulty == Constants.DIFFICULTY_BEGINNER,
                onClick = {
                    difficulty = Constants.DIFFICULTY_BEGINNER
                    AppSettings.difficulty = difficulty
                }
            )
            SettingsRadioRow(
                text = bi("初级（日常词汇 · 完整句）", "Elementary (everyday vocabulary, full sentences)"),
                selected = difficulty == Constants.DIFFICULTY_ELEMENTARY,
                onClick = {
                    difficulty = Constants.DIFFICULTY_ELEMENTARY
                    AppSettings.difficulty = difficulty
                }
            )
            SettingsRadioRow(
                text = bi("中级（丰富词汇 · 复合句）", "Intermediate (richer vocabulary, compound sentences)"),
                selected = difficulty == Constants.DIFFICULTY_INTERMEDIATE,
                onClick = {
                    difficulty = Constants.DIFFICULTY_INTERMEDIATE
                    AppSettings.difficulty = difficulty
                }
            )
            SettingsRadioRow(
                text = bi("高级（高级词汇 · 复杂句）", "Advanced · idioms, complex sentences"),
                selected = difficulty == Constants.DIFFICULTY_ADVANCED,
                onClick = {
                    difficulty = Constants.DIFFICULTY_ADVANCED
                    AppSettings.difficulty = difficulty
                }
            )
            Text(
                text = bi(
                    "难度只影响 AI 的用词和句子长度；纠错方式由上方「纠错严格度」决定，选入门时固定按宽松纠",
                    "Difficulty affects only the AI's wording and sentence length; corrections follow the setting above, and Beginner is forced lenient."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )

            if (uiState.practiceLanguage == PracticeLanguage.ZH) {
                SettingsDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(bi("中文拼音标注", "Pinyin annotations"), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = bi(
                                "开启后老师、同学、朋友都会在中文示范句后附拼音；关闭后只显示汉字。朗读时不会拼读拼音。",
                                "When on, all three roles add pinyin after Chinese sample sentences; when off, only characters are shown. Pinyin is never spelled out in speech."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    Switch(
                        checked = chinesePinyin,
                        onCheckedChange = {
                            chinesePinyin = it
                            AppSettings.chinesePinyin = it
                        }
                    )
                }
            }

            SettingsDivider()

            // ========== API Key 与今日用量（不常用，放底部避免误触） ==========
            SettingsSectionTitle(bi("API Key 与今日用量", "API key & daily usage"))
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = {
                    apiKeyInput = it
                    apiKeySaved = false
                    apiKeySaveFailed = false
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("DeepSeek API Key") },
                placeholder = { Text("sk-...") },
                singleLine = true,
                visualTransformation = if (apiKeyVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = { apiKeyVisible = !apiKeyVisible }) {
                        Icon(
                            imageVector = if (apiKeyVisible) {
                                Icons.Outlined.VisibilityOff
                            } else {
                                Icons.Outlined.Visibility
                            },
                            contentDescription = if (apiKeyVisible) bi("隐藏", "Hide") else bi("显示", "Show")
                        )
                    }
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    apiKeySaved = AppSettings.saveApiKey(apiKeyInput.trim())
                    apiKeySaveFailed = !apiKeySaved
                }) {
                    Text(bi("保存", "Save"))
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = {
                        AppSettings.saveApiKey("")
                        apiKeyInput = ""
                        apiKeySaved = false
                    },
                    enabled = apiKeyInput.isNotEmpty()
                ) {
                    Text(bi("清除", "Clear"))
                }
                if (apiKeySaved) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = bi("已保存", "Saved"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (apiKeySaveFailed) {
                Text(
                    text = bi(
                            "保存失败：本机加密出错，请重试",
                            "Save failed: encryption error, please retry"
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Text(
                text = bi(
                    "用于调用 DeepSeek 对话接口。Key 经系统 Keystore 加密后只存本机，" +
                            "界面和日志只显示打码形式（sk-a****9f21），卸载即清除。",
                    "Used for the DeepSeek chat API. The key is encrypted with the system Keystore " +
                            "and stored only on this device; screens and logs show it masked " +
                            "(sk-a****9f21). Uninstalling removes it."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = 4.dp)
            )

            // 今日对话用量（本地统计；按调用时刻的高峰/空闲价折算，重听缓存不涉及）
            val llmToday = AppSettings.todayLlmUsage()
            Text(
                text = if (llmToday.isEmpty) {
                    bi(
                        "今日对话用量：0 tokens（聊几句后在这里显示）",
                        "Today's chat usage: 0 tokens (shown here after you chat)"
                    )
                } else {
                    bi(
                        "今日对话用量：输入 ${llmToday.inputTokens} · 输出 ${llmToday.outputTokens} tokens ≈ ",
                        "Today's chat usage: input ${llmToday.inputTokens} · output ${llmToday.outputTokens} tokens ≈ "
                    ) +
                            if (llmToday.costYuan < 0.01) {
                                bi("不到 0.01 元", "Under ¥0.01")
                            } else {
                                String.format(
                                    java.util.Locale.getDefault(),
                                    bi("%.2f 元", "¥%.2f"),
                                    llmToday.costYuan
                                )
                            }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = 8.dp)
            )

            // 今日云端用量（本地统计；按平台返回的计费字符累计，重听缓存音频不计费）
            val (cosyCharsToday, miniMaxCharsToday) = AppSettings.todayCloudUsage()
            Text(
                text = if (cosyCharsToday == 0 && miniMaxCharsToday == 0) {
                    bi("今日云端朗读：0 计费字符（重听缓存不收费）",
                        "Cloud speech today: 0 billed characters (cached replays are free)")
                } else {
                    bi(
                        "今日云端朗读：标准 $cosyCharsToday 计费字符 ≈ ",
                        "Cloud speech today: standard $cosyCharsToday chars ≈ "
                    ) +
                            formatYuan(cosyCharsToday / 10000.0 * Constants.COSYVOICE_PRICE_PER_10K) +
                            bi(
                                " · 情感 $miniMaxCharsToday 计费字符 ≈ ",
                                " · emotive $miniMaxCharsToday chars ≈ "
                            ) +
                            formatYuan(miniMaxCharsToday / 10000.0 * Constants.MINIMAX_PRICE_PER_10K) +
                            bi("（汉字每个计 2 个字符）", " (2 characters per Chinese character)")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = 8.dp)
            )

            Text(
                text = bi(
                    "DeepSeek Key 用于 AI 对话；云端朗读的百炼 Key 在上方「朗读引擎」里",
                    "The DeepSeek key is for AI chat; the Bailian key for cloud voice is under Voice engine above"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(top = 8.dp)
            )

            SettingsDivider()

            // ========== 清空数据 ==========
            SettingsSectionTitle(bi("数据管理", "Data"))
            Button(
                onClick = { showClearConfirm = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(bi("清空所有数据", "Clear all data"))
            }
            if (dataCleared) {
                Text(
                    text = bi("已清空", "Cleared"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            SettingsDivider()

            // ========== 关于 ==========
            SettingsSectionTitle(bi("关于", "About"))
            Text(
                text = "TalkRole v$versionName",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = ::checkUpdate,
                enabled = !updateChecking
            ) {
                Text(
                    if (updateChecking) {
                        bi("正在检查…", "Checking…")
                    } else {
                        bi("检查更新", "Check for updates")
                    }
                )
            }
            updateMessage?.let { message ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    // 发现新版本
    updateInfo?.let { info ->
        AlertDialog(
            onDismissRequest = { if (!updateDownloading) updateInfo = null },
            title = { Text(bi("发现新版本", "Update available")) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        bi(
                            "当前版本 v$versionName\n最新版本 v${info.version}",
                            "Current v$versionName\nLatest v${info.version}"
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        bi("更新内容", "What's new"),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = info.notes.ifBlank {
                            bi("本次更新包含问题修复与体验改进。", "Bug fixes and experience improvements.")
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (info.sizeBytes > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            bi(
                                "安装包：${formatFileSize(info.sizeBytes)}",
                                "APK size: ${formatFileSize(info.sizeBytes)}"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    updateProgress?.let { (done, total) ->
                        Spacer(modifier = Modifier.height(12.dp))
                        if (total > 0) {
                            LinearProgressIndicator(
                                progress = { (done.toFloat() / total).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (total > 0) {
                                "${done * 100 / total}%"
                            } else {
                                formatFileSize(done)
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { startDownloadAndInstall(info) },
                    enabled = !updateDownloading
                ) {
                    Text(
                        if (updateDownloading) {
                            bi("下载中…", "Downloading…")
                        } else {
                            bi("下载并安装", "Download and install")
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { updateInfo = null },
                    enabled = !updateDownloading
                ) {
                    Text(bi("取消", "Cancel"))
                }
            }
        )
    }

    // 删除模型确认对话框
    if (showDeleteModelConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteModelConfirm = false },
            title = { Text(bi("删除离线语音模型", "Delete voice model")) },
            text = {
                Text(
                    bi(
                        "删除后本地离线朗读不可用，将改用手机自带朗读（效果较机械）。之后可重新下载。确定删除吗？",
                        "After deleting, offline voice is unavailable and the phone's built-in voice (more robotic) is used. You can download again later. Delete?"
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteModelConfirm = false
                    viewModel.deleteTtsModel()
                }) {
                    Text(bi("删除", "Delete"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteModelConfirm = false }) {
                    Text(bi("取消", "Cancel"))
                }
            }
        )
    }

    // 清空数据确认对话框
    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(bi("清空所有数据", "Clear all data")) },
            text = {
                Text(
                    bi(
                        "将删除所有文档、会话和消息记录，且无法恢复。\n设置项（API Key、语速等）会保留。\n确定继续吗？",
                        "All documents, conversations and messages will be deleted and cannot be recovered.\n" +
                                "Settings (API key, speed, etc.) are kept.\nContinue?"
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    viewModel.clearAllData {
                        dataCleared = true
                    }
                }) {
                    Text(bi("清空", "Clear"), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(bi("取消", "Cancel"))
                }
            }
        )
    }

    // 难度 / 纠错严格度的规则说明，版式同抽屉里角色说明的问号弹窗
    sectionInfo?.let { info ->
        AlertDialog(
            onDismissRequest = { sectionInfo = null },
            title = { Text(info.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    info.paragraphs.forEach { paragraph ->
                        Text(
                            text = paragraph,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { sectionInfo = null }) {
                    Text(bi("知道了", "Got it"))
                }
            }
        )
    }
}

/**
 * 设置分区标题，传 onInfoClick 则标题右侧带问号（与抽屉各项同一交互）
 */
@Composable
private fun SettingsSectionTitle(title: String, onInfoClick: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        if (onInfoClick != null) {
            IconButton(onClick = onInfoClick, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                    contentDescription = bi("$title 说明", "$title info"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/** 说明弹窗内容：标题 + 若干段说明 */
private data class SettingsInfo(val title: String, val paragraphs: List<String>)

/** 纠错严格度规则：与 Constants 里的 EN/ZH_STRICTNESS_*_PROMPT 保持一致，改提示词要同步改这里 */
private fun strictnessInfo(): SettingsInfo {
    if (AppSettings.chinesePractice) {
        return SettingsInfo(
            bi("纠错严格度", "Correction strictness"),
            listOf(
                bi("宽松：每轮最多 1 处，只纠影响理解的大错。", "Lenient: up to 1 major error per turn."),
                bi("标准：每轮最多 1 处，纠正明显错误并简述原因。", "Standard: up to 1 clear error per turn, with brief reasons."),
                bi("严格：每轮最多 2 处，也纠正不自然的表达。", "Strict: up to 2 errors per turn, including unnatural phrasing."),
                bi("纠正放在回复开头，然后再进入课文内容。", "Corrections come at the start of the reply, before the passage content."),
                bi("同一错误不重复纠正；入门难度固定使用宽松。", "Repeated mistakes are not corrected again. Beginner always uses Lenient."),
                bi("纠错和解释都计入角色句数，装不下时最多增加 1 句。", "Corrections count toward the role's sentence limit, with at most one extra sentence.")
            )
        )
    }
    return SettingsInfo(
        bi("纠错严格度", "Correction strictness"),
        listOf(
            bi("宽松：每轮最多 1 处，只纠影响理解的大错。", "Lenient: up to 1 major error per turn."),
            bi("标准：每轮最多 1 处明显错误，只简述原因，不纠不地道表达。", "Standard: up to 1 clear error per turn with a brief reason; unnatural phrasing is not corrected."),
            bi("严格：每轮最多 2 处，语法错误和不地道表达都纠。", "Strict: up to 2 errors per turn, covering grammar and unnatural phrasing."),
            bi("纠错放在回复开头，然后再进入课文内容。", "Corrections come at the start of the reply, before the passage content."),
            bi("同一错误不重复纠正；入门难度固定使用宽松。", "Repeated mistakes are not corrected again. Beginner always uses Lenient."),
            bi("每处纠错压成 1 句，计入难度句数，严格档装不下时可多写 1 句。", "Each correction is packed into one sentence and counts toward the difficulty sentence range; Strict may add one sentence if needed.")
        )
    )
}

/** 难度规则：与 Constants 里的 EN/ZH_DIFFICULTY_PROMPT_* 保持一致，改提示词要同步改这里 */
private fun difficultyInfo(): SettingsInfo {
    if (AppSettings.chinesePractice) {
        return SettingsInfo(
            bi("难度选择", "Difficulty"),
            listOf(
                bi("入门 ≈ HSK1：每轮最多 4 句，每句最多 8 字，简单句。", "Beginner ≈ HSK1: up to 4 sentences per reply, up to 8 characters per sentence, simple sentences."),
                bi("初级 ≈ HSK2：每轮 4–5 句，每句最多 12 字，常用日常表达。", "Elementary ≈ HSK2: 4–5 sentences per reply, up to 12 characters per sentence, common daily expressions."),
                bi("中级 ≈ HSK3–4：每轮 4–6 句，每句约 20 字，用补语、把字句等。", "Intermediate ≈ HSK3–4: 4–6 sentences per reply, about 20 characters per sentence, complements and 把-sentences."),
                bi("高级 ≈ HSK5–6：每轮 4–7 句，用成语和复杂句，保持口语自然。", "Advanced ≈ HSK5–6: 4–7 sentences per reply, idioms and complex sentences, still conversational."),
                bi("每轮长度按句数控制，角色只决定语气；引用课文原句和短语不受单句字数限制。", "Reply length is controlled by sentence count; the role only sets the tone. Quoted passage sentences and phrases are exempt from the per-sentence character limit.")
            )
        )
    }
    return SettingsInfo(
        bi("难度选择", "Difficulty"),
        listOf(
            bi("入门 ≈ A1：每轮最多 4 句（无纠错时 3 句左右），单句最多 12 词，A1 高频词。", "Beginner ≈ A1: up to 4 sentences per reply (about 3 without corrections), up to 12 words per sentence, A1 high-frequency words."),
            bi("初级 ≈ A2：每轮 4–5 句，单句最多 20 词，可带从句和完成时。", "Elementary ≈ A2: 4–5 sentences per reply, up to 20 words per sentence, with clauses and perfect tenses."),
            bi("中级 ≈ B1–B2：每轮 4–6 句，单句最多 26 词，可用定语从句和被动。", "Intermediate ≈ B1–B2: 4–6 sentences per reply, up to 26 words per sentence, with relative clauses and passive voice."),
            bi("高级 ≈ B2–C1：每轮 4–7 句，单句最多 35 词，习语自然使用。", "Advanced ≈ B2–C1: 4–7 sentences per reply, up to 35 words per sentence, idioms used naturally."),
            bi("每轮长度按句数控制，角色只决定语气；引用课文原句和短语不受单句词数限制。", "Reply length is controlled by sentence count; the role only sets the tone. Quoted passage sentences and phrases are exempt from the per-sentence word limit.")
        )
    )
}

/**
 * 设置分区分割线
 */
@Composable
private fun SettingsDivider() {
    Spacer(modifier = Modifier.height(12.dp))
    HorizontalDivider()
    Spacer(modifier = Modifier.height(4.dp))
}

/**
 * 单选项行
 */
@Composable
private fun SettingsRadioRow(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        RadioButton(selected = selected, enabled = enabled, onClick = onClick)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 金额显示：不足 1 分钱时写「不到 0.01 元」，避免显示成 0.00 元像没花钱 */
private fun formatYuan(yuan: Double): String =
    if (yuan < 0.01) {
        bi("不到 0.01 元", "Under ¥0.01")
    } else {
        String.format(java.util.Locale.getDefault(), bi("%.2f 元", "¥%.2f"), yuan)
    }

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(
        java.util.Locale.getDefault(),
        "%.1f MB",
        bytes / (1024.0 * 1024.0)
    )
    bytes >= 1024L -> "${bytes / 1024} KB"
    else -> "$bytes B"
}
