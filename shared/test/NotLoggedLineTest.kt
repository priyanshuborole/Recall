package com.zerotwodev.recall

import com.zerotwodev.recall.domain.ALL_DAYS
import com.zerotwodev.recall.domain.Habit
import com.zerotwodev.recall.domain.HabitColor
import com.zerotwodev.recall.domain.HabitKind
import com.zerotwodev.recall.domain.HabitLog
import com.zerotwodev.recall.domain.notLoggedLine
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NotLoggedLineTest {
    private val thursday = LocalDate(2026, 12, 31)

    private fun habit(id: String, days: Set<DayOfWeek> = ALL_DAYS, paused: Boolean = false) =
        Habit(id, id, HabitKind.COUNT, 8, days, HabitColor.BLUE, paused)

    private fun log(id: String, amount: Int) = HabitLog(id, thursday, amount, null, null)

    @Test
    fun namesOnlyDueHabitsWithNothingLogged() {
        val habits = listOf(
            habit("Walk"),
            habit("Water"),
            habit("Gym", days = setOf(DayOfWeek.MONDAY)),
            habit("Read", paused = true),
        )
        assertEquals("Walk isn’t logged yet today.", notLoggedLine(habits, listOf(log("Water", 2)), thursday))
        assertEquals("Walk and Water aren’t logged yet today.", notLoggedLine(habits, listOf(log("Water", 0)), thursday))
    }

    @Test
    fun shortensLongLists() {
        val habits = listOf("A", "B", "C", "D", "E").map { habit(it) }
        assertEquals("A, B and 3 more aren’t logged yet today.", notLoggedLine(habits, emptyList(), thursday))
        assertEquals("C, D and E aren’t logged yet today.", notLoggedLine(habits, listOf(log("A", 1), log("B", 1)), thursday))
    }

    @Test
    fun nothingWhenAllLoggedOrNoHabits() {
        assertNull(notLoggedLine(emptyList(), emptyList(), thursday))
        assertNull(notLoggedLine(listOf(habit("Walk")), listOf(log("Walk", 1)), thursday))
    }
}
