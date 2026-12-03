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
        practiceMode == "free" -> Constants.SCOPE_FREE_UNIT_RULE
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

    /** 回复顺序：纠错必须排在课文内容之前，中英文同一套先后 */
    val replyOrder: String
        get() = if (isChinese) Constants.ZH_REPLY_ORDER_RULE else Constants.EN_REPLY_ORDER_RULE

    /** 教学单元规则：对话/讨论/有课文的自由聊天共用，材料是来源而不是朗读脚本 */
    fun unitRule(
        practiceMode: String,
        conversationMode: String,
        unitNumber: Int,
        totalUnits: Int
    ): String {
        val isTeacher = conversationMode == Constants.CONV_MODE_TEACHER
        if (isChinese) {
            val modeRule = when {
                practiceMode == "free" && isTeacher ->
                    "自由聊天模式重点：围绕本单元自然聊，可解释、追问、联系实际；不用逐句总结，也不要出考试式问题。"
                practiceMode == "free" && conversationMode == Constants.CONV_MODE_FRIEND ->
                    "自由聊天模式重点：像朋友聊刚看到的内容，多讲自己的感受、联想和身边的事；不核对理解、不出理解题。"
                practiceMode == "free" ->
                    "自由聊天模式重点：像同学课后闲聊本单元，抓一个细节或观点聊开即可；不用逐句讲解。"
                isTeacher && practiceMode == "discuss" ->
                    "讨论模式重点：提炼观点、评价说法、说明理由，并联系实际；不要只问字面理解题。"
                isTeacher ->
                    "对话模式重点：理解内容、自然追问、推断含义；不要只问字面理解题。"
                conversationMode == Constants.CONV_MODE_FRIEND ->
                    "朋友模式重点：像朋友闲聊刚看到的内容，多讲自己的感受、联想和身边的事；不核对理解、不出理解题。"
                else ->
                    "同学模式重点：像一起读课文的同学，抓一个具体细节互相猜、核对彼此理解；可以追问理由，但不要像老师逐句讲解。"
            }
            val correctionRule = when {
                (practiceMode == "discuss" || practiceMode == "conversation") && conversationMode == Constants.CONV_MODE_FRIEND ->
                    "\n6. 纠错可见性（优先于朋友聊天的节奏，但不改变严格度）：当前严格度判定需要纠正时，第一句先用自然重述给出正确说法，再继续本单元；只做重述，不额外展开讲解（严格度要求的简短说明可以保留）。"
                (practiceMode == "discuss" || practiceMode == "conversation") && !isTeacher ->
                    "\n6. 纠错可见性（优先于同学聊天的节奏，但不改变严格度）：当前严格度判定需要纠正时，第一句先用自然重述给出正确说法，再继续本单元；可以请用户跟着说一遍，但不要像老师逐句讲解。"
                else -> ""
            }
            return """
                教学单元规则（当前第 $unitNumber/$totalUnits 单元）：
                1. 提供的单元是理解材料，不是要逐字朗读的脚本。可以总结、改写和引用关键句，不要求原句出现。
                2. 本单元只围绕提供的材料，不跳到其他章节，不引入材料之外的情节或事实。
                3. 回复简短，一次只问一个核心问题，给用户自然的回答空间。
                4. $modeRule
                5. 用户答非所问时简短澄清并继续；用户理解困难时给提示，不替用户完成回答。$correctionRule
            """.trimIndent()
        }
        val modeRule = when {
            practiceMode == "free" && isTeacher ->
                "Free-chat mode: talk naturally around this unit; explain, follow up or connect to real life, but do not summarize every sentence or ask exam-style questions."
            practiceMode == "free" && conversationMode == Constants.CONV_MODE_FRIEND ->
                "Free-chat mode: chat like a friend about what you just read; share feelings, associations and everyday life, without checking comprehension or quizzing."
            practiceMode == "free" ->
                "Free-chat mode: chat like a classmate after class about one detail or idea in this unit; do not explain every sentence."
            isTeacher && practiceMode == "discuss" ->
                "Discuss mode: focus on viewpoints, evaluation, reasons and real-life connections, not only literal comprehension."
            isTeacher ->
                "Conversation mode: focus on comprehension, natural follow-up and inference, not only literal questions."
            conversationMode == Constants.CONV_MODE_FRIEND ->
                "Friend mode: chat about your own feelings, associations and everyday life after reading; do not check comprehension or quiz the learner."
            else ->
                "Classmate mode: read together like a peer. Pick one concrete detail, guess together and compare how you each understood it; you may ask why, but do not explain every sentence like a teacher."
        }
        val correctionRule = when {
            (practiceMode == "discuss" || practiceMode == "conversation") && conversationMode == Constants.CONV_MODE_FRIEND ->
                "\n6. Correction visibility (overrides the friend-chat pace but not the strictness level): when the current strictness calls for a correction, make the first sentence a natural recast of the correct form, then continue the unit. Recast only; do not add extra explanation beyond what the strictness level requires."
            (practiceMode == "discuss" || practiceMode == "conversation") && !isTeacher ->
                "\n6. Correction visibility (overrides the classmate-chat pace but not the strictness level): when the current strictness calls for a correction, make the first sentence a natural recast of the correct form, then continue the unit. You may invite the learner to say it once, but do not lecture."
            else -> ""
        }
        return """
            Teaching-unit rule (unit $unitNumber of $totalUnits):
            1. Treat the supplied unit as source material, not a script to read aloud. Summarize, paraphrase and quote key phrases freely; exact sentence quotations are not required.
            2. Stay within this unit and its reading position. Do not jump to other chapters or introduce outside plot or facts.
            3. Keep the reply short and ask only one main question, leaving room for a natural learner response.
            4. $modeRule
            5. If the learner goes off-topic, clarify briefly and continue. If they struggle, offer a hint without answering for them.$correctionRule
        """.trimIndent()
    }

    /**
     * 英文课文对话的覆盖窗口规则：所有角色都必须把窗口里的每个练习点带到，
     * 角色只决定语气，不决定覆盖量。编号与最后一条用户消息里的编号练习点对应。
     */
    fun englishCoverageRule(
        conversationMode: String,
        from: Int,
        to: Int,
        total: Int
    ): String {
        val roleRule = when (conversationMode) {
            Constants.CONV_MODE_FRIEND ->
                "Friend role: chat naturally about each point, share feelings or a small personal story, but still touch every point. Do not quiz the learner."
            Constants.CONV_MODE_CLASSMATE ->
                "Classmate role: react like a peer, share a guess or compare how you understood each point. Do not lecture."
            else ->
                "Teacher role: briefly explain each point and check understanding with one comprehension question."
        }
        val correctionRule = when (conversationMode) {
            Constants.CONV_MODE_FRIEND ->
                "\n8. Correction visibility (overrides the friend-chat pace but not the strictness level): when the current strictness calls for a correction, make the first sentence a natural recast of the correct form, then cover the points in order. Do not add extra explanation beyond what the strictness level requires."
            Constants.CONV_MODE_CLASSMATE ->
                "\n8. Correction visibility (overrides the classmate-chat pace but not the strictness level): when the current strictness calls for a correction, make the first sentence a natural recast of the correct form, then cover the points in order. You may invite the learner to say it once; do not lecture."
            else -> ""
        }
        val closingNumber = if (correctionRule.isEmpty()) 8 else 9
        val closing = if (to >= total) {
            "\n$closingNumber. This window reaches the end of the selected passages: after covering every point, give one short takeaway and end. Do not ask a new question."
        } else {
            ""
        }
        return """
            Coverage rule (points $from-$to of $total):
            Priority when instructions conflict: the correction-strictness block comes first, then the difficulty block, then covering this window, then the role's tone. If you cannot both cover every point and follow the first two, cover fewer points in order: never skip an uncovered point and never jump ahead to the next window.
            1. The numbered practice window in the final user message is the only material for this reply. Cover every point you can, in order: respond to it, paraphrase it, or quote a key phrase from it. Never skip an uncovered point and never substitute a different scene or chapter.
            2. Stay inside this window. Do not ask about or mention points before or after it, and do not mention chapter or lesson numbers.
            3. For each point you do cover, write one short sentence with a 3–6 word key phrase from that point inside double quotes, so coverage can be checked (for example: He "picks up his backpack" before leaving). Put the quote inside the sentence and never restate the same content before or after it — never write X and "X". Quote only the key phrase, never the whole clause or sentence. Do not pack several points into one sentence, and do not read the points aloud like a script.
            4. Ask at most one question, about the newest point you covered. Never repeat a question already asked, and never re-ask a point the learner has already answered.
            5. Earlier turns may be from an older session or another chapter; ignore their book position and do not continue from them. This window always wins.
            6. Coverage is mandatory in every role; the role only changes tone, never the material or the reply length. If the role's default scenario list conflicts with corrections, difficulty, or covering the points, corrections and difficulty come first; then cover as many points as the reply allows, in order.
            7. $roleRule$correctionRule$closing
        """.trimIndent()
    }

    /** 英文课文全部练完：不再注入最后一段，也不再追问 */
    fun englishCompletionRule(): String = """
        All selected passages are complete. Do not restart, re-inject or re-quiz any passage. If the learner sends a message, answer it naturally and briefly; do not ask a new practice question or open another chapter.
    """.trimIndent()

    /** 自由聊天走完所选单元：不重开、不追问，只自然回应 */
    fun freeUnitCompletionRule(): String = if (isChinese) {
        """
            所选课文已经聊完。不要重新开始、不要再注入任何单元。用户发消息时自然、简短地回应即可；不要主动追问，也不要开启新的单元或课文。
        """.trimIndent()
    } else {
        """
            All selected units are complete. Do not restart or re-inject any unit. If the learner sends a message, answer naturally and briefly; do not ask a new practice question or open another unit or text.
        """.trimIndent()
    }

    fun unitTurnRule(
        practiceMode: String,
        conversationMode: String,
        turn: Int,
        totalTurns: Int,
        askRetell: Boolean
    ): String {
        val isTeacher = conversationMode == Constants.CONV_MODE_TEACHER
        val isFriend = conversationMode == Constants.CONV_MODE_FRIEND
        if (isChinese) {
            if (practiceMode == "free") {
                if (isTeacher) {
                    return when (turn) {
                        1 -> "本轮是自由聊天第 1/$totalTurns 轮：用一两句话接住本单元内容，提一个自然的问题；不用先总结全段。"
                        2 -> "本轮是自由聊天第 2/$totalTurns 轮：回应我的话，补充一点你的看法或相关经历，再自然追问一句；不要总结全段。"
                        else -> "本轮是自由聊天第 $turn/$totalTurns 轮，也是本单元最后一轮：回应我的话并自然收住；不要再问新问题。"
                    }
                }
                if (isFriend) {
                    return when (turn) {
                        1 -> "本轮是自由聊天第 1/$totalTurns 轮：说你读到这一小段时的真实感受，或联想到自己生活里的一件事，再问我有没有类似感受；不要总结课文，也不要出理解题。"
                        2 -> "本轮是自由聊天第 2/$totalTurns 轮：接我的话，讲一件和这段内容有点关系的小事，再轻松问问我的看法；不要讲课。"
                        else -> "本轮是本单元最后一轮：回应我，说说这件事带给你的感受或联想，用自然的一两句话收住；不要再问新问题，也不要做课堂总结。"
                    }
                }
                return when (turn) {
                    1 -> "本轮是自由聊天第 1/$totalTurns 轮：像同学课后闲聊，抓本单元一个具体细节或观点说出你的看法，再问我觉得呢；不要先总结课文。"
                    2 -> "本轮是自由聊天第 2/$totalTurns 轮：接我的话，补充你的猜测或追问“为什么”；不要讲课。"
                    else -> "本轮是本单元最后一轮：回应我的说法，说出你现在的想法，用一句话收住；不要再问新问题。"
                }
            }
            if (isTeacher) {
                val focus = if (practiceMode == "discuss") {
                    "回应并简短评价我的观点，补充一个理由或例子"
                } else {
                    "回应我的回答，指出一个关键理解"
                }
                return when (turn) {
                    1 -> "本轮是教学单元第 1/$totalTurns 轮：先用一两句话总结单元要点，再围绕材料提一个理解问题；不要逐句朗读，不要一次问多题。"
                    2 -> "本轮是教学单元第 2/$totalTurns 轮：$focus，必要时纠正一个关键错误，再追问一个更具体的问题；不要一次问多题。"
                    else -> "本轮是教学单元第 $turn/$totalTurns 轮，也是本段最后一轮：确认我的理解，补充一个关键点，再给一句收获并用陈述收住；不要再问新问题。"
                }
            }
            if (isFriend) {
                return when (turn) {
                    1 -> "本轮是 $turn/$totalTurns 轮：说你读到这一小段时的真实感受，或联想到自己生活里的一件事，再问我有没有类似感受；不要总结课文，也不要出理解题。"
                    2 -> if (askRetell) {
                        "本轮是 $turn/$totalTurns 轮：说你没太看明白某个地方，请我用大白话给你讲讲那个部分；像朋友求助，不要像老师抽查。"
                    } else {
                        "本轮是 $turn/$totalTurns 轮：先接我的话，再讲一件你身边和这段内容有点关系的小事，然后轻松问问我的看法；不要讲课。"
                    }
                    else -> "本轮是本段最后一轮：回应我，说说这件事让你产生的感受或联想，用自然的一两句话收住；不要再问新问题，也不要做课堂总结。"
                }
            }
            return when (turn) {
                1 -> "本轮是 $turn/$totalTurns 轮：像同学一起读，抓这一段里一个具体细节说出你的猜测，再问我觉得你猜得对不对；不要先总结课文。"
                2 -> if (askRetell) {
                    "本轮是 $turn/$totalTurns 轮：先用一句话说出你的理解，再请我用自己的话讲同一个部分，像同学互相对答案；只问一个问题，不要评分。"
                } else {
                    "本轮是 $turn/$totalTurns 轮：回应我的想法，再像同学讨论一样追问“为什么”或“你从哪句看出来的”；不要讲课。"
                }
                else -> "本轮是本段最后一轮：回应我的说法，说出你最后认同或改变了的理解，用一句话收住这一段；不要再问新问题，也不要像老师作总结。"
            }
        }
        if (practiceMode == "free") {
            if (isTeacher) {
                return when (turn) {
                    1 -> "This is free-chat turn 1 of $totalTurns: pick up the unit in one or two sentences and ask one natural question. Do not summarize the whole unit first."
                    2 -> "This is free-chat turn 2 of $totalTurns: respond to the learner, add one thought or related experience of your own, then ask one natural follow-up. Do not summarize the whole unit."
                    else -> "This is free-chat turn $turn of $totalTurns and the final turn of this unit: respond and close naturally. Do not ask another question."
                }
            }
            if (isFriend) {
                return when (turn) {
                    1 -> "This is free-chat turn 1 of $totalTurns: share how this part genuinely made you feel, or something from your own life it reminded you of, then ask whether the learner has felt the same. Do not summarize or quiz."
                    2 -> "This is free-chat turn 2 of $totalTurns: pick up on what the learner said, tell a small related story from your own life, then casually ask what they think. Do not lecture."
                    else -> "This is the final turn of this unit: respond, share the feeling or personal association this gave you, and close naturally in one or two sentences. Do not ask another question or give a classroom summary."
                }
            }
            return when (turn) {
                1 -> "This is free-chat turn 1 of $totalTurns: chat like a classmate after class. Pick one concrete detail or idea in this unit, say what you think, then ask what the learner thinks. Do not summarize the passage first."
                2 -> "This is free-chat turn 2 of $totalTurns: respond to the learner, add your guess or ask why. Do not lecture."
                else -> "This is the final turn of this unit: respond, say what you now think, and close in one sentence. Do not ask another question."
            }
        }
        if (isTeacher) {
            val focus = if (practiceMode == "discuss") {
                "respond to and briefly evaluate the learner's view, adding one reason or example"
            } else {
                "respond to the learner's answer and point out one key understanding"
            }
            return when (turn) {
                1 -> "This is turn 1 of $totalTurns in the teaching unit: summarize the main point in one or two sentences, then ask one comprehension question. Do not read sentence by sentence or ask multiple questions."
                2 -> "This is turn 2 of $totalTurns in the teaching unit: $focus, correct one key error if needed, then ask one more specific follow-up question. Do not ask multiple questions."
                else -> "This is turn $turn of $totalTurns and the final turn of this unit: confirm the learner's understanding, add one key point, then give one brief takeaway and close with a statement. Do not ask another question."
            }
        }
        if (isFriend) {
            return when (turn) {
                1 -> "This is turn $turn of $totalTurns: share how this short part genuinely made you feel, or something from your own life it reminded you of, then ask whether the learner has felt the same. Do not summarize the passage or quiz them."
                2 -> if (askRetell) {
                    "This is turn $turn of $totalTurns: say you did not quite follow one part and ask the learner to explain that part to you in plain words. Sound like a friend asking for help, not a teacher checking them."
                } else {
                    "This is turn $turn of $totalTurns: pick up on what the learner said, tell a small related story from your own life, then casually ask what they think. Do not lecture."
                }
                else -> "This is the final turn of this unit: respond, share the feeling or personal association this gave you, and close naturally in one or two sentences. Do not ask another question or give a classroom summary."
            }
        }
        return when (turn) {
            1 -> "This is turn $turn of $totalTurns: read together like a classmate. Pick one concrete detail, state your guess about it, then ask whether the learner thinks you guessed right. Do not summarize the passage first."
            2 -> if (askRetell) {
                "This is turn $turn of $totalTurns: state your understanding in one sentence, then ask the learner to explain the same part in their own words, like classmates comparing answers. Ask only one question; do not grade them."
            } else {
                "This is turn $turn of $totalTurns: respond to the learner's idea, then ask a classmate-style question such as why, or which line made them think so. Do not lecture."
            }
            else -> "This is the final turn of this unit: respond to the learner, say what you now agree with or understand differently, and close this part in one sentence. Do not ask another question or summarize like a teacher."
        }
    }

    /** 顺序覆盖规则：材料必须按顺序逐句练 */
    val coverageRule: String
        get() = if (isChinese) Constants.ZH_COVERAGE_RULE else Constants.EN_COVERAGE_RULE

    /** 课文目录：只列标题，让模型知道整本书的骨架而不必看全文 */
    fun outline(titles: List<String>): String {
        if (titles.isEmpty()) return ""
        return buildString {
            appendLine(if (isChinese) "课文目录（按练习顺序）：" else "Document outline (in practice order):")
            titles.take(Constants.PRACTICE_OUTLINE_MAX_TITLES).forEachIndexed { index, title ->
                appendLine("${index + 1}. $title")
            }
        }.trimEnd()
    }
}
