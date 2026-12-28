package com.zerotwodev.recall.ui.logs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zerotwodev.recall.domain.DayLevel
import com.zerotwodev.recall.domain.Habit
import com.zerotwodev.recall.domain.HabitKind
import com.zerotwodev.recall.domain.HabitLog
import com.zerotwodev.recall.domain.amountText
import com.zerotwodev.recall.domain.daysText
import com.zerotwodev.recall.domain.levelFor
import com.zerotwodev.recall.domain.minutesText
import com.zerotwodev.recall.presentation.HabitDetailUiState
import com.zerotwodev.recall.presentation.HabitDetailViewModel
import com.zerotwodev.recall.ui.RecallIcons
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** One habit's month: a calendar of what was logged, the total, notes, and pause. */
@Composable
fun HabitDetailScreen(
    viewModel: HabitDetailViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenMemory: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sheet by viewModel.logEditor.draft.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }

    val habit = state.habit
    // Deleted from here, or gone after an import: there's nothing to show.
    LaunchedEffect(state.isLoading, habit) { if (!state.isLoading && habit == null) onBack() }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(RecallIcons.Back, contentDescription = "Back") }
        }
        if (habit == null) return@Column
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(habit.color.shade()))
                    Text(habit.name, style = MaterialTheme.typography.headlineMedium)
                }
                Text(
                    listOfNotNull(goalText(habit), daysText(habit.days), "Paused".takeIf { habit.paused }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            MonthHeader(state, viewModel::previousMonth, viewModel::nextMonth)
            Calendar(habit, state, viewModel::openDay)
            Legend(habit.color.shade())

            Text(summaryText(habit, state), style = MaterialTheme.typography.titleLarge)

            if (state.notes.isNotEmpty()) {
                Text("Notes", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                state.notes.forEach { log -> NoteCard(habit, log, onOpenMemory) }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f).height(48.dp)) { Text("Edit") }
                OutlinedButton(onClick = { viewModel.setPaused(!habit.paused) }, modifier = Modifier.weight(1f).height(48.dp)) {
                    Text(if (habit.paused) "Start again" else "Pause")
                }
            }
            Text(
                if (habit.paused) "Paused habits stay out of your day. Your logs are kept." else "Pausing keeps everything you logged. It just stops showing up each day.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Delete habit", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (confirmDelete && habit != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${habit.name}?") },
            text = { Text("Its logs go too. Memories you kept from its notes stay on your Timeline.") },
            // No onBack here: the screen closes itself once the habit is gone, and doing both could go back twice.
            confirmButton = { TextButton(onClick = { confirmDelete = false; viewModel.delete {} }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep it") } },
        )
    }

    sheet?.let { draft ->
        LogSheet(
            draft = draft,
            isToday = draft.day == state.today,
            onChange = viewModel.logEditor::edit,
            onDismiss = viewModel.logEditor::close,
            onSave = viewModel.logEditor::save,
        )
    }
}

private fun goalText(habit: Habit): String? = when (habit.kind) {
    HabitKind.CHECK -> null
    HabitKind.COUNT -> "${habit.goal} a day"
    HabitKind.MINUTES -> "${minutesText(habit.goal)} a day"
}

private fun summaryText(habit: Habit, state: HabitDetailUiState): String {
    val days = state.summary.daysLogged
    if (days == 0) return "Nothing logged this month yet"
    val dayWord = if (days == 1) "1 day" else "$days days"
    return when (habit.kind) {
        HabitKind.CHECK -> "Done on $dayWord"
        HabitKind.COUNT -> "Logged on $dayWord, ${habit.amountText(state.summary.total)}"
        HabitKind.MINUTES -> "Logged on $dayWord, ${minutesText(state.summary.total)}"
    }
}

@Composable
private fun MonthHeader(state: HabitDetailUiState, onPrevious: () -> Unit, onNext: () -> Unit) {
    val month = state.month ?: return
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${month.month.long()} ${month.year}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onPrevious) { Icon(RecallIcons.BackChevron, contentDescription = "Previous month") }
        IconButton(onClick = onNext, enabled = state.canGoForward) { Icon(RecallIcons.Forward, contentDescription = "Next month") }
    }
}

@Composable
private fun Calendar(habit: Habit, state: HabitDetailUiState, onDay: (LocalDate) -> Unit) {
    val first = state.month ?: return
    val today = state.today
    val amountBy = state.logs.associate { it.day to it.amount }
    val color = habit.color.shade()
    val lead = first.dayOfWeek.ordinal // Monday first
    val length = first.plus(1, DateTimeUnit.MONTH).let { next -> (0..31).count { first.plus(it, DateTimeUnit.DAY) < next } }
    val cells: List<LocalDate?> = List(lead) { null } + (0 until length).map { first.plus(it, DateTimeUnit.DAY) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DayOfWeek.entries.forEach {
                Text(it.short().take(1), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0 until 7).forEach { i ->
                    val date = week.getOrNull(i)
                    Box(Modifier.weight(1f).aspectRatio(1f)) {
                        if (date != null) {
                            val amount = amountBy[date] ?: 0
                            val level = habit.levelFor(amount)
                            val future = today != null && date > today
                            val bg = when (level) {
                                DayLevel.NONE -> MaterialTheme.colorScheme.surfaceVariant
                                DayLevel.SOME -> color.copy(alpha = 0.4f)
                                DayLevel.GOAL -> color
                            }
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (future) Color.Transparent else bg)
                                    .then(if (date == today) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(10.dp)) else Modifier)
                                    .clickable(enabled = !future) { onDay(date) }
                                    .semantics { contentDescription = "${date.dayText()}: " + if (amount > 0) habit.amountText(amount) else "nothing logged" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${date.day}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when {
                                        future -> MaterialTheme.colorScheme.outline
                                        level == DayLevel.GOAL -> MaterialTheme.colorScheme.onPrimary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendItem(MaterialTheme.colorScheme.surfaceVariant, "Nothing")
        LegendItem(color.copy(alpha = 0.4f), "Some")
        LegendItem(color, "Goal")
        Text("Tap a day to log it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NoteCard(habit: Habit, log: HabitLog, onOpenMemory: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${log.day.dayText()} · ${habit.amountText(log.amount)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(log.note.orEmpty(), style = MaterialTheme.typography.bodyMedium)
            log.memoryId?.let { id ->
                Text(
                    "In a memory",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onOpenMemory(id) }.padding(vertical = 4.dp),
                )
            }
        }
    }
}
