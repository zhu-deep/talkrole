# TalkRole 官网建站文档（给 bolt.new）

这份文档分三部分：

1. 怎么在 bolt.new 里使用
2. 可直接粘贴的完整提示词（主体）
3. 生成后的自检清单与可替换内容

截图素材已放在 `docs/website-assets/`：

- `app-chat-dark.png`：聊天界面，用在首屏手机模型里
- `app-settings-dark.png`：设置界面，用在功能/声音区

---

## 一、怎么在 bolt.new 里使用

1. 打开 bolt.new，新建一个空白项目。
2. 把下面「二、完整提示词」里从「你是一名……」到「验收标准」结束的全部内容复制，粘贴到对话框发送。
3. 等它生成第一版后，在对话框点附件，上传这两张截图，再说一句：

   > 用我上传的 app-chat-dark.png 放进首屏手机模型；app-settings-dark.png 放在功能区的「真实界面」小卡片里。其他布局和配色不要改。

4. 重点检查：右上角中英文切换能不能用、切到英文后有没有残留中文、免费无广告的说明有没有带上 API 费用脚注、中文学习版有没有明确标注「开发中」。
5. 如果 bolt.new 擅自改了颜色、加了渐变、用了真人照片或编了数据，直接回复：

   > 严格使用提示词里的 hex 色值，不要新增颜色；不要用真人照片和虚构数据；不要承诺还没上线的功能；整体保持近黑底 + 青色主光 + 紫色辅助光。

6. 下载按钮先做成占位（链到页面底部），等你有安装包或下载页后再替换链接。不要放 Google Play 徽章，应用还没上架。

---

## 二、完整提示词（复制这一整节发给 bolt.new）

你是一名资深品牌视觉设计师兼前端工程师。请从零构建一个可以直接部署的单页产品官网，产品是 Android 语言学习 App「TalkRole」。网站必须延续 App 的深色夜间视觉系统：近黑背景、青色主光、紫色辅助光、极光光晕、细网格和少量星点，整体有科技感和未来感，但克制、干净、可读。不要做成廉价的“赛博朋克”，也不要套用通用的 AI SaaS 模板。

网站必须支持中文 / English 双语切换，默认中文；英文不是装饰，而是完整可用的第二语言版本。

### 0. 硬性要求

- 单页（One-page），使用 React + Vite + Tailwind CSS，图标用 lucide-react，动画优先用 CSS；确保 `npm run build` 通过。
- 全站响应式：桌面 1440、平板 768、手机 390 宽度下都正常，不能出现横向滚动和文字溢出。
- 全站双语：所有导航、标题、正文、按钮、FAQ、脚注都必须同时有中文和英文两套文案；切换后不能残留另一种语言。
- 语言切换放在顶部导航右侧（下载按钮左边），胶囊样式「中文 | EN」，移动端放进菜单里；默认中文，如果浏览器语言是英文则默认英文；选择写入 localStorage，刷新后保持；切换时更新 `<html lang>`，不刷新页面、不重置滚动位置。
- 中文为主品牌语气，英文用自然的美式英语，不要机器直译。
- 不使用后端，不接真实下载统计，不做假数据。
- 不要虚构用户评价、下载量、评分、媒体报道；不要放 Google Play / App Store 官方徽章（应用尚未上架）。
- 不要使用人物图库照片；视觉主体是 App 界面、几何图形、光效和排版。
- 全站支持 `prefers-reduced-motion`；键盘可聚焦，焦点环用青色；文本对比度达到 WCAG AA。
- 严禁出现真实的 API Key、示例 Key 必须是打码形式（如 `sk-a****9f21`）。

### 1. 品牌与固定文案

- 品牌名：TalkRole
- 标志：四角星，青色到紫色渐变。直接内联下面的 SVG，不要另外生成或替换 logo：

```svg
<svg viewBox="0 0 108 108" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
  <defs>
    <linearGradient id="tr-star" x1="34" y1="34" x2="74" y2="74" gradientUnits="userSpaceOnUse">
      <stop stop-color="#22D3EE"/>
      <stop offset="1" stop-color="#8B5CF6"/>
    </linearGradient>
  </defs>
  <path d="M54 26 L61.5 46.5 L82 54 L61.5 61.5 L54 82 L46.5 61.5 L26 54 L46.5 46.5 Z" fill="url(#tr-star)"/>
</svg>
```

- 定位（中）：AI 语言口语陪练 · Android
- 定位（英）：AI speaking practice for language learners · Android
- Hero eyebrow：`AI LANGUAGE SPEAKING PARTNER`
- Hero 主标题（中，两行）：

  把课文，
  聊成你的口语

  “聊成你的口语”用青色到紫色渐变文字，其余接近白色。渐变只落在文字上。
- Hero 主标题（英，两行）：

  Turn your textbook
  into real conversation

  “into real conversation”用青紫渐变。
- Hero 副标题（中）：上传你正在学的课文，选一位 AI 陪练，用对话把句子真正说出口。老师、同学、朋友三种角色，纠错轻重由你决定。
- Hero 副标题（英）：Upload the text you're studying, pick an AI partner, and actually say the sentences out loud. Choose a teacher, a classmate, or a friend — and decide how strict corrections should be.
- 主按钮（中 / 英）：下载 Android 版 / Download for Android（先链接到页面底部 `#download` 占位）
- 次按钮（中 / 英）：看看怎么练 / See how it works（滚动到功能或流程区）
- Hero 下方一行小字（中）：无广告 · 永久免费 · API Key 只存本机
- Hero 下方一行小字（英）：No ads · Free forever · Your API key stays on your device
- 事实条（4 项，数字用青色）：
  - 中：3 种练习模式 / 3 位 AI 陪练 / 3 种朗读引擎 / 0 广告
  - 英：3 practice modes / 3 AI partners / 3 voice engines / 0 ads
- 页脚 slogan：`Speak it, don't study it.`
- 品牌愿景（页脚或结尾）：
  - 中：为全世界的语言学习者，做一款没有广告、可以一直免费用下去的练习工具。
  - 英：A language practice tool for learners everywhere — no ads, and free to keep using.

### 2. 页面结构（按顺序）

#### 2.1 顶部导航（sticky）

- 左：SVG 星标 + TalkRole。
- 中（锚点滚动）：功能 / 为什么选 TalkRole / 陪练角色 / 声音 / 使用指南 / 中文版 / 常见问题。
  英文：Features / Why TalkRole / Partners / Voices / Guide / Chinese / FAQ。
- 右：语言切换胶囊「中文 | EN」+ 下载 Android 版（小号主按钮）。
- 样式：半透明深色 + `backdrop-blur`，底部 1px 边框 `#2E3B52`；滚动后保持清晰。
- 移动端：汉堡按钮打开下拉菜单，语言切换和下载按钮都在菜单内可点，点击后关闭。

#### 2.2 Hero（首屏）

- 左文右图，桌面约 55/45；移动端上下堆叠，文字在上。
- 背景：深色垂直渐变 + 左上青色极光、右上紫色极光 + 24px 细网格 + 极淡星点。网格和光晕不能抢文字。
- 右侧：CSS 手机模型（圆角 40px、边框 `#2E3B52`、轻微悬浮），屏幕内放上传的 App 聊天截图。若截图未上传，用同色系 CSS 聊天界面占位。
- 手机周围漂浮 3 个小胶囊：老师模式 / 纠错：标准 / 离线朗读（英文版：Teacher / Correction: Standard / Offline voice）。
- 手机背后一层青色径向光晕，下方淡淡倒影。
- 首屏底部放事实条。

#### 2.3 免费与无广告声明（紧接 Hero）

做一条横向高亮信息带，不要做成弹窗：

- 中文标题：没有广告，没有会员，没有订阅。TalkRole 本体永久免费。
- 中文正文：AI 对话和云端朗读使用你自己的 API Key，费用由 DeepSeek / 阿里云按实际用量收取；离线朗读完全免费。
- 英文标题：No ads. No membership. No subscriptions. TalkRole itself is free forever.
- 英文正文：AI chat and cloud voice use your own API key and are billed by DeepSeek / Alibaba Cloud by usage. Offline voice is completely free.

样式：`#0E3A4D` 到 `#2E1F5E` 的暗色渐变底、1px 青色边框、圆角 18px；左侧放一个无广告徽章图标，右侧放一个「了解费用」链接（滚动到 FAQ）。不要写成“所有功能完全免费”这种会误导的表述——必须保留 API 费用说明。

#### 2.4 功能 Bento 区

标题（中 / 英）：不是又一个聊天框 / Not another chatbox
副标题（中 / 英）：从课文到开口，每一步都为“说出来”设计。/ Every step is built around speaking, not just chatting.

6 张卡片，桌面 3 列 × 2 行，移动端 1 列。圆角 18–24px，1px 边框 `#2E3B52`，hover 边框变青色并轻微上浮：

1. 三种练法（MessagesSquare）
   文本对话：分角色演课文，用课文里的句子聊。
   文本讨论：围绕课文主题表达观点。
   自由对话：不绑课文，想聊什么都行。
2. 三位陪练（Users）
   Emma 老师、Bella 同学、Sky 朋友，三种性格、三种纠错方式。
3. 用自己的课文（FileText）
   上传 txt、md、csv 等纯文本，自动识别标题层级并切分单元；可选整篇或指定单元，也能挑一句跟读。
4. 愿意跟读的声音（AudioLines）
   离线 Kokoro 免费；云端 CosyVoice 标准、MiniMax 情感；5 档语速；每句可暂停、继续。
5. 难度与纠错分开（SlidersHorizontal）
   4 档难度只管 AI 的用词和句长；3 档纠错严格度单独控制改多少。
6. 看得见的进步（BarChart3）
   有效练习时长、近 7 天柱状图、连续打卡、今日轮次、发言与回复数。

再补一条窄横条，两个小点：
- 夜间界面：深色是主视觉，也支持浅色和跟随系统。
- 本地优先：密钥加密、文档与会话只存本机。

#### 2.5 为什么选 TalkRole（优势 / 先进性 / 易用性 / 实用性）

标题：为什么是 TalkRole
英文：Why TalkRole

左侧一段总述：
- 中：它不是通用聊天机器人，也不是背单词软件。TalkRole 把你正在学的课文变成一场有角色、有纠错、有声音的对话练习，并且把复杂的技术藏在简单的三步操作后面。
- 英：It's not a generic chatbot, and it's not a vocabulary drill. TalkRole turns the text you're already studying into a conversation with a character, corrections, and real voice — with all the complexity hidden behind three simple steps.

右侧一张对比表（桌面表格，移动端卡片堆叠），三列：通用 AI 聊天 / 背单词 App / TalkRole。行：
- 练什么：自由聊，容易跑题 / 孤立单词和选择题 / 你的课文 + 真实对话
- 纠错：看模型心情，不稳定 / 只判对错 / 三种角色 + 三档严格度
- 声音：通用朗读 / 单词发音 / 离线 + 云端 + 5 档语速 + 跟读
- 费用：常见订阅制 / 广告或会员 / 无广告，本体永久免费
- 数据：通常需要账号 / 通常需要账号 / 无账号，课文与会话存本机

表格下放 6 个优势小卡（图标 + 两行文字），分别强调：
1. 先进性：端云混合语音 — 本地离线模型负责免费朗读，云端音色按需启用，句子级缓存避免重复计费。
2. 先进性：课文感知 — 每次回复只取与当前提问最相关的 3 个课文片段，并锁定你选择的单元，AI 不跑题。
3. 先进性：角色化教学 — 老师、同学、朋友三套人设和三套纠错方式，不是同一个模型换名字。
4. 易用性：三步上手 — 不注册账号，填入一次 Key，上传课文或直接开聊。
5. 实用性：适配真实学习材料 — 纯文本文件、自动章节识别、任选单元、挑句跟读、练习统计。
6. 可信赖：本地优先 — Key 经 Android Keystore 加密，文档、会话、统计留在本机。

每个小卡尽量控制在一句中文 + 一句英文，避免长段落。

#### 2.6 陪练角色区

标题：选一个你愿意开口的人
英文：Choose who you want to talk to
副标题：不是三个换皮 AI，而是三种关系。/ Not three reskins — three different relationships.

三张纵向卡片，分别用青、紫、薄荷色作强调色。圆形渐变头像占位（角色首字母，不要真人照片），加英文小标签 TEACHER / CLASSMATE / FRIEND：

1. Emma · 老师
   先肯定你敢说，再把更地道的说法用引号给你，还会解释为什么这样说更自然。
   适合：想弄明白“到底哪儿错了、该怎么改”。
   示例气泡：`Good try! A more natural way is "He leaves the apartment."`
2. Bella · 同学
   不摆老师架子，先顺着你的话接，再顺手把正确说法递给你。聊上课、作业、周末和吃的。
   适合：有点怕开口，想先随便聊起来。
   示例气泡：`Nice! Wanna keep going with the next part?`
3. Sky · 朋友
   gonna、wanna、haha、no way，一次只回一两句。不直接纠正，用自然接话让你自己听出差别。
   适合：想练真实聊天，敢接话。
   示例气泡：`No way! That's actually pretty good.`

#### 2.7 声音区

标题：三种朗读，按场景选
英文：Three voices for three situations

桌面三列，移动端纵向：
- 离线朗读：免费、无需网络；下载一次离线模型，随时能听。标签 `FREE`。
- 云端 · 标准：CosyVoice 音色，发音更地道；约 ¥1 / 万字符。标签 `CLOUD`。
- 云端 · 情感：MiniMax 自动带情绪，音色随角色切换；约 ¥2 / 万字符。标签 `EMOTIVE`。

下方说明一行：5 档语速（0.5x–1.5x）· 云端默认只读引号里的示范句，可切换整条朗读 · 已缓存的句子重听不重复计费。

加一个装饰性播放条：圆形播放键 + CSS 波形动画，不接真实播放。

#### 2.8 练习流程

标题：三步，把课文变成对话
英文：Three steps to a real conversation

1. 上传课文：支持纯文本，自动识别章节，也可直接自由聊。
2. 选范围和角色：整篇或某一单元；Emma / Bella / Sky；难度和纠错严格度。
3. 开始对话：打字回答，AI 用语音回你；点气泡上的喇叭重听、暂停、跟读。

桌面横向步骤条，移动端纵向；序号用青色描边圆。

#### 2.9 使用指南（重点新增）

标题：第一次用？从这里开始
英文：New here? Start with this
副标题：不需要注册账号。只需要一个 DeepSeek Key，五分钟就能开始。
英文：No account needed. Just one DeepSeek key, and you're ready in five minutes.

做成三列或三张纵向步骤卡，编号 01 / 02 / 03：

##### 01 安装并准备
- 下载并安装 Android 版 TalkRole（下载按钮为占位）。
- 首次打开可下载离线语音模型（约 346MB，建议 Wi-Fi；也可跳过，先用手机自带朗读）。
- 在设置里选择界面语言和外观（默认中文，可切英文；深色/浅色/跟随系统）。

##### 02 申请并填写 DeepSeek Key（AI 对话必需）
用一个带编号的步骤列表，配一个“打码 Key”示意卡（`sk-a****9f21`，不要真实 Key）：
1. 打开 DeepSeek 开放平台 `https://platform.deepseek.com/`（新标签页打开）。
2. 注册并登录账号。
3. 进入 API Keys 页面，创建一个新的 Key。
4. 复制以 `sk-` 开头的一整串字符。Key 通常只完整显示一次，请立刻保存。
5. 回到 TalkRole：设置 →「API Key 与今日用量」→ 粘贴到 DeepSeek API Key → 保存。
6. 状态显示「已保存」即成功。DeepSeek 按实际 token 用量计费，费用在你的 DeepSeek 账户中结算。

提示卡（小字）：
- API Key 相当于密码，不要截图发人、不要上传到网盘。
- TalkRole 用 Android Keystore 加密保存 Key，界面和日志只显示打码形式。
- 如果提示鉴权失败，先检查是否复制完整、是否有多余空格。

##### 03 可选：云端朗读 Key（不填也能用）
1. 登录阿里云百炼控制台 `https://bailian.console.aliyun.com/`（新标签页打开）。
2. 开通百炼服务，进入 API-KEY 管理，创建一个 Key。
3. 回到 TalkRole：设置 →「朗读引擎」→ 选「云端朗读·标准」或「云端朗读·情感」→ 粘贴百炼 API Key → 保存。
4. 云端朗读按字符计费（标准约 ¥1/万字符，情感约 ¥2/万字符）；不填 Key 会自动使用离线朗读。

##### 开始练习
用 4 个小步骤：
1. 上传课文，或在自由对话模式直接开聊。
2. 选择练习范围（整篇或某个单元）、陪练角色、难度与纠错严格度。
3. 打字回应，AI 会给出对话和纠正；点气泡上的喇叭听发音、暂停或跟读。
4. 在「练习统计」里看有效时长、连续打卡和近 7 天记录。

这一段要做得像产品说明书：清楚、可扫读、不要用大段散文。每个外链都加 `target="_blank" rel="noopener noreferrer"`。

#### 2.10 中文学习版（Coming soon）

标题：下一个目标语言：中文
英文：Coming next: learning Chinese

状态徽章（青色描边）：开发中 / IN DEVELOPMENT

正文：
- 中：同一套原理，反过来服务英语母语者。上传中文课文，和 AI 用中文对话；纠错时附上拼音、声调和英文解释；难度按 HSK 分级；朗读使用普通话音色。英语版已经可以使用，中文学习版正在开发中。
- 英：The same method, reversed for English speakers. Upload Chinese texts, chat in Mandarin, and get corrections with pinyin, tones, and plain-English explanations. Difficulty follows HSK levels, and every reply can be read in Mandarin. The English-learning app is available now; the Chinese-learning version is in development.

三个信息胶囊：拼音 + 声调 / HSK 1–4 / 普通话离线与云端音色

按钮：`敬请期待 / Coming soon`（不可点击或点击后显示“开发中”的轻提示；不要伪造等待名单和后端表单）

视觉：这一块可以用紫色为主，和英语版区分，但保持同一套底色和网格。

注意：不要写具体上线日期，不要写“现已支持中文学习”，不要提供假的下载按钮。

#### 2.11 隐私区

标题：你的课文和密钥，留在你的手机里
英文：Your texts and keys stay on your phone

三条要点，配锁、手机、眼睛关闭图标：
- API Key 经 Android Keystore 加密，只存本机，界面和日志只显示打码形式。
- 文档、会话、统计保存在本机数据库，不上传服务器。
- 只有使用 AI 对话或云端朗读时，对应文本才会发送给所选择的服务商。

底部小字：TalkRole 不运营账号系统，也不需要注册。
英文：TalkRole has no account system. You don't need to sign up.

#### 2.12 FAQ（手风琴，双语）

8 个问题，点击展开，默认全部收起：

1. TalkRole 真的免费吗？
   是的。应用本体无广告、无会员、无订阅、永久免费使用。AI 对话和云端朗读需要你自己的 API Key，费用由服务商按实际用量收取；离线朗读完全免费。
   English: Is TalkRole really free?
   Yes. The app itself has no ads, membership, or subscription and is free to use forever. AI chat and cloud voice use your own API key and are billed by the provider by usage; offline voice is completely free.
2. 有广告吗？
   没有。应用内没有广告 SDK，也没有会员弹窗。
3. 需要注册账号吗？
   不需要。只需要在设置里填入自己的 API Key。
4. Key 怎么申请？
   DeepSeek Key 用于 AI 对话，在 platform.deepseek.com 创建；百炼 Key 用于云端朗读，在阿里云百炼控制台创建。使用指南里有分步说明。
5. 需要联网吗？
   AI 对话需要网络；离线朗读和本地记录可以离线使用。
6. 支持哪些文件？
   txt、md、csv 等纯文本；自动识别 UTF-8、GBK、UTF-16 编码和章节标题。
7. 有 iOS 版吗？
   目前只有 Android。
8. 中文学习版什么时候上线？
   正在开发中，暂时没有确定日期。英语学习版现在就可以使用。

#### 2.13 底部下载 CTA

- 大标题（中 / 英）：今天就把课文说出来。/ Start speaking your textbook today.
- 副标题（中 / 英）：带上你正在学的那一篇，和 Emma、Bella 或 Sky 聊十分钟。/ Bring the text you're studying and talk with Emma, Bella, or Sky for ten minutes.
- 按钮：下载 Android 版 / Download for Android（占位链接，旁边小字：安装包即将上线 / APK coming soon）
- 背景加强极光与星点，但文字必须清楚。

#### 2.14 页脚

- 左：星标 + TalkRole + `Speak it, don't study it.`
- 中：功能 / 为什么选 TalkRole / 陪练角色 / 声音 / 使用指南 / 中文版 / 常见问题
- 右：语言切换 / 返回顶部
- 最底：© 2026 TalkRole · Android 应用 · 本页为产品介绍，下载链接待替换
- 不要放虚假备案号或社交账号。

### 3. 视觉系统（必须严格使用）

颜色（网站固定深色，不做浅色切换）：

```
--bg: #070B14
--surface: #0D1322
--surface-2: #131B2E
--surface-3: #1A243D
--primary: #22D3EE
--primary-deep: #0E3A4D
--secondary: #A78BFA
--secondary-deep: #2E1F5E
--tertiary: #5EEAD4
--text: #E2E8F0
--text-muted: #94A3B8
--outline: #64748B
--border: #2E3B52
--error: #FDA4AF
品牌渐变：linear-gradient(135deg, #22D3EE 0%, #8B5CF6 100%)
```

字体：

- 中文 Noto Sans SC，拉丁 Inter，从 Google Fonts 引入。
- 标题 600，正文 400，标签 500。
- H1 桌面 64–72px、手机 38–42px，字距 -0.02em，行高 1.1。
- 区块标题 32–40px；正文 16px / 1.7；小字 13px。
- 不要用衬线体。

形状与质感：

- 卡片圆角 18–24px；按钮胶囊 999px；小标签 10px。
- 卡片背景 `#0D1322` 或 `#131B2E`，1px 边框 `#2E3B52`；hover 边框变 `#22D3EE`，内发光 `rgba(34,211,238,.08)`；不要厚重投影。
- 玻璃只用于导航和悬浮胶囊：`rgba(7,11,20,.72)` + `blur(18px)`，不要全站毛玻璃。
- 网格：24px 间距，线 `rgba(226,232,240,.05)`；交点小圆点 1.4px，透明度 .06。
- 极光：左上青色 `rgba(34,211,238,.38)`、右上紫色 `rgba(167,139,250,.30)`、底部再补一层青色 `.10`；大半径径向渐变并模糊，边缘平滑。
- 星点：20–30 个 1–2px 小点，低速闪烁或漂移，不要铺满天空。

按钮：

- 主按钮：`#22D3EE` 底、`#04252E` 字、胶囊、600 字重；hover 提亮并出现 `0 0 32px rgba(34,211,238,.35)` 光晕。
- 次按钮：透明底、1px `#A78BFA` 边框、`#E2E8F0` 字；hover 填充 `rgba(167,139,250,.12)`。
- 文字链接 hover 变 `#22D3EE`。

图标：lucide-react，线性、1.5–1.75px 描边，青色或紫色，不要大面积填充色块。

动效：

- Hero 星标 6s 缓慢呼吸或微旋转；极光 18–24s 缓慢位移；手机 8s 上下浮动 6px。
- 区块进入视口时淡入上移 16px，卡片错峰 60–80ms。
- 波形可轻微流动；不要全屏粒子爆炸。
- `prefers-reduced-motion` 下关闭全部动画。

### 4. 布局与响应式

- 内容最大宽度 1200px，左右留白 24px（手机 20px）。
- 区块上下间距 96–128px（手机 64–80px）。
- Hero 至少 88vh；导航高 72px。
- 移动端所有多列变单列；角色卡、声音卡、功能卡、指南卡依次堆叠；按钮不小于 44px 高；正文不小于 14px。
- 中英文切换不能造成布局跳动；英文长标题允许换行，不能溢出。
- 锚点滚动预留导航高度：`scroll-margin-top: 88px`。

### 5. SEO 与语义

- 中文 title：TalkRole — 把课文聊成你的口语，无广告的 AI 语言陪练
- 中文 description：TalkRole 是一款 Android AI 语言口语陪练：上传课文，选择老师、同学或朋友角色，用对话练习表达，支持离线与云端朗读。无广告，本体永久免费。
- 英文 title：TalkRole — Turn your textbook into real conversation
- 英文 description：TalkRole is an ad-free Android speaking partner: upload your text, practice with a teacher, classmate, or friend, and hear every reply in offline or cloud voice.
- 使用 header / nav / main / section / footer；每个 section 有 `aria-labelledby`；FAQ 用 button + `aria-expanded`。
- 语言切换按钮有 `aria-label`，当前语言有 `aria-pressed` 或 `aria-current`。
- 图片写有意义的 alt；纯装饰元素 `aria-hidden="true"`。

### 6. 素材

- 用户会提供两张 App 截图：
  - `app-chat-dark.png`：聊天界面，用在 Hero 手机屏幕。
  - `app-settings-dark.png`：设置界面，用在功能区“真实界面”小卡片或声音区。
- 如果截图还没上传：用 CSS 画同色系聊天界面占位，不要用外链图片。
- 不要生成新的 logo、真人照片或应用商店徽章。
- 指南里的 Key 示例必须是打码形式。

### 7. 英文文案规则

- 英文必须完整覆盖所有界面，不能只翻译标题。
- 品牌名 TalkRole 不翻译；角色名 Emma / Bella / Sky 不翻译。
- 语气自然、直接、略偏产品化，不要夸张营销词，不使用 "revolutionary"、"best-in-class" 这类空话。
- 不新增中文版本没有的承诺；免费、无广告、API 费用的表述必须与中文一致。
- 关键英文文案直接使用本提示中给出的版本；其余按同一语气翻译。

### 8. 验收标准

- 单页生成完毕，`npm run build` 通过，浏览器控制台无报错。
- 桌面和手机宽度下无横向滚动、无文字溢出、导航可用。
- 中英文切换完整、即时、可记忆；英文版没有残留中文（品牌名和角色名除外）。
- 所有锚点、按钮、FAQ 手风琴、移动菜单均可交互。
- 免费无广告信息带 API 费用脚注；中文学习版明确标注开发中。
- 颜色、字体、圆角、网格、极光与上述令牌一致；整体像 App 夜间界面的延伸，而不是通用模板。
- 不虚构数据与评价，不出现真实 Key。

---

## 三、生成后自检清单

- [ ] 首屏底色是近黑蓝 `#070B14`，不是纯黑，也不是紫色渐变铺满
- [ ] 主色只用青 `#22D3EE`，辅助只用紫 `#A78BFA`，没有多出第三种高饱和色
- [ ] 标题字重 600、正文 400，中文没有变衬线体
- [ ] 顶部语言切换可在中文和英文之间即时切换，刷新后保持选择
- [ ] 英文版逐段检查过，没有残留中文（TalkRole 和角色名除外）
- [ ] 手机模型里显示的是真实 App 截图，不是随机生成的假界面
- [ ] 免费声明写明“本体免费 + 自带 API Key + 云端按量计费”
- [ ] 完全没有广告、永久免费、服务全球学习者的表述没有被夸大或前后矛盾
- [ ] 使用指南包含 DeepSeek Key 申请步骤、填写位置、百炼 Key 可选说明
- [ ] 中文学习版标注“开发中”，没有假下载按钮和上线日期
- [ ] 没有“10 万用户”“评分 4.9”“用户评价”等虚构内容
- [ ] 没有 Google Play / App Store 徽章
- [ ] 桌面和手机宽度下都无横向滚动，FAQ 能展开收起
- [ ] 页脚有 © 2026 TalkRole，下载按钮是占位状态

## 四、后续要替换的内容

- 下载按钮：拿到 APK 或下载页地址后，把 `#download` 换成真实链接；同时把“安装包即将上线”改成实际说明（例如版本号、支持 Android 8.0 及以上）。
- 截图：这两张是当前手机上的实拍界面。以后界面改版，重新截图并在 bolt.new 里替换同名文件即可。如果要做英文界面截图，可切换 App 界面语言后再截一张。
- 价格：云端朗读的 ¥1 / ¥2 每万字符是服务商公开价，若之后调整，同步改声音区和 FAQ。
- 免费策略：如果以后增加服务器代付、订阅或内购，必须同步修改免费声明和 FAQ，不能继续写“永久免费”。
- 中文学习版：等真正开发完成、有安装包后再把“开发中”改成“现已推出”，并补上下载入口和实际支持范围。
- 隐私说明：如果以后增加账号、云同步，必须同步修改隐私区和 FAQ，不能继续写“只存本机”。