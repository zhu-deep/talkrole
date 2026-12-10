# TalkRole

TalkRole 是一个本地优先的英语 / 中文口语陪练 Android 应用：导入自己的课文，按句练习，由 AI 扮演角色和你对话，并在回合中纠错、推进课文进度。

- 应用包名：`com.english.oralstudy`
- 当前版本：`2.0-2026-12-10`
- 最低系统：Android 8.1（API 27）
- 最新 APK（固定链接）：<https://github.com/zhu-deep/talkapk/releases/latest/download/TalkRole.apk>
- 所有版本：[GitHub Releases](https://github.com/zhu-deep/talkapk/releases)

## 功能

- **课文导入**：上传 TXT 或直接粘贴文本，自动识别章节 / 单元 / 课，并按练习语言隔离文档库。
- **逐课练习**：按教学单元顺序覆盖句子，记录覆盖进度，不跳章、不重复已练内容。
- **角色陪练**：老师、同学、朋友三种角色，切换语气和互动方式；老师会讲解并检查理解，朋友更生活化。
- **纠错与难度**：宽松 / 标准 / 严格三档纠错，入门 / 初级 / 中级 / 高级四档难度；每轮句数和纠错位置有明确约束。
- **朗读**：离线 Kokoro（免费、无需网络），或云端 CosyVoice / MiniMax（音色更好，按字符计费）；支持逐句播放、暂停和继续。
- **练习统计**：我的累计单词量 / 句子量、最近 7 天柱状图（点柱子看当天），以及云端朗读和 Token 花费、DeepSeek 余额。
- **原文导出**：文档库中可把导入的原文导出到手机任意目录；缓存丢失时会用已解析的课文拼回。
- **悬浮文档窗**：聊天右上角可打开当前课文的悬浮浏览/编辑窗，拖动、展开、保存后重新解析并尽量保留当前位置。
- **长按查词**：气泡内选词后可查中文释义、美式音标和两个例句；单词与例句支持金色喇叭点读，结果本地缓存。
- **角色分层**：老师按批带练，同学只抓 1–2 个点，朋友自然聊天；允许一次题外闲聊，个人回答按意思判对。
- **省 Token**：最近 3 轮原文 + 更早对话摘要；无效回复本地兜底不调用 AI；下一批按需发送；覆盖模式使用短提示。
- **首次说明**：首次安装和每次更新展示使用说明、免责声明与隐私提示，同意后进入。
- **应用内更新**：从 GitHub Releases 检查、下载并安装新版本。

## 技术栈

- Kotlin + Jetpack Compose + Material 3
- Room（KSP）本地数据库
- Retrofit + OkHttp + Gson
- sherpa-onnx 2.0.1 + Kokoro 离线 TTS
- DeepSeek 对话、阿里云百炼 CosyVoice、MiniMax 云端 TTS
- Android Keystore 加密保存用户 API Key

## 构建

环境：Android Studio、JDK 17、Android SDK 35。

```bash
# Debug（包名会加 .ai 后缀，可与正式版共存）
./gradlew assembleDebug

# Release（需要签名配置）
./gradlew assembleRelease
```

正式构建前复制 `keystore.properties.example` 为 `keystore.properties`，填入你自己的密钥库路径和密码。`keystore.properties`、`*.jks`、`local.properties` 已被 `.gitignore` 排除，不要提交。

## API Key 与隐私

仓库不包含任何真实 API Key。DeepSeek、CosyVoice、MiniMax 的 Key 由用户在应用设置页填写，使用 Android Keystore 加密后只保存在本机；界面和日志只显示打码形式。

选择云端对话或云端朗读时，对应文本会发送给所选择的服务商；离线朗读完全在本机完成。应用没有自建账号服务器。

## 提示词

提示词全部随源码公开，主要在：

- [`Constants.kt`](app/src/main/java/com/english/oralstudy/Constants.kt)：基础人设、三种陪练角色、难度分档、纠错严格度、回复顺序、中英文提示词。
- [`PromptSet.kt`](app/src/main/java/com/english/oralstudy/data/llm/PromptSet.kt)：按练习语言、单元和覆盖窗口拼装的动态规则。
- [`ChatViewModel.kt`](app/src/main/java/com/english/oralstudy/ui/viewmodel/ChatViewModel.kt)：覆盖窗口、已问问题、本轮句数上限等运行时约束。
- [`docs/PROMPTS.md`](docs/PROMPTS.md)：提示词位置与设计说明。
- [`docs/prompt-regression-tests.md`](docs/prompt-regression-tests.md)：固定提示词回归用例。

## 项目结构

```text
app/src/main/java/com/english/oralstudy/
├── Constants.kt                 # 全局常量与提示词
├── MainActivity.kt              # 入口
├── data/
│   ├── llm/                     # DeepSeek 调用与提示词拼装
│   ├── tts/                     # Kokoro / CosyVoice / MiniMax
│   ├── local/                   # Room 实体、DAO、数据库
│   ├── processor/               # 文档解析、排句、练习进度
│   ├── settings/                # 偏好设置与密钥别名
│   └── update/                  # 应用内更新
├── ui/
│   ├── screens/                 # 聊天、设置
│   ├── components/              # 文档库、统计、粘贴/追加等
│   └── viewmodel/               # 聊天与练习状态
└── util/                        # 日志、文本、网络工具
```

## 测试

```bash
./gradlew testDebugUnitTest
```

## 第三方组件

- sherpa-onnx：Apache-2.0
- Noto Sans SC、Inter 字体：SIL Open Font License
- 其他依赖遵循各自的开源许可证

## 发布

- 源代码：<https://github.com/zhu-deep/talkrole>
- APK 与更新说明：<https://github.com/zhu-deep/talkapk/releases>
