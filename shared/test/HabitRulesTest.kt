package com.zerotwodev.recall

import com.zerotwodev.recall.domain.ALL_DAYS
import com.zerotwodev.recall.domain.DayLevel
import com.zerotwodev.recall.domain.Habit
import com.zerotwodev.recall.domain.HabitColor
import com.zerotwodev.recall.domain.HabitKind
import com.zerotwodev.recall.domain.HabitLog
import com.zerotwodev.recall.domain.amountText
import com.zerotwodev.recall.domain.dayFill
import com.zerotwodev.recall.domain.daysText
import com.zerotwodev.recall.domain.daysToMask
import com.zerotwodev.recall.domain.isDueOn
import com.zerotwodev.recall.domain.levelFor
import com.zerotwodev.recall.domain.maskToDays
import com.zerotwodev.recall.domain.minutesText
import com.zerotwodev.recall.domain.progress
import com.zerotwodev.recall.domain.summarize
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HabitRulesTest {
    private val monday = LocalDate(2026, 12, 28)
    private val sunday = LocalDate(2026, 12, 27)

    private fun habit(id: String, kind: HabitKind, goal: Int, days: Set<DayOfWeek> = ALL_DAYS, paused: Boolean = false) =
        Habit(id, id, kind, goal, days, HabitColor.CLAY, paused)

    private val walk = habit("walk", HabitKind.MINUTES, 30)
    private val water = habit("water", HabitKind.COUNT, 8)
    private val read = habit("read", HabitKind.CHECK, 1)
    private val gym = habit("gym", HabitKind.CHECK, 1, setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))

    @Test
    fun progressIsCappedAtTheGoal() {
        assertEquals(0.5f, walk.progress(15))
        assertEquals(1f, walk.progress(45))
        assertEquals(1f, read.progress(1))
        assertEquals(0f, water.progress(0))
    }

    @Test
    fun onlyDueHabitsCountTowardsADay() {
        val logs = listOf(HabitLog("walk", sunday, 30, null, null), HabitLog("read", sunday, 1, null, null))
        // Gym isn't due on Sunday, so walk + read + water: (1 + 1 + 0) / 3.
        assertEquals(2f / 3f, dayFill(listOf(walk, water, read, gym), logs, sunday))
        // On Monday gym is due and nothing is logged.
        assertEquals(0f, dayFill(listOf(walk, water, read, gym), logs, monday))
    }

    @Test
    fun pausedHabitsAreNeverDue() {
        assertFalse(walk.copy(paused = true).isDueOn(monday))
        assertEquals(0f, dayFill(listOf(walk.copy(paused = true)), emptyList(), monday))
        // Logged before it was paused: the day keeps its fill.
        assertEquals(1f, dayFill(listOf(walk.copy(paused = true)), listOf(HabitLog("walk", monday, 30, null, null)), monday))
        assertTrue(gym.isDueOn(monday))
        assertFalse(gym.isDueOn(sunday))
    }

    @Test
    fun calendarLevels() {
        assertEquals(DayLevel.NONE, walk.levelFor(0))
        assertEquals(DayLevel.SOME, walk.levelFor(10))
        assertEquals(DayLevel.GOAL, walk.levelFor(30))
    }

    @Test
    fun monthSummaryCountsOnlyDaysWithSomething() {
        val logs = listOf(
            HabitLog("walk", monday, 35, null, null),
            HabitLog("walk", sunday, 0, "rest", null),
            HabitLog("walk", LocalDate(2026, 12, 1), 545, null, null),
        )
        val s = summarize(logs)
        assertEquals(2, s.daysLogged)
        assertEquals("9 h 40 min", minutesText(s.total))
    }

    @Test
    fun wording() {
        assertEquals("45 min", minutesText(45))
        assertEquals("2 h", minutesText(120))
        assertEquals("5 times", water.amountText(5))
        assertEquals("1 time", water.amountText(1))
        assertEquals("Every day", daysText(ALL_DAYS))
        assertEquals("Mon, Wed, Fri", daysText(gym.days))
        assertEquals("Weekends", daysText(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)))
    }

    @Test
    fun daysSurviveTheMask() {
        assertEquals(gym.days, maskToDays(daysToMask(gym.days)))
        assertEquals(127, daysToMask(ALL_DAYS))
    }
}
