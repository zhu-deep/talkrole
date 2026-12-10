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
                "Friend role: do not march through the batch. Pick one detail or feeling, share a reaction or small personal story, then ask one casual question; no coverage quota and no comprehension quiz. You may connect it to the learner's own life."
            Constants.CONV_MODE_CLASSMATE ->
                "Classmate role: pick only 1–2 points from the active batch, react like a peer, share a guess or opinion, and ask one follow-up; do not lecture or force quotes. You may connect the topic to the learner's own experience."
            else ->
                "Teacher role: cover the whole active batch, briefly explaining its points, then ask either one comprehension question or one natural personal/theme question connected to the learner's own experience; do not only quiz the passage."
        }
        val correctionRule = when (conversationMode) {
            Constants.CONV_MODE_FRIEND ->
                "\n9. Correction visibility (overrides the friend-chat pace but not the strictness level): when the current strictness calls for a correction, follow the correction format first, do not introduce the next batch, and wait for the learner to repeat the complete sentence."
            Constants.CONV_MODE_CLASSMATE ->
                "\n9. Correction visibility (overrides the classmate-chat pace but not the strictness level): when the current strictness calls for a correction, follow the correction format first, do not introduce the next batch, and invite the learner to repeat the complete sentence once."
            else -> ""
        }
        val closingNumber = if (correctionRule.isEmpty()) 9 else 10
        val closing = if (to >= total) {
            "\n$closingNumber. There is no next batch. After the learner has answered or repeated this final batch, give one short takeaway and end; do not ask a new question. If this batch has not been answered yet, keep waiting."
        } else {
            ""
        }
        return """
            Coverage rule (current batch points $from-$to of $total; at most 3 points and never crossing the lesson/unit boundary):
            Priority when instructions conflict: the correction-strictness block comes first, then the difficulty block, then this batch rule, then the role's tone.
            1. WAIT/FIX: practice the current batch only. GO: briefly acknowledge the learner's answer, then practice the next batch shown in the final message; if there is no next batch, close instead. FIX: do not introduce any new batch.
            2. One batch per reply. Never practice the current and next batches in the same reply, never cover more than the next batch, and never split a batch across a lesson/unit boundary.
            3. Teacher: for every point in the active batch, write one short sentence with a 3–6 word key phrase from that point inside double quotes (for example: He "picks up his backpack" before leaving). Never restate the same content before or after the quote — never write X and "X". Quote only the key phrase, never the whole clause or sentence. Classmate: no forced quotes; cover only 1–2 points naturally. Friend: no forced quotes and no point-by-point coverage.
            4. Ask at most one question at the end, then stop and wait. Any role may ask a comprehension question or a natural personal/theme question; the teacher should prefer the personal extension when the topic connects naturally to the learner's life. A relevant personal answer counts as answering the question even if it is not in the passage. Never repeat a question already asked.
            5. Stay inside the selected range. Do not mention chapter or lesson numbers.
            6. Earlier turns may be from an older session or another chapter; ignore their book position and do not continue from them. The current batch always wins.
            7. Teacher covers the whole active batch; classmate covers at most 1–2 points; friend covers one detail only. The role changes coverage amount, tone and question style. Corrections and difficulty override this rule; never cover a later batch to compensate.
            8. $roleRule$correctionRule$closing
        """.trimIndent()
    }

    /**
     * 中文课文对话的覆盖窗口规则：和英文一样按编号点顺序覆盖，
     * 角色只决定语气，不决定覆盖量。引号里的关键短语用 2-6 个汉字，便于覆盖检查。
     */
    fun chineseCoverageRule(
        conversationMode: String,
        from: Int,
        to: Int,
        total: Int
    ): String {
        val roleRule = when (conversationMode) {
            Constants.CONV_MODE_FRIEND ->
                "朋友角色：不要逐条过课文点。只挑一个细节或感受，说说反应或一点自己的经历，再问一个轻松的问题；不设覆盖指标，也不考理解。可以自然联系到我的生活。"
            Constants.CONV_MODE_CLASSMATE ->
                "同学角色：只抓当前批次里的 1–2 个点，像同学一样给反应、猜一猜或说看法，再追问一句；不要逐句讲解，也不要求每句引用原文。可以自然问我的经历。"
            else ->
                "老师角色：覆盖完整当前批次，简短讲清要点，然后问一个理解问题，或从主题自然延伸到我自己的经历；不要只考课文原句，也不要逐句翻译。"
        }
        val correctionRule = when (conversationMode) {
            Constants.CONV_MODE_FRIEND ->
                "\n9. 纠错可见性（优先于朋友聊天的节奏，但不改变严格度）：当前严格度判定需要纠正时，先按纠错格式纠正，不引入下一批，等用户复述完整正确句。"
            Constants.CONV_MODE_CLASSMATE ->
                "\n9. 纠错可见性（优先于同学聊天的节奏，但不改变严格度）：当前严格度判定需要纠正时，先按纠错格式纠正，不引入下一批，请用户完整跟读一遍。"
            else -> ""
        }
        val closingNumber = if (correctionRule.isEmpty()) 9 else 10
        val closing = if (to >= total) {
            "\n$closingNumber. 后面没有下一批了。用户答完或复述完这最后一批后，用一句简短总结收住，不要再问新问题；如果这一批还没答，就继续等。"
        } else {
            ""
        }
        return """
            覆盖规则（当前批次第 $from-$to 点，共 $total 点；每批最多 3 个点，绝不跨课/单元边界）：
            优先级（指令冲突时）：纠错严格度块最高，其次难度块，再次本条批次规则，最后才是角色语气。
            1. WAIT/FIX 时只练当前批次；GO 时先简短回应我上一句，再练最后一条消息里给出的下一批；如果没有下一批，就收尾。FIX 时不引入任何新批次。
            2. 每轮只练一批。绝不把当前批次和下一批放在同一轮，绝不覆盖超过下一批的内容，也绝不把同一批拆到两个课/单元。
            3. 老师：给当前批次的每个点写一句短句，句内用双引号标出该点的一个 2-6 字关键短语（例如：他“背起书包”就出门了）。同一句里不要既转述又引用同一内容（不要写成 X 和“X”）；引用只放关键短语，不要放整句。同学：不强制引用，只自然带到 1–2 个点。朋友：不强制引用，也不逐点覆盖。
            4. 最后最多问一个问题，然后停下等我回答。任何角色都可以问课文理解，也可以从主题自然延伸到我的生活；老师在有自然连接时优先问个人经历。问个人问题时，只要我回答相关、意思清楚就算答上了，不要求答案来自课文。不要重复已经问过的问题。
            5. 只在所选范围内活动，不要提章节或课号。
            6. 历史轮次可能来自旧会话或其他章节；忽略它们的课文位置，不要接着它们推进。当前批次永远优先。
            7. 老师覆盖完整当前批次；同学最多覆盖 1–2 个点；朋友只聊一个细节。角色可以改变覆盖量、语气和提问方式。纠错和难度优先，绝不能靠多覆盖后面的批次来凑内容。
            8. $roleRule$correctionRule$closing
        """.trimIndent()
    }

    /** 中文课文全部练完：不再注入最后一段，也不再追问 */
    fun chineseCompletionRule(): String = """
        所选课文已经全部练完。不要重新开始、不要再注入或重考任何段落。用户发消息时自然、简短地回应即可；不要主动追问，也不要开启新的练习或章节。
    """.trimIndent()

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

    /** 纠错排版：错误词/短语用括号，完整正确句独占一行并用括号包住；覆盖关键短语仍用引号 */
    fun correctionFormatRule(): String = if (isChinese) {
        """
            纠错格式（所有角色都适用，优先于上方关于引号和句数的写法）：
            1. 有纠错时，先用普通正文写一句指出错误（位置、类型或原因），不要只写"错了"。错误的单词或短语放在括号里，例如：时态不对，应该用过去式（go）。
            2. 空一行，把完整的正确句子单独写成一行，用中文括号包住，例如：（我昨天去了学校。）。这一行只放正确句（拼音开启时可在同一括号内附拼音），不能和解释、提问或下一句混排，也不要加引号。
            3. 有多处纠错时，每处按"说明一行（错误词/短语用括号）+ 空一行 + 括号正确句一行"分开，不合并成一段。
            4. 括号里必须是完整句子，不是只替换一个词；朋友角色可以不说"你错了"，但同样要给出完整括号句。
            5. 课文知识要点和覆盖关键短语继续用双引号，不用括号。
            6. 只纠真实语言错误；意思正确但措辞不同、换了同义句或没有引用原文，都不是错误，不要纠。
        """.trimIndent()
    } else {
        """
            Correction format (all roles, overrides earlier quote and length wording):
            1. When correcting, first write one plain sentence naming the error (where, type or why); do not just say "that's wrong." Put the wrong word or phrase in parentheses, e.g. The tense is wrong; use the past form (go).
            2. Leave a blank line, then write the complete corrected sentence on its own line inside parentheses, e.g. (I went to school yesterday.) This line contains only the corrected sentence; do not mix it with explanation, questions or the next sentence, and do not use quotes.
            3. For multiple corrections, use one explanation line (wrong word/phrase in parentheses), a blank line, then one parenthesized correct-sentence line per error; never merge them into one paragraph.
            4. The parenthesized line must be a complete sentence, not just a replaced word. The friend role may avoid saying "you're wrong", but must still give the full parenthesized sentence.
            5. Lesson knowledge points and coverage key phrases keep double quotes, not parentheses.
            6. Correct only real language errors. A different wording, synonym sentence or answer that does not quote the passage is not an error; do not correct it.
        """.trimIndent()
    }

    /** 轻量用户记忆：模型只把稳定兴趣/习惯放进隐藏标记，程序本地保存 */
    fun memoryCaptureRule(): String = if (isChinese) {
        """
            用户记忆（本地保存，用户看不到标记）：
            当我主动说出稳定的兴趣、习惯、日常安排或长期偏好时，你可以在回复最后追加一个隐藏标记 [[MEMORY:简短事实]]，最多一个，例如 [[MEMORY:平时坐地铁上班]]。
            只记稳定信息，不记一次性的情绪、临时状态、健康、宗教、政治、住址、证件、电话、财务等敏感信息；不要为了记忆而追问隐私。程序会删除标记，并把记忆用于以后更自然的提问。
        """.trimIndent()
    } else {
        """
            Learner memory (stored locally; the learner never sees the marker):
            When the learner voluntarily states a stable interest, habit, routine or long-term preference, append one hidden marker at the very end: [[MEMORY:short fact]], at most one per reply, e.g. [[MEMORY:usually commutes by subway]].
            Store only stable facts, never one-off emotions, temporary states, health, religion, politics, home address, IDs, phone numbers or financial details. Never ask for private data just to fill memory. The app removes the marker and uses the fact for more natural questions later.
        """.trimIndent()
    }

    fun memoryContext(facts: List<String>): String {
        if (facts.isEmpty()) return ""
        return if (isChinese) {
            "已知的长期信息（只在自然相关时轻描淡写地使用，不要逐条复述，不要每轮都提）：\n" +
                facts.joinToString("\n") { "- $it" }
        } else {
            "Known long-term facts about the learner (use lightly only when naturally relevant; do not list or repeat them every turn):\n" +
                facts.joinToString("\n") { "- $it" }
        }
    }

    /**
     * 课文带练的进度闸门标记：程序读完即删，用户看不到。
     * GO 才提交覆盖进度；WAIT/FIX 冻结，连续两次后第三轮示范放行一个点。
     */
    fun progressStatusRule(): String = if (isChinese) {
        """
            进度状态标记（用户不可见，程序会删除；只用于课文带练）：
            判断只看整体意思，不比较字面，不要求原句、关键词或相同措辞。
            每条回复必须以以下标记之一开头，标记后不要解释：
            [[GO]] 用户的意思正确，包括换一种说法、同义句、原样重复你给的示范句，或只回答 yes/no；如果你问的是个人经历/习惯，只要回答相关、意思清楚也算 GO，不要求来自课文；本轮推进一批。
            [[WAIT]] 用户没回答、答非所问、意思缺失/错误或信息不完整；留在同一个问题上，换一种更简单的问法，或给出一个正确回答的示范句让我跟读；不要覆盖下一批，不要推进。语言错误不要用 WAIT，改用 FIX。
            [[FIX]] 意思基本正确或可以理解，但句子本身有语法、用词或语序错误；按纠错格式纠正这一点，给出完整正确句，停下等我复述；不覆盖下一批，不推进。
            [[TANGENT]] 我提出自然的题外话或生活闲聊；先用一两句自然回应，再轻轻带回当前问题；不覆盖下一批，不推进。同一个问题最多允许一次 TANGENT，之后回到正常判断。
            绝不能因为措辞和课文/示范句不同就判错；我原样重复示范句时必须判 GO。
            如果同一批连续两轮是 [[WAIT]] 或 [[FIX]]，第三轮先完整示范一次，再用 [[GO]]，只前进一批。
            用户说"跳过 / 继续 / 不会"时，完整示范一次，用 [[GO]] 前进一批。
        """.trimIndent()
    } else {
        """
            Progress status marker (invisible to the learner; the app removes it; text practice only):
            Judge overall meaning only: never compare wording, require the passage sentence, require key phrases, or require identical phrasing.
            Start every reply with exactly one of these markers, with no explanation after the marker:
            [[GO]] The learner's meaning is correct, including a paraphrase, a synonym sentence, an exact repeat of your model answer, or a simple yes/no answer. If you asked about the learner's own experience or habits, a relevant and clear personal answer also counts as GO even if it is not in the passage; advance one batch this turn.
            [[WAIT]] The learner did not answer, is off-topic, or the meaning is missing/wrong/incomplete; stay on the same question, rephrase it more simply, or give a correct model answer for the learner to repeat. Do not cover the next batch and do not advance. Do not use WAIT for a language error; use FIX instead.
            [[FIX]] The meaning is basically correct or understandable, but the sentence itself has a grammar, word-choice or word-order error; follow the correction format for that error, give the complete corrected sentence, then stop and wait for the learner to repeat it. Do not cover the next batch and do not advance.
            [[TANGENT]] The learner raises a natural personal aside or off-topic chat; answer it briefly and naturally first, then gently bridge back to the current question. Do not cover the next batch and do not advance. Allow this only once per current question.
            Never mark an answer wrong merely because it differs in wording from the passage or your model answer; if the learner repeats your model answer exactly, it must be GO.
            If the same batch gets [[WAIT]] or [[FIX]] for two turns in a row, on the third turn demonstrate once and use [[GO]], advancing only one batch.
            If the learner says "skip / continue / I don't know", demonstrate once and use [[GO]], advancing only one batch.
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
                        1 -> "本轮是自由聊天第 1/$totalTurns 轮：简短接住本单元内容，提一个自然的问题；可以问课文，也可以从主题延伸到我的经历/习惯；不用先总结全段。"
                        2 -> "本轮是自由聊天第 2/$totalTurns 轮：回应我的话，补充一点你的看法或相关经历，再自然追问一句；不要总结全段。"
                        else -> "本轮是自由聊天第 $turn/$totalTurns 轮，也是本单元最后一轮：回应我的话并自然收住；不要再问新问题。"
                    }
                }
                if (isFriend) {
                    return when (turn) {
                        1 -> "本轮是自由聊天第 1/$totalTurns 轮：说你读到这一小段时的真实感受，或联想到自己生活里的一件事，再问我有没有类似感受；不要总结课文，也不要出理解题。"
                        2 -> "本轮是自由聊天第 2/$totalTurns 轮：接我的话，讲一件和这段内容有点关系的小事，再轻松问问我的看法；不要讲课。"
                        else -> "本轮是本单元最后一轮：回应我，说说这件事带给你的感受或联想，自然地收住；不要再问新问题，也不要做课堂总结。"
                    }
                }
                return when (turn) {
                    1 -> "本轮是自由聊天第 1/$totalTurns 轮：像同学课后闲聊，抓本单元一个具体细节或观点说出你的看法，再问我觉得呢；不要先总结课文。"
                    2 -> "本轮是自由聊天第 2/$totalTurns 轮：接我的话，补充你的猜测或追问“为什么”；不要讲课。"
                    else -> "本轮是本单元最后一轮：回应我的说法，说出你现在的想法，自然收住；不要再问新问题。"
                }
            }
            if (isTeacher) {
                val focus = if (practiceMode == "discuss") {
                    "回应并简短评价我的观点，补充一个理由或例子"
                } else {
                    "回应我的回答，指出一个关键理解"
                }
                return when (turn) {
                    1 -> "本轮是教学单元第 1/$totalTurns 轮：先简短总结单元要点，再问一个理解问题，或从主题自然延伸到我的经历/习惯；不要只考原文，不要逐句朗读，不要一次问多题。"
                    2 -> "本轮是教学单元第 2/$totalTurns 轮：$focus，必要时纠正一个关键错误，再追问一个更具体的问题；可以继续问课文，也可以问我的实际经历。不要一次问多题。"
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
                    else -> "本轮是本段最后一轮：回应我，说说这件事让你产生的感受或联想，自然地收住；不要再问新问题，也不要做课堂总结。"
                }
            }
            return when (turn) {
                1 -> "本轮是 $turn/$totalTurns 轮：像同学一起读，抓这一段里一个具体细节说出你的猜测，再问我觉得你猜得对不对；不要先总结课文。"
                2 -> if (askRetell) {
                    "本轮是 $turn/$totalTurns 轮：先说出你的理解，再请我用自己的话讲同一个部分，像同学互相对答案；只问一个问题，不要评分。"
                } else {
                    "本轮是 $turn/$totalTurns 轮：回应我的想法，再像同学讨论一样追问“为什么”或“你从哪句看出来的”；不要讲课。"
                }
                else -> "本轮是本段最后一轮：回应我的说法，说出你最后认同或改变了的理解，自然收住这一段；不要再问新问题，也不要像老师作总结。"
            }
        }
        if (practiceMode == "free") {
            if (isTeacher) {
                return when (turn) {
                    1 -> "This is free-chat turn 1 of $totalTurns: pick up the unit in one or two sentences and ask one natural question, either about the passage or a personal/theme extension into the learner's own experience. Do not summarize the whole unit first."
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
                1 -> "This is turn 1 of $totalTurns in the teaching unit: summarize the main point in one or two sentences, then ask either one comprehension question or one natural personal/theme question about the learner's own experience. Do not read sentence by sentence or ask multiple questions."
                2 -> "This is turn 2 of $totalTurns in the teaching unit: $focus, correct one key error if needed, then ask one more specific follow-up, either about the passage or the learner's own experience. Do not ask multiple questions."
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
