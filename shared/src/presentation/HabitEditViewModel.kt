package com.zerotwodev.recall.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zerotwodev.recall.domain.ALL_DAYS
import com.zerotwodev.recall.domain.HabitColor
import com.zerotwodev.recall.domain.HabitDraft
import com.zerotwodev.recall.domain.HabitKind
import com.zerotwodev.recall.domain.HabitRepository
import com.zerotwodev.recall.domain.MAX_HABIT_NAME
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek

data class HabitForm(
    val isLoading: Boolean = false,
    val name: String = "",
    val kind: HabitKind = HabitKind.CHECK,
    /** Kept as text so the field can be empty while typing. */
    val goal: String = "",
    val days: Set<DayOfWeek> = ALL_DAYS,
    val color: HabitColor = HabitColor.CLAY,
) {
    val goalNumber: Int? get() = goal.toIntOrNull()?.takeIf { it in 1..1_000 }
    val canSave: Boolean get() = name.isNotBlank() && days.isNotEmpty() && (kind == HabitKind.CHECK || goalNumber != null)
}

/** New habit when [habitId] is null, else edits that habit. */
class HabitEditViewModel(
    private val habitId: String?,
    private val repository: HabitRepository,
) : ViewModel() {

    private val _form = MutableStateFlow(HabitForm(isLoading = habitId != null))
    val form: StateFlow<HabitForm> = _form.asStateFlow()

    val isEditing: Boolean get() = habitId != null

    init {
        if (habitId == null) {
            // A new habit gets a colour no other habit has yet, so they're easy to tell apart.
            viewModelScope.launch {
                val used = repository.observeHabits().first().map { it.color }
                val pick = HabitColor.entries.firstOrNull { it !in used } ?: HabitColor.entries[used.size % HabitColor.entries.size]
                _form.update { if (it.name.isEmpty()) it.copy(color = pick) else it }
            }
        }
        if (habitId != null) {
            viewModelScope.launch {
                val habit = repository.observeHabit(habitId).first()
                _form.value = if (habit == null) {
                    HabitForm()
                } else {
                    HabitForm(
                        name = habit.name,
                        kind = habit.kind,
                        goal = if (habit.kind == HabitKind.CHECK) "" else habit.goal.toString(),
                        days = habit.days,
                        color = habit.color,
                    )
                }
            }
        }
    }

    fun setName(name: String) = _form.update { it.copy(name = name.replace("\n", "").take(MAX_HABIT_NAME)) }

    fun setKind(kind: HabitKind) = _form.update {
        val goal = when {
            kind == HabitKind.CHECK -> it.goal
            it.goal.isNotEmpty() && it.kind != HabitKind.CHECK -> it.goal
            kind == HabitKind.COUNT -> "8"
            else -> "30"
        }
        it.copy(kind = kind, goal = goal)
    }

    fun setGoal(goal: String) = _form.update { it.copy(goal = goal.filter(Char::isDigit).take(4)) }

    fun toggleDay(day: DayOfWeek) = _form.update { it.copy(days = if (day in it.days) it.days - day else it.days + day) }

    fun setColor(color: HabitColor) = _form.update { it.copy(color = color) }

    fun save(onSaved: (String) -> Unit) {
        val f = _form.value
        if (!f.canSave) return
        val draft = HabitDraft(f.name, f.kind, f.goalNumber ?: 1, f.days, f.color)
        viewModelScope.launch {
            val id = habitId?.also { repository.update(it, draft) } ?: repository.create(draft)
            onSaved(id)
        }
    }
}
