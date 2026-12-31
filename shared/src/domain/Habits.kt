package com.zerotwodev.recall.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** How a habit is logged each day. */
enum class HabitKind { CHECK, COUNT, MINUTES }

/** A habit's colour. The UI picks the shade for the current theme. */
enum class HabitColor { CLAY, BLUE, MOSS, PLUM, ROSE, SAND }

data class Habit(
    val id: String,
    val name: String,
    val kind: HabitKind,
    /** Target per day: times for COUNT, minutes for MINUTES, 1 for CHECK. */
    val goal: Int,
    val days: Set<DayOfWeek>,
    val color: HabitColor,
    val paused: Boolean,
)

data class HabitDraft(
    val name: String,
    val kind: HabitKind,
    val goal: Int,
    val days: Set<DayOfWeek>,
    val color: HabitColor,
)

/** One day's entry for one habit. There is at most one per habit per day. */
data class HabitLog(
    val habitId: String,
    val day: LocalDate,
    val amount: Int,
    val note: String?,
    val memoryId: String?,
)

interface HabitRepository {
    /** Every habit that isn't deleted, paused ones too, in the order they were added. */
    fun observeHabits(): Flow<List<Habit>>
    fun observeHabit(id: String): Flow<Habit?>

    /** Logs from [from] to [to], both included. */
    fun observeLogs(from: LocalDate, to: LocalDate): Flow<List<HabitLog>>
    fun observeLogsFor(habitId: String, from: LocalDate, to: LocalDate): Flow<List<HabitLog>>

    suspend fun create(draft: HabitDraft): String
    suspend fun update(id: String, draft: HabitDraft)
    suspend fun setPaused(id: String, paused: Boolean)
    suspend fun delete(id: String)

    /** Sets the day's amount and keeps any note. */
    suspend fun setAmount(habitId: String, day: LocalDate, amount: Int)

    /**
     * Saves the day's amount and note. With [keepAsMemory] a note also becomes a memory on the Timeline,
     * or updates the one made earlier.
     */
    suspend fun saveLog(habitId: String, day: LocalDate, amount: Int, note: String?, keepAsMemory: Boolean)
}

val ALL_DAYS: Set<DayOfWeek> = DayOfWeek.entries.toSet()

const val MAX_HABIT_NAME = 40

fun Habit.isDueOn(day: LocalDate): Boolean = !paused && day.dayOfWeek in days

/** 0 to 1: how much of the day's goal this amount is. */
fun Habit.progress(amount: Int): Float = when {
    amount <= 0 -> 0f
    kind == HabitKind.CHECK -> 1f
    else -> (amount.toFloat() / goal.coerceAtLeast(1)).coerceAtMost(1f)
}

fun Habit.reachedGoal(amount: Int): Boolean = progress(amount) >= 1f

/**
 * How full a day looks in the week strip: the average progress of the habits due that day.
 * A paused habit still counts on days it was logged, so pausing doesn't empty past days.
 */
fun dayFill(habits: List<Habit>, logs: List<HabitLog>, day: LocalDate): Float {
    val amountBy = logs.filter { it.day == day }.associate { it.habitId to it.amount }
    val due = habits.filter { it.isDueOn(day) || (it.paused && (amountBy[it.id] ?: 0) > 0) }
    if (due.isEmpty()) return 0f
    return due.sumOf { it.progress(amountBy[it.id] ?: 0).toDouble() }.toFloat() / due.size
}

/** For the month calendar: nothing, some, or the goal reached. */
enum class DayLevel { NONE, SOME, GOAL }

fun Habit.levelFor(amount: Int): DayLevel = when {
    amount <= 0 -> DayLevel.NONE
    reachedGoal(amount) -> DayLevel.GOAL
    else -> DayLevel.SOME
}

data class HabitMonthSummary(val daysLogged: Int, val total: Int)

fun summarize(logs: List<HabitLog>): HabitMonthSummary {
    val logged = logs.filter { it.amount > 0 }
    return HabitMonthSummary(daysLogged = logged.size, total = logged.sumOf { it.amount })
}

/** "45 min", "2 h", "9 h 40 min". */
fun minutesText(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h h"
        else -> "$h h $m min"
    }
}

/** The amount as people read it: "30 min", "5 times", "Done". */
fun Habit.amountText(amount: Int): String = when (kind) {
    HabitKind.CHECK -> if (amount > 0) "Done" else "Not yet"
    HabitKind.COUNT -> if (amount == 1) "1 time" else "$amount times"
    HabitKind.MINUTES -> minutesText(amount)
}

/** "Every day", "Weekdays", "Weekends" or "Mon, Wed, Fri". */
fun daysText(days: Set<DayOfWeek>): String = when {
    days.size == 7 -> "Every day"
    days == setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY) -> "Weekdays"
    days == setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> "Weekends"
    else -> DayOfWeek.entries.filter { it in days }.joinToString(", ") { it.name.take(3).lowercase().replaceFirstChar(Char::uppercase) }
}

/** Monday is bit 0. Stored this way so a habit's days fit one column. */
fun daysToMask(days: Set<DayOfWeek>): Int = days.fold(0) { mask, d -> mask or (1 shl d.ordinal) }

fun maskToDays(mask: Int): Set<DayOfWeek> = DayOfWeek.entries.filter { mask and (1 shl it.ordinal) != 0 }.toSet()

/**
 * For the nightly question: the habits due on [day] with nothing logged yet, or null when there are none.
 * "Walk isn't logged yet today.", "Walk and Water aren't…", "Walk, Water and 2 more aren't…".
 */
fun notLoggedLine(habits: List<Habit>, logs: List<HabitLog>, day: LocalDate): String? {
    val logged = logs.filter { it.day == day && it.amount > 0 }.map { it.habitId }.toSet()
    val open = habits.filter { it.isDueOn(day) && it.id !in logged }.map { it.name }
    val names = when (open.size) {
        0 -> return null
        1 -> return "${open[0]} isn’t logged yet today."
        2 -> "${open[0]} and ${open[1]}"
        3 -> "${open[0]}, ${open[1]} and ${open[2]}"
        else -> "${open[0]}, ${open[1]} and ${open.size - 2} more"
    }
    return "$names aren’t logged yet today."
}
