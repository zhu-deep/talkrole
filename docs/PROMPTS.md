# 提示词位置与拼装说明

提示词全部随源码公开，源码是唯一准绳；本文件只做索引，避免复制后与代码不一致。

## 文件

| 内容 | 位置 |
| --- | --- |
| 英文基础规则 | `Constants.kt` → `EN_BASE_SYSTEM_PROMPT` |
| 中文基础规则 | `Constants.kt` → `ZH_BASE_SYSTEM_PROMPT` |
| 角色陪练：老师 / 同学 / 朋友 | `Constants.kt` → `EN_LINE_TEACHER_PROMPT`、`EN_LINE_CLASSMATE_PROMPT`、`EN_LINE_FRIEND_PROMPT`；中文对应 `ZH_LINE_*` |
| 练习范围：课文对话 / 讨论 / 自由聊天 | `Constants.kt` → `EN_SCOPE_CONVERSATION_RULE`、`SCOPE_DISCUSS_RULE`、`SCOPE_FREE_RULE`；中文对应 `ZH_SCOPE_CONVERSATION_RULE` |
| 难度（入门 / 初级 / 中级 / 高级） | `Constants.kt` → `EN_DIFFICULTY_PROMPT_*`、`ZH_DIFFICULTY_PROMPT_*` |
| 中文拼音开关 | `Constants.kt` → `ZH_PINYIN_RULE_ON`、`ZH_PINYIN_RULE_OFF`；开关值在 `AppSettings.chinesePinyin` |
| 纠错严格度（宽松 / 标准 / 严格） | `Constants.kt` → `EN_STRICTNESS_*_PROMPT`、`ZH_STRICTNESS_*_PROMPT` |
| 回复顺序（先纠错再课文） | `Constants.kt` → `EN_REPLY_ORDER_RULE`、`ZH_REPLY_ORDER_RULE` |
| 语言规则、缩写规则、覆盖规则 | `Constants.kt` → `EN_LANGUAGE_RULE_*`、`ZH_LANGUAGE_RULE_*`、`*_NO_ABBREVIATION_RULE`、`*_COVERAGE_RULE` |
| 动态单元 / 覆盖窗口 / 收尾规则 | `PromptSet.kt` → `unitRule`、`englishCoverageRule`、`chineseCoverageRule`、`englishCompletionRule`、`chineseCompletionRule`、`unitTurnRule` |
| 纠错排版 / 进度状态标记 | `PromptSet.kt` → `correctionFormatRule`、`progressStatusRule` |
| 运行时句数硬上限、窗口内容、已问问题 | `ChatViewModel.kt` |

## 拼装顺序

英文对话大致按以下顺序拼接，后面的规则优先级更高：

1. 基础规则
2. 当前日期
3. 优先级声明
4. 语言规则
5. 角色人设
6. 缩写规则
7. 练习范围
8. 难度
9. 纠错严格度
10. 纠错排版
11. 回复顺序
12. 进度状态标记（仅课文带练）
13. 稳定上下文（单元、范围、覆盖进度）
14. 本轮动态内容（覆盖窗口、已问问题、参考句、句数硬上限）

## 拼音约束

- 中文拼音由设置页独立开关控制，与老师/同学/朋友角色无关，默认开启。
- 开启：三个角色给新表达和纠错示范句附拼音，每个表达只标一次。
- 关闭：只写汉字；用户主动问读音时，只给被问词的拼音。

## 纠错约束

- 宽松：一轮最多 1 处重大错误。
- 标准：只纠 1 处最明显错误。
- 严格：最多 2 处，按严重程度取前 2 处。
- 纠错格式：错误说明一行，错误词/短语用括号；空一行，完整正确句独占一行并用括号包住；有多处时逐处分行。
- 纠错都放在回复开头；中英文句数都以难度块为准，角色只决定语气，空间不够时少覆盖练习点，不省略完整正确句。
- 课文知识要点和覆盖关键短语继续用双引号，不用括号。

## 覆盖约束

- 中英文覆盖模式每批最多 3 个点，实际数量取当前课/单元剩余点数；不足 3 个不跨单元凑数。
- 每轮只练一批，批内每个点一句：英文用双引号标 3–6 个关键词，中文用双引号标 2–6 个汉字关键短语；最后问一个问题就停。
- GO 后进入下一批；WAIT/FIX 留在当前批，不覆盖下一批。
- 讨论和自由聊天仍按单元轮次推进。
- 不要在同一句里既转述又引用同一内容（禁止 X 和 "X"）。
- 课文带练的进度由隐藏状态标记控制：只有 `GO` 才推进一批；`WAIT`/`FIX` 冻结，连续两次后第三轮示范并放行一批。

修改提示词后，请同步更新 `docs/prompt-regression-tests.md`，并运行回归测试。
