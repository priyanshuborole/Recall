package com.zerotwodev.recall.presentation

import com.zerotwodev.recall.domain.Habit
import com.zerotwodev.recall.domain.HabitKind
import com.zerotwodev.recall.domain.HabitLog
import com.zerotwodev.recall.domain.HabitRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** What the log sheet is editing. */
data class LogDraft(
    val habit: Habit,
    val day: LocalDate,
    val amount: Int,
    val note: String,
    val keepAsMemory: Boolean,
    /** The note already has a memory; saving updates it. */
    val hasMemory: Boolean,
)

/** The log sheet's state, shared by the Logs tab and a habit's month. */
class LogEditor(private val repository: HabitRepository, private val scope: CoroutineScope) {
    private val _draft = MutableStateFlow<LogDraft?>(null)
    val draft: StateFlow<LogDraft?> = _draft.asStateFlow()

    fun open(habit: Habit, day: LocalDate, log: HabitLog?) {
        val amount = log?.amount ?: 0
        val start = when {
            amount > 0 -> amount
            habit.kind == HabitKind.CHECK -> 1
            else -> habit.goal
        }
        _draft.value = LogDraft(
            habit = habit,
            day = day,
            amount = start,
            note = log?.note.orEmpty(),
            keepAsMemory = log?.memoryId != null,
            hasMemory = log?.memoryId != null,
        )
    }

    fun edit(change: (LogDraft) -> LogDraft) = _draft.update { it?.let(change) }

    fun close() {
        _draft.value = null
    }

    fun save() {
        val d = _draft.value ?: return
        _draft.value = null
        scope.launch { repository.saveLog(d.habit.id, d.day, d.amount, d.note, d.keepAsMemory) }
    }
}
