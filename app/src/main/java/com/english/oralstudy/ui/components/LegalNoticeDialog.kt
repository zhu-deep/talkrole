package com.english.oralstudy.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.english.oralstudy.util.bi

/**
 * 首次安装和每次更新后展示。首屏只给简短摘要，完整条款按需打开。
 * 文案是产品说明 + 免责/隐私提示，不构成法律意见，正式商用前应由律师审阅。
 */
@Composable
fun LegalNoticeDialog(
    versionName: String,
    onAgree: () -> Unit
) {
    var showFull by remember { mutableStateOf(false) }
    val fullParagraphs = legalParagraphs()

    if (showFull) {
        AlertDialog(
            onDismissRequest = { showFull = false },
            title = {
                Column {
                    Text(bi("完整说明与条款", "Full notice & terms"))
                    Text(
                        text = "TalkRole v$versionName",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 500.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    fullParagraphs.forEachIndexed { index, paragraph ->
                        if (index > 0) {
                            Text(text = "", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            text = paragraph,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onAgree) {
                    Text(bi("同意并继续", "Agree and continue"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showFull = false }) {
                    Text(bi("返回", "Back"))
                }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = { },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        title = {
            Column {
                Text(bi("使用说明与免责声明", "About, Disclaimer & Privacy"))
                Text(
                    text = "TalkRole v$versionName",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        },
        text = {
            Column {
                Text(
                    text = bi(
                        "TalkRole 是一款本地优先的英语/中文口语陪练工具。AI 内容仅供学习参考，可能不准确或过时，不构成考试、翻译、法律、医疗或财务等专业建议。",
                        "TalkRole is a local-first English/Chinese speaking practice tool. AI content is for learning reference only, may be inaccurate or outdated, and is not exam, translation, legal, medical or financial advice."
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(text = "", style = MaterialTheme.typography.bodySmall)
                Text(
                    text = bi(
                        "课文、对话和轻量陪练记忆默认保存在本机；只有你主动使用 AI 对话或云端朗读时，相关文本才会直接发送给你配置的第三方服务商。",
                        "Texts, conversations and lightweight practice memory stay on this device by default. Relevant text is sent directly to your configured third-party provider only when you actively use AI chat or cloud speech."
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(text = "", style = MaterialTheme.typography.bodySmall)
                Text(
                    text = bi(
                        "请勿上传违法、侵权或他人隐私内容。作者：赛博DJ-Zhu。\n愿你越说越自信，学有所成，生活顺利。",
                        "Do not upload illegal, infringing or third-party private content. Author: 赛博DJ-Zhu.\nMay you grow more confident with every sentence and enjoy a smooth life."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onAgree) {
                Text(bi("同意并继续", "Agree and continue"))
            }
        },
        dismissButton = {
            TextButton(onClick = { showFull = true }) {
                Text(bi("查看完整说明", "Read full notice"))
            }
        }
    )
}

private fun legalParagraphs(): List<String> = listOf(
    bi(
        "TalkRole（赛博DJ-Zhu 出品）是一款本地优先的英语/中文口语陪练应用：导入自己的课文，按课/单元覆盖知识点，由 AI 扮演老师、同学或朋友陪练。",
        "TalkRole by 赛博DJ-Zhu is a local-first English/Chinese speaking practice app. Import your own texts, work through lesson/unit points, and practise with an AI teacher, classmate or friend."
    ),
    bi(
        "特点：文本练习不强制逐字背诵，意思正确即可通过；角色会按难度控制句数，纠错时给出完整正确句；支持长按查词、单词/例句点读、悬浮浏览/编辑课文，以及离线优先的朗读。",
        "Features: meaning-based practice instead of word-for-word recitation; difficulty controls reply length; corrections include a complete corrected sentence; long-press dictionary lookup, word/example playback, a floating text viewer/editor, and offline-first speech."
    ),
    bi(
        "免责声明：本应用是语言学习辅助工具，AI 生成内容可能不准确、不完整或过时，不构成考试、翻译、法律、医疗、财务或其他专业建议。请自行核对重要信息，并自行承担使用本应用产生的学习、交流和行为后果。",
        "Disclaimer: This app is a language-learning aid. AI-generated content may be inaccurate, incomplete or outdated and is not exam, translation, legal, medical, financial or other professional advice. Verify important information yourself and remain responsible for your learning, communication and actions."
    ),
    bi(
        "隐私说明：课文、对话、设置和轻量陪练记忆默认保存在本机；API Key 使用系统加密存储。只有在你主动使用 AI 对话或云端朗读时，相关文本才会直接发送给你配置的第三方服务商（如 DeepSeek、阿里云百炼），并受其条款和隐私政策约束。本应用不设开发者服务器来收集你的课文和对话。",
        "Privacy: Texts, conversations, settings and lightweight practice memory are stored on this device by default; API keys are stored with system encryption. Only when you actively use AI chat or cloud speech is relevant text sent directly to the third-party provider you configured (e.g. DeepSeek or Alibaba Cloud Bailian), subject to their terms and privacy policies. The developer does not operate a server that collects your texts or conversations."
    ),
    bi(
        "使用要求：请只上传你拥有合法权利的内容；不要上传违法、侵权、暴力、仇恨或他人隐私内容；不要将本应用用于违法或侵害他人权益的用途。轻量记忆只保存你主动说出的稳定兴趣/习惯，并仅保存在本机。",
        "Use requirements: Upload only content you have the legal right to use. Do not upload illegal, infringing, violent, hateful or third-party private content, and do not use this app for unlawful or harmful purposes. Lightweight memory stores only stable interests/habits you voluntarily share and remains on this device."
    ),
    bi(
        "在法律允许的最大范围内，作者不对因使用或无法使用本应用造成的间接、附带或后果性损失承担责任；本应用按现状提供，不承诺无错误或不间断运行。",
        "To the maximum extent permitted by law, the author is not liable for indirect, incidental or consequential losses arising from use of or inability to use this app. The app is provided as-is, without a warranty of error-free or uninterrupted operation."
    ),
    bi(
        "作者：赛博DJ-Zhu。\n愿你越说越自信，学有所成，生活顺利。\n点击“同意并继续”表示你已阅读并同意以上说明；你也可以之后在设置中查看版本信息。",
        "Author: 赛博DJ-Zhu.\nMay you grow more confident with every sentence, learn well, and enjoy a smooth life.\nBy tapping Agree and continue, you confirm that you have read and agree to the notice above. You can review version information in Settings later."
    )
)
