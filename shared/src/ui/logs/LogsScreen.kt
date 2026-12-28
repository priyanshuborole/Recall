package com.zerotwodev.recall.ui.logs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zerotwodev.recall.domain.HabitKind
import com.zerotwodev.recall.domain.amountText
import com.zerotwodev.recall.domain.daysText
import com.zerotwodev.recall.domain.progress
import com.zerotwodev.recall.presentation.HabitRow
import com.zerotwodev.recall.presentation.LogsUiState
import com.zerotwodev.recall.presentation.LogsViewModel
import com.zerotwodev.recall.presentation.MINUTES_STEP
import com.zerotwodev.recall.presentation.WeekDay
import com.zerotwodev.recall.ui.RecallIcons

/** The Logs tab: today's habits, the last seven days, and quick logging. */
@Composable
fun LogsScreen(
    viewModel: LogsViewModel,
    onOpenHabit: (String) -> Unit,
    onNewHabit: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sheet by viewModel.logEditor.draft.collectAsStateWithLifecycle()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Header(state) }
        if (!state.isLoading && !state.hasHabits) {
            item { EmptyLogs(onNewHabit) }
            return@LazyColumn
        }
        item { WeekStrip(state.week, state.selected, viewModel::selectDay) }
        if (state.due.isNotEmpty()) {
            item {
                val which = if (state.selected == state.today) "TODAY" else state.selected?.dayText()?.uppercase().orEmpty()
                SectionLabel("$which · ${state.loggedCount} of ${state.due.size} logged")
            }
        }
        items(state.due, key = { "due-" + it.habit.id }) { row ->
            HabitCard(row, onOpen = { viewModel.openSheet(row) }, onQuick = { viewModel.quickLog(row) }, onLess = { viewModel.decrease(row) }, onMonth = { onOpenHabit(row.habit.id) })
        }
        if (state.other.isNotEmpty()) {
            item { SectionLabel("NOT PLANNED FOR THIS DAY") }
            items(state.other, key = { "other-" + it.habit.id }) { row ->
                HabitCard(row, onOpen = { viewModel.openSheet(row) }, onQuick = { viewModel.quickLog(row) }, onLess = { viewModel.decrease(row) }, onMonth = { onOpenHabit(row.habit.id) }, quiet = true)
            }
        }
        if (state.paused.isNotEmpty()) {
            item { SectionLabel("PAUSED") }
            items(state.paused, key = { "paused-" + it.id }) { habit ->
                PausedRow(habit.name, habit.color.shade()) { onOpenHabit(habit.id) }
            }
        }
        item { NewHabitButton(onNewHabit) }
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

@Composable
private fun Header(state: LogsUiState) {
    Column(Modifier.padding(bottom = 6.dp)) {
        state.today?.let {
            Text(
                "${it.dayOfWeek.name.lowercase().replaceFirstChar(Char::uppercase)}, ${it.day} ${it.month.long()}".uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        Text("Logs", style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp, lineHeight = 34.sp))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.6.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
    )
}

@Composable
private fun WeekStrip(week: List<WeekDay>, selected: kotlinx.datetime.LocalDate?, onSelect: (kotlinx.datetime.LocalDate) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        week.forEach { day ->
            val isSelected = day.date == selected
            Surface(
                onClick = { onSelect(day.date) },
                modifier = Modifier.weight(1f).height(84.dp).semantics {
                    contentDescription = "${day.date.dayText()}, ${(day.fill * 100).toInt()} percent logged"
                },
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
            ) {
                Column(
                    Modifier.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(day.date.dayOfWeek.short().take(1), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(
                        Modifier.width(8.dp).height(30.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        if (day.fill > 0f) {
                            Box(Modifier.fillMaxWidth().fillMaxHeight(day.fill).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.primary))
                        }
                    }
                    Text(
                        "${day.date.day}",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium),
                    )
                }
            }
        }
    }
}

@Composable
private fun HabitCard(
    row: HabitRow,
    onOpen: () -> Unit,
    onQuick: () -> Unit,
    onLess: () -> Unit,
    onMonth: () -> Unit,
    quiet: Boolean = false,
) {
    val habit = row.habit
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val color = habit.color.shade()
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
                    Text(
                        habit.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 16.5.sp, lineHeight = 21.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (quiet) muted else MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(statusText(row) + " · " + daysText(habit.days), style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (habit.kind != HabitKind.CHECK) {
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        val p = habit.progress(row.amount)
                        if (p > 0f) Box(Modifier.fillMaxWidth(p).height(6.dp).clip(RoundedCornerShape(3.dp)).background(color))
                    }
                }
                Text(
                    "See the month",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onMonth).padding(vertical = 4.dp),
                )
            }
            when (habit.kind) {
                HabitKind.CHECK -> {
                    val done = row.amount > 0
                    RoundButton(
                        RecallIcons.Check,
                        if (done) "Mark ${habit.name} not done" else "Mark ${habit.name} done",
                        filled = if (done) color else null,
                        onClick = onQuick,
                    )
                }
                HabitKind.COUNT -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RoundButton(RecallIcons.Minus, "One less ${habit.name}", enabled = row.amount > 0, size = 40, onClick = onLess)
                    RoundButton(RecallIcons.Plus, "One more ${habit.name}", size = 40, onClick = onQuick)
                }
                HabitKind.MINUTES -> Surface(
                    onClick = onQuick,
                    modifier = Modifier.height(44.dp).semantics { contentDescription = "Add $MINUTES_STEP minutes to ${habit.name}" },
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text("+$MINUTES_STEP", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

private fun statusText(row: HabitRow): String {
    val habit = row.habit
    return when (habit.kind) {
        HabitKind.CHECK -> habit.amountText(row.amount)
        HabitKind.COUNT -> "${row.amount} of ${habit.goal}"
        HabitKind.MINUTES -> "${row.amount} of ${habit.goal} min"
    }
}

@Composable
private fun PausedRow(name: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color.copy(alpha = 0.5f)))
            Text(name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Icon(RecallIcons.Forward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun NewHabitButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(56.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(RecallIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("New habit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun EmptyLogs(onNewHabit: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Keep track of the small things", style = MaterialTheme.typography.titleLarge)
        Text(
            "A walk, a glass of water, a page before bed. Log what you did each day and look back on it. There are no streaks to keep.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NewHabitButton(onNewHabit)
    }
}
