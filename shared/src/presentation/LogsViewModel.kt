package com.zerotwodev.recall.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zerotwodev.recall.domain.Habit
import com.zerotwodev.recall.domain.HabitKind
import com.zerotwodev.recall.domain.HabitLog
import com.zerotwodev.recall.domain.HabitRepository
import com.zerotwodev.recall.domain.dayFill
import com.zerotwodev.recall.domain.isDueOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** Minutes habits grow by this much per tap on the list. */
const val MINUTES_STEP = 10

data class WeekDay(val date: LocalDate, val fill: Float, val isToday: Boolean)

data class HabitRow(val habit: Habit, val log: HabitLog?) {
    val amount: Int get() = log?.amount ?: 0
}

data class LogsUiState(
    val isLoading: Boolean = true,
    val today: LocalDate? = null,
    val selected: LocalDate? = null,
    val week: List<WeekDay> = emptyList(),
    /** Due on the selected day. */
    val due: List<HabitRow> = emptyList(),
    /** Not planned for the selected day, but still loggable. */
    val other: List<HabitRow> = emptyList(),
    val paused: List<Habit> = emptyList(),
) {
    val loggedCount: Int get() = due.count { it.amount > 0 }
    val hasHabits: Boolean get() = due.isNotEmpty() || other.isNotEmpty() || paused.isNotEmpty()
}

class LogsViewModel(
    private val repository: HabitRepository,
    private val clock: Clock,
) : ViewModel() {

    private fun today(): LocalDate = clock.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

    private val today = today()
    private val selected = MutableStateFlow(today)

    val uiState: StateFlow<LogsUiState> = combine(
        repository.observeHabits(),
        repository.observeLogs(today.minus(6, DateTimeUnit.DAY), today),
        selected,
    ) { habits, logs, day ->
        val active = habits.filter { !it.paused }
        val dayLogs = logs.filter { it.day == day }.associateBy { it.habitId }
        val rows = active.map { HabitRow(it, dayLogs[it.id]) }
        LogsUiState(
            isLoading = false,
            today = today,
            selected = day,
            week = (6 downTo 0).map { back ->
                val date = today.minus(back, DateTimeUnit.DAY)
                WeekDay(date, dayFill(habits, logs, date), date == today)
            },
            due = rows.filter { it.habit.isDueOn(day) },
            other = rows.filter { !it.habit.isDueOn(day) },
            paused = habits.filter { it.paused },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LogsUiState())

    val logEditor = LogEditor(repository, viewModelScope)

    fun selectDay(day: LocalDate) {
        if (day <= today) selected.value = day
    }

    /** The round button on a row: tick for done-or-not, +1 for counts, +10 for minutes. */
    fun quickLog(row: HabitRow) {
        val day = selected.value
        val next = when (row.habit.kind) {
            HabitKind.CHECK -> if (row.amount > 0) 0 else 1
            HabitKind.COUNT -> row.amount + 1
            HabitKind.MINUTES -> row.amount + MINUTES_STEP
        }
        viewModelScope.launch { repository.setAmount(row.habit.id, day, next) }
    }

    fun decrease(row: HabitRow) {
        if (row.amount <= 0) return
        viewModelScope.launch { repository.setAmount(row.habit.id, selected.value, row.amount - 1) }
    }

    fun openSheet(row: HabitRow) = logEditor.open(row.habit, selected.value, row.log)
}
