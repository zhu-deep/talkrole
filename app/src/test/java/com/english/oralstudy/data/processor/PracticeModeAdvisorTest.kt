package com.english.oralstudy.data.processor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PracticeModeAdvisorTest {

    @Test
    fun englishDialogueIsRecommendedForConversation() {
        val text = """
            A: Good morning. Did you sleep well?
            B: Not really. The ship was rolling all night.
            A: Let's check the mooring lines after breakfast.
            B: Good idea. I'll get the radio.
        """.trimIndent()

        assertEquals(PracticeModeAdvisor.CONVERSATION, PracticeModeAdvisor.recommend(text))
    }

    @Test
    fun chineseDialogueIsRecommendedForConversation() {
        val text = """
            小明：你昨天去码头了吗？
            小红：去了，风很大。
            小明：缆绳都检查过了吗？
            小红：检查过了，没有问题。
        """.trimIndent()

        assertEquals(PracticeModeAdvisor.CONVERSATION, PracticeModeAdvisor.recommend(text))
    }

    @Test
    fun articleIsRecommendedForDiscussion() {
        val text = """
            Safety on deck depends on preparation and clear communication. Before each operation, the crew should review the plan and identify possible hazards.
            Weather conditions can change quickly, so the officer on watch must keep monitoring the forecast and inform the team when conditions deteriorate.
            Good housekeeping also matters. A cluttered deck increases the risk of slips, trips and falls, especially during mooring operations.
        """.trimIndent()

        assertEquals(PracticeModeAdvisor.DISCUSS, PracticeModeAdvisor.recommend(text))
    }

    @Test
    fun chapterHeadingIsNotMistakenForDialogue() {
        val text = """
            Chapter 6: Making a bed.
            The cabin steward starts by stripping the bed.
            He then puts on clean sheets and pillowcases.
            Finally, he checks that everything looks neat.
        """.trimIndent()

        assertEquals(PracticeModeAdvisor.DISCUSS, PracticeModeAdvisor.recommend(text))
    }

    @Test
    fun shortVocabularyListHasNoRecommendation() {
        val text = """
            A bra.
            Some socks.
            A shirt.
            Trousers.
        """.trimIndent()

        assertNull(PracticeModeAdvisor.recommend(text))
    }
}
