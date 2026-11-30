package com.zerotwodev.recall

import com.zerotwodev.recall.domain.Mood
import com.zerotwodev.recall.domain.SuggestionPrompt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SuggestionPromptTest {
    private val spoken = "went to the beach with arya today we had ice cream and the sun set was beautiful"

    @Test
    fun readsAllThreeLines() {
        val reply = """
            TEXT: Went to the beach with Arya today. We had ice cream, and the sunset was beautiful.
            MOOD: happy
            TITLE: "Sunset at the beach"
        """.trimIndent()
        val s = SuggestionPrompt.parse(reply, spoken)
        assertEquals("Went to the beach with Arya today. We had ice cream, and the sunset was beautiful.", s.tidiedText)
        assertEquals(Mood.HAPPY, s.mood)
        assertEquals("Sunset at the beach", s.title)
    }

    @Test
    fun dropsTidyThatChangesNothing() {
        val s = SuggestionPrompt.parse("TEXT: $spoken\nMOOD: none\nTITLE: none", spoken)
        assertTrue(s.isEmpty)
    }

    @Test
    fun dropsTidyThatRewritesTooMuch() {
        val s = SuggestionPrompt.parse("TEXT: A day at the beach.\nMOOD: calm\nTITLE: Beach", spoken)
        assertNull(s.tidiedText)
        assertEquals(Mood.CALM, s.mood)
    }

    @Test
    fun ignoresUnknownMoodAndChatter() {
        val s = SuggestionPrompt.parse("Sure! Here you go.\n**MOOD:** Excited\nTITLE: Beach day.", spoken)
        assertNull(s.mood)
        assertEquals("Beach day", s.title)
    }
}
