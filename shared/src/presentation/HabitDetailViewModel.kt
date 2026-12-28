package com.zerotwodev.recall.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zerotwodev.recall.domain.Habit
import com.zerotwodev.recall.domain.HabitLog
import com.zerotwodev.recall.domain.HabitMonthSummary
import com.zerotwodev.recall.domain.HabitRepository
import com.zerotwodev.recall.domain.summarize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

data class HabitDetailUiState(
    val isLoading: Boolean = true,
    val habit: Habit? = null,
    val today: LocalDate? = null,
    /** First day of the month shown. */
    val month: LocalDate? = null,
    val logs: List<HabitLog> = emptyList(),
    val summary: HabitMonthSummary = HabitMonthSummary(0, 0),
    val canGoForward: Boolean = false,
) {
    val notes: List<HabitLog> get() = logs.filter { !it.note.isNullOrBlank() }
}

class HabitDetailViewModel(
    private val habitId: String,
    private val repository: HabitRepository,
    clock: Clock,
) : ViewModel() {

    private val today = clock.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    private val thisMonth = LocalDate(today.year, today.month, 1)
    private val month = MutableStateFlow(thisMonth)

    val uiState: StateFlow<HabitDetailUiState> = month.flatMapLatest { first ->
        val last = first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
        combine(repository.observeHabit(habitId), repository.observeLogsFor(habitId, first, last)) { habit, logs ->
            HabitDetailUiState(
                isLoading = false,
                habit = habit,
                today = today,
                month = first,
                logs = logs,
                summary = summarize(logs),
                canGoForward = first < thisMonth,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitDetailUiState())

    val logEditor = LogEditor(repository, viewModelScope)

    fun openDay(day: LocalDate) {
        val state = uiState.value
        val habit = state.habit ?: return
        if (day > today) return
        logEditor.open(habit, day, state.logs.firstOrNull { it.day == day })
    }

    fun previousMonth() {
        month.value = month.value.minus(1, DateTimeUnit.MONTH)
    }

    fun nextMonth() {
        if (month.value < thisMonth) month.value = month.value.plus(1, DateTimeUnit.MONTH)
    }

    fun setPaused(paused: Boolean) {
        viewModelScope.launch { repository.setPaused(habitId, paused) }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.delete(habitId)
            onDone()
        }
    }
}
