package com.zerotwodev.recall

import com.zerotwodev.recall.presentation.BigMomentAnswers
import com.zerotwodev.recall.presentation.body
import com.zerotwodev.recall.presentation.peopleNames
import kotlin.test.Test
import kotlin.test.assertEquals

class BigMomentTest {
    @Test
    fun splitsPeopleOnCommasAndAnd() =
        assertEquals(listOf("Amma", "Papa", "Rahul"), BigMomentAnswers(people = "Amma, Papa and Rahul, amma").peopleNames())

    @Test
    fun bodySkipsEmptyAnswers() =
        assertEquals("We got the keys", BigMomentAnswers(whatHappened = " We got the keys ", rememberMost = "  ").body())

    @Test
    fun bodyKeepsReflectiveAnswersUnderHeadings() = assertEquals(
        "We got the keys\n\nWhat I want to remember most\nThe empty rooms\n\nFor future me\nIt was worth it",
        BigMomentAnswers(whatHappened = "We got the keys", rememberMost = "The empty rooms", futureYou = "It was worth it").body(),
    )
}
