package com.english.oralstudy.data.processor

import com.english.oralstudy.data.local.entity.Chunk
import com.english.oralstudy.data.local.entity.Lesson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeScheduleTest {

    private fun build(content: String, mergeFragments: Boolean): PracticeSchedule {
        val lesson = Lesson(
            id = 1,
            documentId = 1,
            title = "Chapter 5. Getting dressed. A woman",
            orderIndex = 0
        )
        val chunk = Chunk(
            lessonId = 1,
            content = content,
            orderIndex = 0,
            startOffset = 0,
            endOffset = content.length
        )
        return PracticeScheduleBuilder.build(
            lessons = listOf(lesson),
            chunks = listOf(chunk),
            selectedLessonIds = emptySet(),
            mergeFragments = mergeFragments
        )
    }

    @Test
    fun englishFragmentsAreMergedIntoCompletePoints() {
        val schedule = build(
            """
            Pam puts on some panties.
            A bra.
            A dress.
            Or a blouse/a shirt.
            And a skirt.
            Or some pants.
            And some socks.
            Or some nylons(stockings)
            Or some pantyhose.
            After you put on your clothes, you wear them.
            """.trimIndent(),
            mergeFragments = true
        )

        assertEquals(2, schedule.total)
        assertTrue(schedule.sentences[0].text.contains("a bra", ignoreCase = true))
        assertTrue(schedule.sentences[0].text.contains("pantyhose"))
        assertTrue(schedule.sentences[1].text.startsWith("After you put on"))
    }

    @Test
    fun glossLinesBecomeVocabularyPoints() {
        val schedule = build(
            """
            These people are wearing suits.
            (tie 领带 jacket 夹克 skirt 裙子 pants 裤子 dress shoes 礼服鞋)
            These people are wearing casual clothes.
            """.trimIndent(),
            mergeFragments = true
        )

        assertEquals(3, schedule.total)
        val vocabulary = schedule.sentences[1].text
        assertTrue(vocabulary.startsWith("Vocabulary:"))
        assertTrue(vocabulary.contains("tie"))
        assertTrue(vocabulary.contains("jacket"))
        assertTrue(vocabulary.contains("dress"))
        assertFalse(vocabulary.any { it in '\u4e00'..'\u9fff' })
    }

    @Test
    fun coverageMatchesParaphraseButNotUnrelatedReply() {
        val schedule = build(
            "Dan's alarm clock rings and he wakes up.\nHe gets out of bed.",
            mergeFragments = true
        )

        assertEquals(2, schedule.total)
        assertEquals(0, schedule.lastCoveredIndex("The alarm clock rings and Dan wakes up.", 0, 2))
        assertEquals(
            1,
            schedule.lastCoveredIndex(
                "The alarm clock rings and Dan wakes up. He gets out of bed.",
                0,
                2
            )
        )
        assertNull(schedule.lastCoveredIndex("Nice weather today.", 0, 2))
    }

    @Test
    fun coverageAdvancesOnlyThroughContiguousPoints() {
        val schedule = build(
            "Dan's alarm clock rings.\nHe gets out of bed.\nHe goes into the bathroom.",
            mergeFragments = true
        )

        val covered = schedule.lastCoveredIndex(
            "\"He goes into the bathroom\" comes after that.",
            0,
            3
        )
        assertNull(covered)
    }

    @Test
    fun quotedKeyPhraseCountsAsCovered() {
        val schedule = build(
            "He dries himself off with a towel.",
            mergeFragments = true
        )

        assertEquals(
            0,
            schedule.lastCoveredIndex("Try saying \"dries himself off with a towel\".", 0, 1)
        )
    }

    @Test
    fun chinesePathKeepsRawSentences() {
        val schedule = build(
            """
            Pam puts on some panties.
            A bra.
            A dress.
            """.trimIndent(),
            mergeFragments = false
        )

        assertEquals(3, schedule.total)
        assertEquals("A bra.", schedule.sentences[1].text)
    }

    @Test
    fun chineseCoverageAdvancesThroughExactSentences() {
        val schedule = build(
            "小明每天早上七点起床。\n他先刷牙，然后吃早饭。",
            mergeFragments = false
        )

        assertEquals(
            0,
            schedule.lastCoveredIndex("小明每天早上七点起床。", 0, 2, chinese = true)
        )
        assertEquals(
            1,
            schedule.lastCoveredIndex(
                "小明每天早上七点起床。他先刷牙，然后吃早饭。",
                0,
                2,
                chinese = true
            )
        )
        assertNull(schedule.lastCoveredIndex("今天天气很好。", 0, 2, chinese = true))
    }

    @Test
    fun chineseCoverageAcceptsParaphraseWithoutSkipping() {
        val schedule = build(
            "小明每天早上七点起床。\n他先刷牙，然后吃早饭。",
            mergeFragments = false
        )

        assertEquals(
            0,
            schedule.lastCoveredIndex("小明每天七点起床。", 0, 2, chinese = true)
        )
        assertNull(
            schedule.lastCoveredIndex("他先刷牙，然后吃早饭。", 0, 2, chinese = true)
        )
    }

    @Test
    fun mentionsBatchDistinguishesRelevantFromIrrelevantReply() {
        val schedule = build(
            "She took her cash card out.\nShe inserted the card into the slot.",
            mergeFragments = true
        )

        assertTrue(schedule.mentionsBatch("She took her card out.", 0, 2, chinese = false))
        assertFalse(schedule.mentionsBatch("Keep your cash.", 0, 2, chinese = false))
        assertFalse(schedule.mentionsBatch("Oh", 0, 2, chinese = false))
    }

    @Test
    fun mentionsBatchWorksForChinese() {
        val schedule = build(
            "他先刷牙，然后吃早饭。\n然后他去学校。",
            mergeFragments = false
        )

        assertTrue(schedule.mentionsBatch("先刷牙", 0, 2, chinese = true))
        assertFalse(schedule.mentionsBatch("我不知道", 0, 2, chinese = true))
    }

    @Test
    fun chineseCoverageAcceptsQuotedKeyPhrase() {
        val schedule = build(
            "他先刷牙，然后吃早饭。",
            mergeFragments = false
        )

        assertEquals(
            0,
            schedule.lastCoveredIndex("“先刷牙”之后呢？", 0, 1, chinese = true)
        )
    }
}
