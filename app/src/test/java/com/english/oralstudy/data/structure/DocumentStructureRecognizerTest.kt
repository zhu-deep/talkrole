package com.english.oralstudy.data.structure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentStructureRecognizerTest {

    private fun recognize(text: String) =
        DocumentStructureRecognizer.recognize(text.trimIndent(), "test.txt")

    @Test
    fun `unit contains lessons when unit repeats`() {
        val lessons = recognize(
            """
            Unit 1
            Lesson 1
            Lesson 2
            Unit 2
            Lesson 1
            Lesson 2
            """
        )

        assertEquals(6, lessons.size)
        assertNull(lessons[0].parentIndex)
        assertEquals(0, lessons[1].parentIndex)
        assertEquals(0, lessons[2].parentIndex)
        assertNull(lessons[3].parentIndex)
        assertEquals(3, lessons[4].parentIndex)
        assertEquals(3, lessons[5].parentIndex)
    }

    @Test
    fun `lesson can contain units`() {
        val lessons = recognize(
            """
            Lesson 1
            Unit 1
            Unit 2
            Lesson 2
            Unit 1
            """
        )

        assertEquals(5, lessons.size)
        assertNull(lessons[0].parentIndex)
        assertEquals(0, lessons[1].parentIndex)
        assertEquals(0, lessons[2].parentIndex)
        assertNull(lessons[3].parentIndex)
        assertEquals(3, lessons[4].parentIndex)
    }

    @Test
    fun `section contains chapters`() {
        val lessons = recognize(
            """
            Section 1
            Chapter 1
            Chapter 2
            Section 2
            Chapter 1
            """
        )

        assertEquals(5, lessons.size)
        assertEquals(0, lessons[1].parentIndex)
        assertEquals(0, lessons[2].parentIndex)
        assertEquals(3, lessons[4].parentIndex)
    }

    @Test
    fun `chapter can contain sections`() {
        val lessons = recognize(
            """
            Chapter 1
            Section 1
            Section 2
            Chapter 2
            """
        )

        assertEquals(4, lessons.size)
        assertEquals(0, lessons[1].parentIndex)
        assertEquals(0, lessons[2].parentIndex)
        assertNull(lessons[3].parentIndex)
    }

    @Test
    fun `chinese chapter contains sections`() {
        val lessons = recognize(
            """
            第1章
            第1节
            第2节
            第2章
            """
        )

        assertEquals(4, lessons.size)
        assertEquals("chapter", lessons[0].level)
        assertEquals("section", lessons[1].level)
        assertEquals(0, lessons[1].parentIndex)
        assertEquals(0, lessons[2].parentIndex)
        assertNull(lessons[3].parentIndex)
    }

    @Test
    fun `chinese unit contains lessons`() {
        val lessons = recognize(
            """
            第1单元
            第1课
            第2课
            第2单元
            第1课
            """
        )

        assertEquals(5, lessons.size)
        assertEquals("unit", lessons[0].level)
        assertEquals("lesson", lessons[1].level)
        assertEquals(0, lessons[1].parentIndex)
        assertEquals(0, lessons[2].parentIndex)
        assertEquals(3, lessons[4].parentIndex)
    }

    @Test
    fun `dotted numbering creates parent and children`() {
        val lessons = recognize(
            """
            1.1 Grammar
            1.1.1 Present tense
            1.1.2 Past tense
            1.2 Vocabulary
            """
        )

        assertEquals(4, lessons.size)
        assertNull(lessons[0].parentIndex)
        assertEquals(0, lessons[1].parentIndex)
        assertEquals(0, lessons[2].parentIndex)
        assertNull(lessons[3].parentIndex)
    }

    @Test
    fun `single heading type stays flat`() {
        val lessons = recognize(
            """
            Unit 1
            Unit 2
            Unit 3
            """
        )

        assertEquals(3, lessons.size)
        lessons.forEach { assertNull(it.parentIndex) }
    }

    @Test
    fun `text blocks do not duplicate child content`() {
        val lessons = recognize(
            """
            Unit 1
            This is the unit intro.
            Lesson 1
            This is lesson one body.
            Lesson 2
            This is lesson two body.
            Unit 2
            This is the second unit.
            """
        )

        assertEquals(4, lessons.size)
        assertEquals("Unit 1\nThis is the unit intro.", lessons[0].textContent)
        assertEquals("Lesson 1\nThis is lesson one body.", lessons[1].textContent)
        assertEquals("Lesson 2\nThis is lesson two body.", lessons[2].textContent)
        assertEquals("Unit 2\nThis is the second unit.", lessons[3].textContent)
    }

    @Test
    fun `document order is preserved instead of numeric sorting`() {
        val lessons = recognize(
            """
            Unit 10
            Lesson 1
            Unit 2
            Lesson 2
            """
        )

        assertEquals("Unit 10", lessons[0].title)
        assertEquals("Unit 2", lessons[2].title)
        assertEquals(0, lessons[0].orderIndex)
        assertEquals(1, lessons[1].orderIndex)
        assertEquals(2, lessons[2].orderIndex)
        assertEquals(3, lessons[3].orderIndex)
    }
}
