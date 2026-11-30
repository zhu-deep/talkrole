package com.english.oralstudy.data.llm

import com.english.oralstudy.Constants
import com.english.oralstudy.data.settings.AppSettings
import com.english.oralstudy.data.settings.ExplanationMode
import com.english.oralstudy.data.settings.PracticeLanguage

/**
 * 按练习语言取 system prompt 的各个组成块。
 *
 * 一个练习语言对应一整组文案，切语言就是换一个 PromptSet：英文那套教的是英语习得问题
 * （时态、冠词、介词搭配），中文那套教的是语序、量词、了/过，两套混在一条 system prompt 里
 * 模型会挑错重点，所以不做「同一块里写两种语言」的合并。
 */
class PromptSet(private val language: PracticeLanguage) {

    private val isChinese get() = language == PracticeLanguage.ZH

    /** 基础规则：短回复、口语化、纠错给示范句并加双引号 */
    val base: String
        get() = if (isChinese) Constants.ZH_BASE_SYSTEM_PROMPT else Constants.EN_BASE_SYSTEM_PROMPT

    /** 陪练角色人设，mode 取 Constants.CONV_MODE_* */
    fun role(mode: String): String = when (mode) {
        Constants.CONV_MODE_CLASSMATE ->
            if (isChinese) Constants.ZH_LINE_CLASSMATE_PROMPT else Constants.EN_LINE_CLASSMATE_PROMPT

        Constants.CONV_MODE_FRIEND ->
            if (isChinese) Constants.ZH_LINE_FRIEND_PROMPT else Constants.EN_LINE_FRIEND_PROMPT

        else ->
            if (isChinese) Constants.ZH_LINE_TEACHER_PROMPT else Constants.EN_LINE_TEACHER_PROMPT
    }

    /** 练习模式范围规则。讨论和自由两种不含语言特定措辞，两套共用；只有课文角色扮演分语言 */
    fun scope(practiceMode: String, hasDocument: Boolean): String = when {
        !hasDocument -> Constants.SCOPE_FREE_RULE
        practiceMode == "discuss" -> Constants.SCOPE_DISCUSS_RULE
        practiceMode == "free" -> Constants.SCOPE_FREE_RULE
        isChinese -> Constants.ZH_SCOPE_CONVERSATION_RULE
        else -> Constants.EN_SCOPE_CONVERSATION_RULE
    }

    /** 朗读安全：禁止会被逐字母读出或被离线朗读跳过的缩写 */
    val abbreviations: String
        get() = if (isChinese) Constants.ZH_NO_ABBREVIATION_RULE else Constants.EN_NO_ABBREVIATION_RULE

    /** 语言规则 = 练习语言 × 讲解方式，四种组合四块文案 */
    fun languageRule(mode: ExplanationMode): String = when (mode) {
        ExplanationMode.TARGET_ONLY ->
            if (isChinese) Constants.ZH_LANGUAGE_RULE_TARGET_ONLY else Constants.EN_LANGUAGE_RULE_TARGET_ONLY

        ExplanationMode.NATIVE_ASSISTED ->
            if (isChinese) Constants.ZH_LANGUAGE_RULE_ASSISTED else Constants.EN_LANGUAGE_RULE_ASSISTED
    }

    /** 难度：英文锚 CEFR，中文锚 HSK，档位名和存储 key 两边共用 */
    fun difficulty(difficulty: String): String = when (difficulty) {
        Constants.DIFFICULTY_BEGINNER ->
            if (isChinese) Constants.ZH_DIFFICULTY_PROMPT_BEGINNER else Constants.EN_DIFFICULTY_PROMPT_BEGINNER

        Constants.DIFFICULTY_INTERMEDIATE ->
            if (isChinese) Constants.ZH_DIFFICULTY_PROMPT_INTERMEDIATE else Constants.EN_DIFFICULTY_PROMPT_INTERMEDIATE

        Constants.DIFFICULTY_ADVANCED ->
            if (isChinese) Constants.ZH_DIFFICULTY_PROMPT_ADVANCED else Constants.EN_DIFFICULTY_PROMPT_ADVANCED

        else ->
            if (isChinese) Constants.ZH_DIFFICULTY_PROMPT_ELEMENTARY else Constants.EN_DIFFICULTY_PROMPT_ELEMENTARY
    }

    /** 纠错严格度：唯一控制纠正多少的地方，块内带覆盖人设的声明 */
    fun strictness(strictness: String): String = when (strictness) {
        AppSettings.STRICTNESS_LENIENT ->
            if (isChinese) Constants.ZH_STRICTNESS_LENIENT_PROMPT else Constants.EN_STRICTNESS_LENIENT_PROMPT

        AppSettings.STRICTNESS_STRICT ->
            if (isChinese) Constants.ZH_STRICTNESS_STRICT_PROMPT else Constants.EN_STRICTNESS_STRICT_PROMPT

        else ->
            if (isChinese) Constants.ZH_STRICTNESS_STANDARD_PROMPT else Constants.EN_STRICTNESS_STANDARD_PROMPT
    }
}
