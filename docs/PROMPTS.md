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
| 纠错严格度（宽松 / 标准 / 严格） | `Constants.kt` → `EN_STRICTNESS_*_PROMPT`、`ZH_STRICTNESS_*_PROMPT` |
| 回复顺序（先纠错再课文） | `Constants.kt` → `EN_REPLY_ORDER_RULE`、`ZH_REPLY_ORDER_RULE` |
| 语言规则、缩写规则、覆盖规则 | `Constants.kt` → `EN_LANGUAGE_RULE_*`、`ZH_LANGUAGE_RULE_*`、`*_NO_ABBREVIATION_RULE`、`*_COVERAGE_RULE` |
| 动态单元 / 覆盖窗口 / 收尾规则 | `PromptSet.kt` → `unitRule`、`englishCoverageRule`、`englishCompletionRule`、`unitTurnRule` |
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
10. 回复顺序
11. 稳定上下文（单元、范围、覆盖进度）
12. 本轮动态内容（覆盖窗口、已问问题、参考句、句数硬上限）

## 纠错约束

- 宽松：一轮最多 1 处重大错误；纠错说明与正确说法合在 1 句。
- 标准：只纠 1 处最明显错误；说明和正确说法合在 1 句，并计入本轮句数。
- 严格：最多 2 处，按严重程度取前 2 处；每处压成 1 句。
- 中英文纠错都放在回复开头；英文句数以难度块为准，中文句数以角色人设为准（中文难度只控词汇和句长），空间不够时优先保留纠错。

## 覆盖约束

- 英文覆盖模式每个练习点单独一句，句内用双引号标 3–6 个关键词，便于校验覆盖；入门每轮 2 个点，其他难度 3 个点。
- 不要在同一句里既转述又引用同一内容（禁止 X 和 "X"）。
- 按顺序覆盖；本轮覆盖不完就少覆盖，不能跳过未覆盖的点，也不能提前进入下一窗口。

修改提示词后，请同步更新 `docs/prompt-regression-tests.md`，并运行回归测试。
