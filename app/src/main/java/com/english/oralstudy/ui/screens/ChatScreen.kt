package com.english.oralstudy.ui.screens

import android.net.Uri
import android.widget.Toast

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.data.settings.ExplanationMode
import com.english.oralstudy.data.settings.PracticeLanguage
import com.english.oralstudy.data.tts.TtsInitStatus
import com.english.oralstudy.ui.PracticeRole
import com.english.oralstudy.ui.components.ChatBubble
import com.english.oralstudy.ui.components.ConversationHistorySheet
import com.english.oralstudy.ui.components.DocumentLibrarySheet
import com.english.oralstudy.ui.components.PasteTextScreen
import com.english.oralstudy.ui.components.AppendTextScreen
import com.english.oralstudy.data.local.entity.Document
import com.english.oralstudy.ui.components.PracticeRangeSelector
import com.english.oralstudy.ui.components.StatisticsSheet
import com.english.oralstudy.ui.theme.AppBackgroundContainer
import com.english.oralstudy.ui.theme.CapsuleShape
import com.english.oralstudy.ui.viewmodel.ChatViewModel
import com.english.oralstudy.ui.viewmodel.ErrorKind
import com.english.oralstudy.util.bi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val themeMode by AppSettings.themeModeFlow.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("") }

    // 语音输入入口已下线；底层 STT/AudioRecorder 能力暂时保留，供以后恢复。
    var showSettings by remember { mutableStateOf(false) }
    // 设置页返回后重新读一次：Key 是加密存储，不是可观察状态
    val hasChatKey = remember(showSettings) { AppSettings.apiKey.isNotBlank() }
    var drawerInfo by remember { mutableStateOf<DrawerInfo?>(null) }
    var langMenuExpanded by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var drawerOpen by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    // 追加编辑的目标文档；非 null 时全屏打开追加页
    var appendTarget by remember { mutableStateOf<Document?>(null) }
    // 文体推荐条：换文档或换推荐类型时重新出现；用户点关闭后本次不再打扰
    var dismissedModeSuggestion by remember(
        uiState.uploadedFileName,
        uiState.recommendedPracticeMode
    ) { mutableStateOf(false) }
    // 等待系统保存框返回的导出内容（文件名 to 正文）
    var pendingExport by remember { mutableStateOf<Pair<String, String>?>(null) }

    // 分组默认收起，点击标题展开
    var practiceLanguageExpanded by remember { mutableStateOf(false) }
    var practiceExpanded by remember { mutableStateOf(false) }
    var lineExpanded by remember { mutableStateOf(false) }
    var appearanceExpanded by remember { mutableStateOf(false) }
    // 宽度固定在「展开后内容最宽」的 308dp：展开/收起只让内容上下生长，抽屉本身不再变宽
    val drawerWidth = 308.dp

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    // 打开抽屉时自动收起输入法，避免键盘挡住抽屉内容
    LaunchedEffect(drawerOpen) {
        if (drawerOpen) {
            keyboardController?.hide()
            focusManager.clearFocus()
        }
    }

    // 豆包式：手指一拖消息列表就收起键盘（程序自动滚动到底不产生拖拽状态，不会误收）
    val isListDragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isListDragged) {
        if (isListDragged) {
            keyboardController?.hide()
            focusManager.clearFocus()
        }
    }

    // 是否跟随最新一条：停在底部时为 true；手动翻到历史后变 false，翻回底部或收发新消息再变 true
    var followLatest by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.canScrollForward }
            .collect { (scrolling, canForward) ->
                if (!scrolling) followLatest = !canForward
            }
    }

    // 全 App 唯一的文件入口（抽屉那一项）。
    // 用 OpenDocument 而不是已废弃的 GetContent：GetContent 按 MIME 过滤，
    // 微信/QQ 收到的 txt 常被提供方报成 application/octet-stream，在它列表里直接是灰的、选不到
    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { viewModel.uploadDocument(it) }
    }

    // 导出原文：系统保存框选目录（默认文件名就是文档名），不需要存储权限
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        val pending = pendingExport
        pendingExport = null
        if (uri == null || pending == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(pending.second.toByteArray(Charsets.UTF_8))
                    } != null
                }.getOrDefault(false)
            }
            Toast.makeText(
                context,
                if (ok) {
                    bi("已导出：${pending.first}", "Exported: ${pending.first}")
                } else {
                    bi("导出失败", "Export failed")
                },
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // 录音入口已下线（只保留打字输入）：SttEngine / AudioRecorder 与录音权限申请仍留在工程里，
    // 以后要恢复语音输入只需把入口接回来

    LaunchedEffect(uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) {
            followLatest = true
            listState.animateScrollToItem(uiState.messages.size - 1)
            // scrollToItem 只把最后一条的「顶部」对上视口顶部；
            // 气泡比视口高时（键盘弹起后常见），它的底部仍会缩在输入栏后面
            listState.animateScrollBy(100_000f)
        }
    }

    // 消息区高度变化：键盘弹起（变矮）时，只有原本停在最新一条才贴底跟上去；
    // 正在看历史气泡时保持画面不动。键盘收起（变高）不滚动。
    var lastListHeight by remember { mutableStateOf(0) }

    // 返回手势分层：设置页→回主界面；抽屉→收抽屉；都在主界面时才退出 App
    // 后注册的优先级高，故设置页放在抽屉之后，两者同时开着时先退设置页
    BackHandler(enabled = drawerOpen) {
        drawerOpen = false
    }
    BackHandler(enabled = showSettings) { showSettings = false }

    // TTS 离线模型引导页（仅首次启动显示，规则7）
    if (uiState.showTtsSetup) {
        TtsSetupScreen(viewModel = viewModel)
        return
    }

    // 设置页（全屏覆盖聊天界面）
    if (showSettings) {
        SettingsScreen(
            viewModel = viewModel,
            onBack = { showSettings = false }
        )
        return
    }

    // 粘贴文本页（全屏覆盖聊天界面）。不用 Dialog：小米等系统的 Dialog 窗口
    // 不跟随输入法和手势条 inset，键盘一弹底部按钮就被挤出屏幕
    if (showPasteDialog) {
        PasteTextScreen(
            onDismiss = { showPasteDialog = false },
            onConfirm = { title, text ->
                showPasteDialog = false
                viewModel.importPastedText(title, text)
            }
        )
        return
    }

    // 追加内容页（全屏覆盖）：往指定文档末尾继续添加文本
    appendTarget?.let { doc ->
        AppendTextScreen(
            documentName = doc.fileName,
            lastLessonTitle = if (doc.id == viewModel.activeDocumentId) {
                uiState.lessons.lastOrNull()?.title
            } else {
                null
            },
            onDismiss = { appendTarget = null },
            onConfirm = { text ->
                appendTarget = null
                viewModel.appendTextToDocument(doc, text)
            }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 自绘抽屉：Material3 的 ModalNavigationDrawer 宽度写死 360dp、动画时长不可调，
        // 这里换成自绘版，宽度按当前展开的内容测量，滑入/滑出也慢一点
        ChatDrawer(
            open = drawerOpen,
            sheetWidth = drawerWidth,
            onClose = { drawerOpen = false }
        ) {
            // 抽屉铺和聊天界面同一套背景（渐变 + 光晕 + 点阵）：
            // 容器透明，由 AppBackgroundContainer 自己铺满，切主题自动跟随
            AppBackgroundContainer(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(
                            WindowInsets.systemBars.only(
                                WindowInsetsSides.Vertical + WindowInsetsSides.Start
                            )
                        )
                        .verticalScroll(rememberScrollState())
                ) {
                    Spacer(modifier = Modifier.height(20.dp))

                    // ========== 1. 练习语言 ==========
                        DrawerStaggerItem(visible = drawerOpen, index = 0) {
                        Column {
                        DrawerSectionHeader(
                            text = bi("练习语言", "Practice language"),
                            expanded = practiceLanguageExpanded,
                            onToggle = { practiceLanguageExpanded = !practiceLanguageExpanded }
                        )

                        AnimatedVisibility(
                            visible = practiceLanguageExpanded,
                            enter = expandVertically(
                                animationSpec = tween(420, easing = FastOutSlowInEasing),
                                expandFrom = Alignment.Top
                            ),
                            exit = shrinkVertically(
                                animationSpec = tween(300, easing = FastOutSlowInEasing),
                                shrinkTowards = Alignment.Top
                            )
                        ) {
                            Column {
                            DrawerStaggerItem(visible = practiceLanguageExpanded, index = 0) {
                            DrawerChoiceItem(
                                icon = Icons.Outlined.Language,
                                title = bi("练英语", "Practice English"),
                                desc = bi("AI 用英语陪练，讲解语言可切换", "Practice English; switch explanation language"),
                                accent = Color(0xFF3B82F6),
                                selected = uiState.practiceLanguage == PracticeLanguage.EN,
                                onClick = {
                                    viewModel.setPracticeLanguage(PracticeLanguage.EN)
                                    drawerOpen = false
                                },
                                onInfoClick = {
                                    drawerInfo = DrawerInfo(
                                        bi("练英语", "Practice English"),
                                        listOf(
                                            bi(
                                                "AI 用英语回复并按所选严格度纠错；标准云端和离线朗读使用美式发音，情感朗读请逐角色试听。讲解语言可在顶栏切换。",
                                                "The AI replies in English and corrects you at the selected strictness. Standard cloud and offline speech use American English; preview the emotive voices by role. Switch the explanation language in the top bar."
                                            )
                                        )
                                    )
                                }
                            )
                            }
                            DrawerStaggerItem(visible = practiceLanguageExpanded, index = 1) {
                            DrawerChoiceItem(
                                icon = Icons.Outlined.Translate,
                                title = bi("练中文", "Practice Chinese"),
                                desc = bi("AI 用普通话陪练，讲解语言可切换", "Practice Chinese; switch explanation language"),
                                accent = Color(0xFFEF4444),
                                selected = uiState.practiceLanguage == PracticeLanguage.ZH,
                                onClick = {
                                    viewModel.setPracticeLanguage(PracticeLanguage.ZH)
                                    drawerOpen = false
                                },
                                onInfoClick = {
                                    drawerInfo = DrawerInfo(
                                        bi("练中文", "Practice Chinese"),
                                        listOf(
                                            bi(
                                                "AI 用普通话回复并按所选严格度纠错，重点检查语序、量词和 了/过；讲解语言可在顶栏切换。",
                                                "The AI replies in Mandarin and corrects you at the selected strictness, focusing on word order, measure words and 了/过. Switch the explanation language in the top bar."
                                            ),
                                            bi(
                                                "老师模式会附拼音，但朗读时不会拼读拼音。",
                                                "Teacher mode adds pinyin for reading; speech does not spell it out."
                                            )
                                        )
                                    )
                                }
                            )
                            }
                            }
                        }
                        }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                    // ========== 2. 练习目标 ==========
                        DrawerStaggerItem(visible = drawerOpen, index = 1) {
                        Column {
                        DrawerSectionHeader(
                            text = bi("练习目标", "Practice goal"),
                            expanded = practiceExpanded,
                            onToggle = { practiceExpanded = !practiceExpanded }
                        )

                        AnimatedVisibility(
                            visible = practiceExpanded,
                            enter = expandVertically(
                                animationSpec = tween(420, easing = FastOutSlowInEasing),
                                expandFrom = Alignment.Top
                            ),
                            exit = shrinkVertically(
                                animationSpec = tween(300, easing = FastOutSlowInEasing),
                                shrinkTowards = Alignment.Top
                            )
                        ) {
                            Column {
                            DrawerStaggerItem(visible = practiceExpanded, index = 0) {
                            DrawerChoiceItem(
                                icon = Icons.Outlined.ChatBubbleOutline,
                                title = bi("课文带练", "Text practice"),
                                desc = bi("按课文顺序练熟，先纠错", "Work through the text in order; errors first"),
                                accent = Color(0xFF3B82F6),
                                selected = uiState.practiceMode == "conversation",
                                onClick = {
                                    viewModel.setPracticeMode("conversation")
                                    drawerOpen = false
                                },
                                onInfoClick = {
                                    drawerInfo = DrawerInfo(
                                        bi("课文带练", "Text practice"),
                                        listOf(
                                            bi(
                                                "目标：把课文里的句子练熟。AI 按练习顺序带你过当前内容，发现错误先纠错，再继续。",
                                                "Goal: get comfortable with the text's sentences. The AI works through the current content in order, corrects errors first, then continues."
                                            ),
                                            bi(
                                                "英文按覆盖点推进，中文按教学单元和角色轮次推进；对话体也按这个节奏练，不是完全自由地演角色。",
                                                "English advances by coverage points; Chinese advances by teaching units and role turns. Dialogue texts follow the same drill rather than fully free role-play."
                                            )
                                        )
                                    )
                                }
                            )
                            }
                            DrawerStaggerItem(visible = practiceExpanded, index = 1) {
                            DrawerChoiceItem(
                                icon = Icons.Outlined.Forum,
                                title = bi("讨论课文", "Discuss the text"),
                                desc = bi("围绕内容聊观点和感受", "Talk about ideas and reactions"),
                                accent = Color(0xFF8B5CF6),
                                selected = uiState.practiceMode == "discuss",
                                onClick = {
                                    viewModel.setPracticeMode("discuss")
                                    drawerOpen = false
                                },
                                onInfoClick = {
                                    drawerInfo = DrawerInfo(
                                        bi("讨论课文", "Discuss the text"),
                                        listOf(
                                            bi(
                                                "目标：理解内容并表达自己的看法。AI 围绕课文主题、人物或观点和你讨论，可加入自己的经历。",
                                                "Goal: understand the content and express your views. The AI discusses the text's theme, characters or ideas with you, and you can add your own experience."
                                            ),
                                            bi(
                                                "不要求逐句覆盖，适合文章、新闻、观点类材料；对话体也可以用它聊人物和主题。",
                                                "It does not require sentence-by-sentence coverage. It suits articles, news and opinion pieces; dialogue texts can also be discussed this way."
                                            )
                                        )
                                    )
                                }
                            )
                            }
                            DrawerStaggerItem(visible = practiceExpanded, index = 2) {
                            DrawerChoiceItem(
                                icon = Icons.Outlined.Explore,
                                title = bi("自由聊天", "Free chat"),
                                desc = bi("有课文聊单元，无课文随便聊", "Unit chat, or free chat"),
                                accent = Color(0xFFF59E0B),
                                selected = uiState.practiceMode == "free",
                                onClick = {
                                    viewModel.setPracticeMode("free")
                                    drawerOpen = false
                                },
                                onInfoClick = {
                                    drawerInfo = DrawerInfo(
                                        bi("自由聊天", "Free chat"),
                                        listOf(
                                            bi(
                                                "目标：自由练口语。有课文时，围绕当前教学单元聊，按角色轮次自动进入下一单元；走完所选范围后自然收住，不重新开始。",
                                                "Goal: free speaking practice. With a text, chat around the current unit and move to the next unit after the role's turns; when the selected range is finished, close naturally without restarting."
                                            ),
                                            bi(
                                                "没有课文时，不绑定课文，按当前角色随便聊任何话题。",
                                                "Without a text, chat with the current role on any topic."
                                            )
                                        )
                                    )
                                }
                            )
                            }
                            }
                        }
                        }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // ========== 3. 陪练角色 ==========
                        DrawerStaggerItem(visible = drawerOpen, index = 2) {
                        Column {
                        DrawerSectionHeader(
                            text = bi("陪练角色", "Practice partner"),
                            expanded = lineExpanded,
                            onToggle = { lineExpanded = !lineExpanded }
                        )

                        AnimatedVisibility(
                            visible = lineExpanded,
                            enter = expandVertically(
                                animationSpec = tween(420, easing = FastOutSlowInEasing),
                                expandFrom = Alignment.Top
                            ),
                            exit = shrinkVertically(
                                animationSpec = tween(300, easing = FastOutSlowInEasing),
                                shrinkTowards = Alignment.Top
                            )
                        ) {
                            Column {
                                PracticeRole.entries.forEachIndexed { index, role ->
                                    DrawerStaggerItem(visible = lineExpanded, index = index) {
                                    DrawerRoleItem(
                                        role = role,
                                        selected = uiState.conversationMode == role.id,
                                        onClick = {
                                            viewModel.setConversationMode(role.id)
                                            drawerOpen = false
                                        },
                                        onInfoClick = { drawerInfo = DrawerInfo(role.displayName, role.intro) }
                                    )
                                    }
                                }
                            }
                        }
                        }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // ========== 4. 外观 ==========
                        DrawerStaggerItem(visible = drawerOpen, index = 3) {
                        Column {
                        DrawerSectionHeader(
                            text = bi("外观", "Appearance"),
                            expanded = appearanceExpanded,
                            onToggle = { appearanceExpanded = !appearanceExpanded }
                        )

                        AnimatedVisibility(
                            visible = appearanceExpanded,
                            enter = expandVertically(
                                animationSpec = tween(420, easing = FastOutSlowInEasing),
                                expandFrom = Alignment.Top
                            ),
                            exit = shrinkVertically(
                                animationSpec = tween(300, easing = FastOutSlowInEasing),
                                shrinkTowards = Alignment.Top
                            )
                        ) {
                            Column {
                            // 三选一，点选即时生效；不关抽屉，方便当场对比明暗
                            DrawerStaggerItem(visible = appearanceExpanded, index = 0) {
                            DrawerChoiceItem(
                                icon = Icons.Outlined.BrightnessAuto,
                                title = bi("跟随系统", "Follow system"),
                                desc = bi("跟随手机的浅色/深色设置", "Match phone theme"),
                                accent = Color(0xFF14B8A6),
                                selected = themeMode == AppSettings.THEME_SYSTEM,
                                onClick = { AppSettings.themeMode = AppSettings.THEME_SYSTEM },
                                onInfoClick = {
                                    drawerInfo = DrawerInfo(
                                        bi("跟随系统", "Follow system"),
                                        listOf(bi("随手机的浅色/深色设置切换。", "Matches the phone's light/dark setting."))
                                    )
                                }
                            )
                            }
                            DrawerStaggerItem(visible = appearanceExpanded, index = 1) {
                            DrawerChoiceItem(
                                icon = Icons.Outlined.LightMode,
                                title = bi("浅色", "Light"),
                                desc = bi("始终使用亮色界面", "Always use the light interface"),
                                accent = Color(0xFFFBBF24),
                                selected = themeMode == AppSettings.THEME_LIGHT,
                                onClick = { AppSettings.themeMode = AppSettings.THEME_LIGHT },
                                onInfoClick = {
                                    drawerInfo = DrawerInfo(
                                        bi("浅色", "Light"),
                                        listOf(bi("始终使用浅色界面。", "Always uses the light theme."))
                                    )
                                }
                            )
                            }
                            DrawerStaggerItem(visible = appearanceExpanded, index = 2) {
                            DrawerChoiceItem(
                                icon = Icons.Outlined.DarkMode,
                                title = bi("深色", "Dark"),
                                desc = bi("始终使用深色界面", "Always use the dark interface"),
                                accent = Color(0xFF6366F1),
                                selected = themeMode == AppSettings.THEME_DARK,
                                onClick = { AppSettings.themeMode = AppSettings.THEME_DARK },
                                onInfoClick = {
                                    drawerInfo = DrawerInfo(
                                        bi("深色", "Dark"),
                                        listOf(bi("始终使用深色界面。", "Always uses the dark theme."))
                                    )
                                }
                            )
                            }
                            }
                        }
                        }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // ========== 5. 文档库 ==========
                        DrawerStaggerItem(visible = drawerOpen, index = 4) {
                        Column {
                        Text(
                            text = bi("文档库", "Documents"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                        )

                        DrawerActionItem(
                            icon = Icons.Outlined.Upload,
                            text = bi("上传文档", "Upload document"),
                            onClick = {
                                drawerOpen = false
                                fileLauncher.launch(
                                    arrayOf("text/*", "application/octet-stream", "application/msword")
                                )
                            }
                        )
                        DrawerActionItem(
                            icon = Icons.AutoMirrored.Outlined.Notes,
                            text = bi("粘贴文本", "Paste text"),
                            onClick = {
                                drawerOpen = false
                                showPasteDialog = true
                            }
                        )
                        DrawerActionItem(
                            icon = Icons.Outlined.LibraryBooks,
                            text = bi("查看文档", "View documents"),
                            onClick = {
                                viewModel.showDocumentLibrary()
                                drawerOpen = false
                            }
                        )
                        }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // ========== 6. 其他功能 ==========
                        DrawerStaggerItem(visible = drawerOpen, index = 5) {
                        Column {
                        Text(
                            text = bi("其他功能", "More"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                        )

                        DrawerActionItem(
                            icon = Icons.Outlined.Add,
                            text = bi("新建对话", "New conversation"),
                            onClick = {
                                viewModel.newConversation()
                                drawerOpen = false
                            }
                        )
                        DrawerActionItem(
                            icon = Icons.Outlined.History,
                            text = bi("会话历史", "History"),
                            onClick = {
                                viewModel.showConversationHistory()
                                drawerOpen = false
                            }
                        )
                        DrawerActionItem(
                            icon = Icons.Outlined.BarChart,
                            text = bi("练习统计", "Statistics"),
                            onClick = {
                                viewModel.showStatistics()
                                drawerOpen = false
                            }
                        )
                        DrawerActionItem(
                            icon = Icons.Outlined.Settings,
                            text = bi("设置", "Settings"),
                            onClick = {
                                showSettings = true
                                drawerOpen = false
                            }
                        )
                        }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        // 顶栏胶囊用缩写省宽度；下拉菜单里保留完整说明
        val targetOnlyLabel = if (uiState.practiceLanguage == PracticeLanguage.ZH) "CN only" else "EN only"
        val assistedLabel = if (uiState.practiceLanguage == PracticeLanguage.ZH) "CN + EN" else "EN + CN"
        val targetOnlyMenuLabel = if (uiState.practiceLanguage == PracticeLanguage.ZH) {
            bi("只用中文（纯中文）", "Chinese only")
        } else {
            bi("只用英语（纯英文）", "English only")
        }
        val assistedMenuLabel = if (uiState.practiceLanguage == PracticeLanguage.ZH) {
            bi("中文 + 英文说明", "Chinese + English notes")
        } else {
            bi("英语 + 中文说明", "English + Chinese notes")
        }
        Scaffold(
            containerColor = Color.Transparent,
            // 底部安全区交给内容自己处理：键盘弹出时取「导航栏/键盘两者较高者」，
            // 输入栏正好贴着键盘上沿，不会出现键盘高度 + 导航栏高度的双份空白
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
            ),
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent
                    ),
                    title = {
                        // 标题后跟当前练习语言，切了语言一眼能看到顶栏跟着变了
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "TalkRole",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1
                            )
                            Text(
                                text = when (uiState.practiceLanguage) {
                                    PracticeLanguage.EN -> bi("英语", "English")
                                    PracticeLanguage.ZH -> bi("中文", "Chinese")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(CapsuleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { drawerOpen = true }) {
                            Icon(Icons.Outlined.Menu, contentDescription = bi("菜单", "Menu"))
                        }
                    },
                    actions = {
                        // 语言切换胶囊：地球线性图标 + 当前语言 + 下拉箭头，两选项
                        Box(modifier = Modifier.padding(end = 8.dp)) {
                            Row(
                                modifier = Modifier
                                    .clip(CapsuleShape)
                                    .border(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        shape = CapsuleShape
                                    )
                                    .clickable { langMenuExpanded = true }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Language,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (uiState.explanationMode == ExplanationMode.NATIVE_ASSISTED) {
                                        assistedLabel
                                    } else {
                                        targetOnlyLabel
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Outlined.ArrowDropDown,
                                    contentDescription = bi("切换语言", "Switch language"),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = langMenuExpanded,
                                onDismissRequest = { langMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(targetOnlyMenuLabel) },
                                    onClick = {
                                        viewModel.setExplanationMode(ExplanationMode.TARGET_ONLY)
                                        langMenuExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(assistedMenuLabel) },
                                    onClick = {
                                        viewModel.setExplanationMode(ExplanationMode.NATIVE_ASSISTED)
                                        langMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    // 键盘可见时底边距 = 键盘高度，列表跟着缩短，最新气泡始终露在键盘上方；
                    // 键盘收起时 = 导航栏高度
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            ) {
                if (uiState.ttsStatus != TtsInitStatus.READY) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Text(
                            text = uiState.ttsStatusMessage,
                            color = when (uiState.ttsStatus) {
                                TtsInitStatus.INITIALIZING -> MaterialTheme.colorScheme.outline
                                else -> MaterialTheme.colorScheme.error
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                if (uiState.isLoading && uiState.parseStage.isNotBlank()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = uiState.parseStage,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "${uiState.parseProgress}%",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            LinearProgressIndicator(
                                progress = { uiState.parseProgress / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                            )
                            OutlinedButton(
                                onClick = { viewModel.cancelParsing() },
                                modifier = Modifier.padding(top = 8.dp)
                            ) {
                                Text(bi("取消", "Cancel"))
                            }
                        }
                    }
                }

                if (uiState.lessons.isNotEmpty() && !uiState.isLoading) {
                    PracticeRangeSelector(
                        lessons = uiState.lessons,
                        selectedLessonIds = uiState.selectedLessonIds,
                        documentName = uiState.uploadedFileName,
                        onSelectionChange = { newSelection ->
                            viewModel.updatePracticeRange(newSelection)
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    uiState.progressText?.let { progress ->
                        Text(
                            text = progress,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 24.dp, top = 2.dp)
                        )
                    }
                }

                val suggestedMode = uiState.recommendedPracticeMode
                if (suggestedMode != null &&
                    suggestedMode != uiState.practiceMode &&
                    uiState.practiceMode != "free" &&
                    uiState.uploadedFileName != null &&
                    !dismissedModeSuggestion
                ) {
                    ModeSuggestionCard(
                        suggestedMode = suggestedMode,
                        onApply = { viewModel.setPracticeMode(suggestedMode) },
                        onDismiss = { dismissedModeSuggestion = true },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        // 键盘弹起让消息区变矮时，停在底部就贴住最新气泡，否则保持阅读位置
                        .onSizeChanged { size ->
                            val shrunk = size.height < lastListHeight
                            lastListHeight = size.height
                            if (shrunk && followLatest && uiState.messages.isNotEmpty()) {
                                scope.launch {
                                    listState.scrollToItem(uiState.messages.lastIndex)
                                    listState.scrollBy(100_000f)
                                }
                            }
                        }
                        // 豆包式：点消息区空白处也收起键盘（气泡里的按钮/选词会先消费点击，不受影响）
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = {
                                    keyboardController?.hide()
                                    focusManager.clearFocus()
                                }
                            )
                        }
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        state = listState,
                        // 气泡各带 2dp 光晕 + 6dp 向下投影，12dp 间隔保证上下两色不互相晕染
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        // 底部留一点空，最后一条的气泡投影不被输入栏分割线压住
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        if (uiState.messages.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        if (uiState.uploadedFileName == null && uiState.practiceMode != "free") {
                                            Text(
                                                text = bi("直接打字开始聊，也可以上传文档按内容练", "Start typing, or upload a document to practice with its content"),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                            Text(
                                                text = bi("点左上角菜单，选「上传文档」\n支持 txt、csv、md 等文本文件", "Tap the menu at top left, then \"Upload document\"\nSupports txt, csv, md and other text files"),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            Text(
                                                text = bi("开始新对话吧", "Start a new conversation"),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        items(uiState.messages) { message ->
                            val isAssistant = message.role == "assistant"
                            val isPlaying = uiState.speakingMessage == message.content &&
                                uiState.speakingIsUser == !isAssistant
                            val isPaused = isPlaying && uiState.speakingPaused
                            ChatBubble(
                                message = message.content,
                                isUser = !isAssistant,
                                isPlaying = isPlaying,
                                isPaused = isPaused,
                                sourceLabel = if (isPlaying) uiState.speakingSource else null,
                                avatarRes = if (isAssistant) PracticeRole.of(uiState.conversationMode).avatar else null,
                                onSpeakClick = {
                                    when {
                                        isPaused -> viewModel.resumeSpeaking()
                                        isPlaying -> viewModel.pauseSpeaking()
                                        else -> viewModel.speakText(
                                            message.content,
                                            isUser = !isAssistant
                                        )
                                    }
                                }
                            )
                        }

                        if (uiState.isLoading && uiState.parseStage.isBlank()) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    TypingDots(modifier = Modifier.padding(vertical = 12.dp))
                                }
                            }
                        }
                    }
                }

                uiState.error?.let { message ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        when (uiState.errorKind) {
                            // 需要用户去处理的错误常驻，并直接给出入口
                            ErrorKind.ACTION -> TextButton(onClick = { showSettings = true }) {
                                Text(bi("去设置", "Settings"), style = MaterialTheme.typography.labelSmall)
                            }
                            // 结果类错误不自动消失，只能手动关掉
                            ErrorKind.RESULT -> IconButton(onClick = { viewModel.dismissError() }) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = bi("关闭提示", "Dismiss"),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            // 瞬时错误会自己淡出，不留关闭按钮占位
                            ErrorKind.TRANSIENT -> Unit
                        }
                    }
                }

                // 输入区与对话区极淡分割线
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (!hasChatKey) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = bi(
                                "尚未配置 AI 对话密钥，发送前请先填写",
                                "AI chat key is not set. Add it before sending."
                            ),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showSettings = true }) {
                            Text(bi("去设置", "Settings"), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                if (uiState.explanationMode == ExplanationMode.NATIVE_ASSISTED) {
                                    bi("中英均可...", "English or Chinese...")
                                } else if (uiState.practiceLanguage == PracticeLanguage.ZH) {
                                    bi("输入中文回答...", "Answer in Chinese...")
                                } else {
                                    bi("输入英文回答...", "Answer in English...")
                                }
                            )
                        },
                        maxLines = 3,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            cursorColor = MaterialTheme.colorScheme.primary
                        )
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                viewModel.sendMessage(inputText)
                                inputText = ""
                            }
                        },
                        enabled = !uiState.isLoading,
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null)
                    }
                }
            }
        }
    }


    // 云端朗读失败弹窗（批3-B）：重试 / 改用离线朗读 / 知道了
    // 重试与切离线都会先清掉 ttsError，弹窗随之关闭；点外部关闭等同"知道了"
    uiState.ttsError?.let { ttsError ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissTtsError() },
            title = { Text(bi("云端朗读失败", "Cloud speech failed")) },
            text = { Text(ttsError) },
            confirmButton = {
                Row {
                    TextButton(onClick = { viewModel.switchToOfflineAndRetry() }) {
                        Text(bi("改用离线朗读", "Use offline voice"))
                    }
                    TextButton(onClick = { viewModel.retryTts() }) {
                        Text(bi("重试", "Retry"))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissTtsError() }) {
                    Text(bi("知道了", "Got it"))
                }
            }
        )
    }

    // 三个底部弹层常驻组合、用 open 开关：关闭时先播完下滑动画再从画面移除
    DocumentLibrarySheet(
        open = uiState.showDocumentLibrary,
        documents = uiState.documents,
        practiceLanguage = uiState.practiceLanguage,
        currentDocumentId = viewModel.activeDocumentId,
        onDocumentSelected = { document ->
            viewModel.switchDocument(document)
        },
        onAppend = { document ->
            viewModel.hideDocumentLibrary()
            appendTarget = document
        },
        onExport = { document ->
            viewModel.hideDocumentLibrary()
            viewModel.prepareDocumentExport(
                document = document,
                onReady = { fileName, text ->
                    pendingExport = fileName to text
                    exportLauncher.launch(fileName)
                },
                onMissing = {
                    Toast.makeText(
                        context,
                        bi("找不到原文，无法导出", "Source text not found"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        },
        onDocumentsDeleted = { documents ->
            viewModel.deleteDocuments(documents)
        },
        onDismiss = { viewModel.hideDocumentLibrary() }
    )

    ConversationHistorySheet(
        open = uiState.showConversationHistory,
        conversations = uiState.conversations,
        currentConversationId = uiState.currentConversationId,
        onSelect = { viewModel.selectConversation(it.id) },
        onDelete = { viewModel.deleteConversation(it.id) },
        onDismiss = { viewModel.hideConversationHistory() }
    )

    StatisticsSheet(
        open = uiState.showStatistics,
        stats = uiState.statistics,
        practiceLanguage = uiState.practiceLanguage,
        deepSeekBalance = uiState.deepSeekBalance,
        balanceFailed = uiState.deepSeekBalanceFailed,
        onDismiss = { viewModel.hideStatistics() }
    )

    // 抽屉里各项的详细说明弹窗：练习目标 / 陪练角色 / 外观，点右侧问号打开
    drawerInfo?.let { info ->
        AlertDialog(
            onDismissRequest = { drawerInfo = null },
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
                TextButton(onClick = { drawerInfo = null }) {
                    Text(bi("知道了", "Got it"))
                }
            }
        )
    }
}

/**
 * 导入课文后的目标推荐条：只提示，不自动切换；用户可一键切换或关闭。
 * 文体判断不可靠，所以文案只给建议，不替用户做决定。
 */
@Composable
private fun ModeSuggestionCard(
    suggestedMode: String,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isConversation = suggestedMode == "conversation"
    val title = if (isConversation) {
        bi("检测到对话", "Dialogue detected")
    } else {
        bi("这篇更像文章", "Looks like an article")
    }
    val desc = if (isConversation) {
        bi("试试「课文带练」，按原文顺序练熟。", "Try \"Text practice\" to work through the text in order.")
    } else {
        bi("试试「讨论课文」，聊观点和感受。", "Try \"Discuss the text\" to talk about ideas and feelings.")
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
                )
            }
            TextButton(onClick = onApply) {
                Text(bi("切换", "Switch"))
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = bi("关闭推荐", "Dismiss suggestion"),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * 抽屉里的角色项：头像 + 「老师模式 · Emma」，右侧问号看完整说明
 */
@Composable
private fun DrawerRoleItem(
    role: PracticeRole,
    selected: Boolean,
    onClick: () -> Unit,
    onInfoClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(role.avatar),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape
                )
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = role.displayName,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        IconButton(onClick = onInfoClick, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                contentDescription = bi("${role.label}说明", "${role.label} info"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** 抽屉里任一项的说明弹窗内容：标题 + 若干段说明 */
private data class DrawerInfo(val title: String, val paragraphs: List<String>)

/**
 * 抽屉里的选项行：图标 + 标题 + 一句特色，右侧问号看完整说明。
 * 与陪练角色行同一套版式（40dp 圆形徽标 + 两行文字 + 问号），展开后风格统一
 */
@Composable
private fun DrawerChoiceItem(
    icon: ImageVector,
    title: String,
    desc: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    onInfoClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = if (selected) 0.22f else 0.12f))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = accent.copy(alpha = if (selected) 0.9f else 0.35f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onInfoClick, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                contentDescription = bi("$title 说明", "$title info"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun DrawerActionItem(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * 可折叠分组标题：点击整行展开/收起子项，右侧线性箭头指示当前状态。
 * 标题缩小、浅灰、加字间距，与静态分组标题视觉一致。
 */
@Composable
private fun DrawerSectionHeader(
    text: String,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = if (expanded) bi("收起", "Collapse") else bi("展开", "Expand"),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * 自绘左侧抽屉。
 * Material3 的 ModalNavigationDrawer 宽度写死 360dp、打开动画 256ms 也不可配置。
 * 这里的滑入/滑出与抽屉内分组子项的展开动画同一套节奏：
 * 420ms 展开、300ms 收起、先快后慢的缓动，内容再逐项淡入（见 DrawerStaggerItem）；
 * 遮罩点击 / 返回键 / 向右拖动都能收起
 */
@Composable
private fun ChatDrawer(
    open: Boolean,
    sheetWidth: Dp,
    onClose: () -> Unit,
    content: @Composable () -> Unit
) {
    val progress = remember { Animatable(0f) }
    var visible by remember { mutableStateOf(false) }
    var sheetWidthPx by remember { mutableStateOf(1f) }
    val dragScope = rememberCoroutineScope()

    LaunchedEffect(open) {
        if (open) visible = true
        progress.animateTo(
            targetValue = if (open) 1f else 0f,
            animationSpec = tween(
                durationMillis = if (open) 420 else 300,
                easing = FastOutSlowInEasing
            )
        )
        if (!open) visible = false
    }

    if (!visible) return

    Box(modifier = Modifier.fillMaxSize().zIndex(1f)) {
        // 遮罩：随抽屉一起淡入淡出，点一下收回
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .background(Color.Black.copy(alpha = 0.45f))
                .pointerInput(Unit) { detectTapGestures { onClose() } }
        )

        Surface(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(sheetWidth)
                .onSizeChanged { sheetWidthPx = it.width.coerceAtLeast(1).toFloat() }
                .graphicsLayer { translationX = -(1f - progress.value) * size.width }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = (progress.value + dragAmount / sheetWidthPx)
                                .coerceIn(0f, 1f)
                            dragScope.launch { progress.snapTo(next) }
                        },
                        onDragEnd = {
                            if (progress.value >= 0.75f) {
                                dragScope.launch { progress.animateTo(1f, tween(200)) }
                            } else {
                                onClose()
                            }
                        }
                    )
                },
            color = Color.Transparent,
            shape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp),
            shadowElevation = 12.dp
        ) {
            content()
        }
    }
}

/**
 * 抽屉分组子项的入场动画：渐显 + 轻微上移，按 index 逐项错峰，展开时像依次出现。
 * 只做绘制层的透明度/位移，不改布局高度，避免和分组的垂直展开互相打架
 */
@Composable
private fun DrawerStaggerItem(
    visible: Boolean,
    index: Int,
    content: @Composable () -> Unit
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        progress.animateTo(
            targetValue = if (visible) 1f else 0f,
            animationSpec = tween(
                durationMillis = if (visible) 320 else 160,
                delayMillis = if (visible) index * 45 else 0,
                easing = FastOutSlowInEasing
            )
        )
    }
    Box(
        modifier = Modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 14.dp.toPx()
        }
    ) {
        content()
    }
}

/**
 * 极简三点加载动画：三个圆点依次明暗呼吸，替代圆形进度条
 */
@Composable
private fun TypingDots(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "typingDots")
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.3f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 600, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = StartOffset(index * 200)
                ),
                label = "dot$index"
            )
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = alpha))
            )
        }
    }
}
