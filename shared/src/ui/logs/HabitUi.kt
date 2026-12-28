package com.zerotwodev.recall.ui.logs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zerotwodev.recall.domain.HabitColor
import com.zerotwodev.recall.domain.HabitKind
import com.zerotwodev.recall.domain.amountText
import com.zerotwodev.recall.presentation.LogDraft
import com.zerotwodev.recall.ui.RecallIcons
import com.zerotwodev.recall.ui.theme.RecallTheme
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month

private val lightHabit = mapOf(
    HabitColor.CLAY to Color(0xFFC9773F),
    HabitColor.BLUE to Color(0xFF4F7FA6),
    HabitColor.MOSS to Color(0xFF6E8B4E),
    HabitColor.PLUM to Color(0xFF8A6BA8),
    HabitColor.ROSE to Color(0xFFB5655E),
    HabitColor.SAND to Color(0xFFA88B5A),
)

private val darkHabit = mapOf(
    HabitColor.CLAY to Color(0xFFE0A070),
    HabitColor.BLUE to Color(0xFF7FB0D8),
    HabitColor.MOSS to Color(0xFF9CC07A),
    HabitColor.PLUM to Color(0xFFB79AD6),
    HabitColor.ROSE to Color(0xFFE0918A),
    HabitColor.SAND to Color(0xFFD2B47E),
)

@Composable
@ReadOnlyComposable
fun HabitColor.shade(): Color = (if (RecallTheme.isDark) darkHabit else lightHabit).getValue(this)

fun HabitColor.label(): String = name.lowercase().replaceFirstChar(Char::uppercase)

fun DayOfWeek.short(): String = name.take(3).lowercase().replaceFirstChar(Char::uppercase)

fun Month.long(): String = name.lowercase().replaceFirstChar(Char::uppercase)

/** "Mon 28 Dec". */
fun LocalDate.dayText(): String = "${dayOfWeek.short()} $day ${month.long().take(3)}"

fun HabitKind.unit(): String = when (this) {
    HabitKind.CHECK -> ""
    HabitKind.COUNT -> "times"
    HabitKind.MINUTES -> "min"
}

/** The amount and note for one habit on one day. Used by the Logs tab and a habit's month. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogSheet(
    draft: LogDraft,
    isToday: Boolean,
    onChange: ((LogDraft) -> LogDraft) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val habit = draft.habit
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(habit.color.shade()))
                    Text(habit.name, style = MaterialTheme.typography.headlineMedium)
                }
                Text(if (isToday) "Today" else draft.day.dayText(), style = MaterialTheme.typography.bodyMedium, color = muted)
            }

            when (habit.kind) {
                HabitKind.CHECK -> Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ChoiceChip("Done", draft.amount > 0, Modifier.weight(1f)) { onChange { it.copy(amount = 1) } }
                    ChoiceChip("Not today", draft.amount == 0, Modifier.weight(1f)) { onChange { it.copy(amount = 0) } }
                }
                HabitKind.COUNT, HabitKind.MINUTES -> {
                    val step = if (habit.kind == HabitKind.MINUTES) 5 else 1
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RoundButton(RecallIcons.Minus, "Less", enabled = draft.amount > 0) {
                            onChange { it.copy(amount = (it.amount - step).coerceAtLeast(0)) }
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "${draft.amount}",
                                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 40.sp, lineHeight = 46.sp),
                            )
                            Text("of ${habit.goal} ${habit.kind.unit()}", style = MaterialTheme.typography.bodyMedium, color = muted)
                        }
                        RoundButton(RecallIcons.Plus, "More", enabled = draft.amount < 1_000) {
                            onChange { it.copy(amount = (it.amount + step).coerceAtMost(1_000)) }
                        }
                    }
                    val quick = if (habit.kind == HabitKind.MINUTES) listOf(10, 20, 30, 45) else listOf(1, 2, 4, habit.goal).distinct().sorted()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        quick.forEach { n ->
                            ChoiceChip(habit.amountText(n), draft.amount == n, Modifier.weight(1f)) { onChange { it.copy(amount = n) } }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = draft.note,
                onValueChange = { text -> onChange { it.copy(note = text.take(2_000)) } },
                placeholder = { Text("How did it go? (optional)") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .toggleable(
                        value = draft.keepAsMemory,
                        enabled = draft.note.isNotBlank(),
                        role = Role.Checkbox,
                        onValueChange = { on -> onChange { it.copy(keepAsMemory = on) } },
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = draft.keepAsMemory && draft.note.isNotBlank(), onCheckedChange = null, enabled = draft.note.isNotBlank(), modifier = Modifier.padding(end = 10.dp))
                Column {
                    Text("Also keep the note as a memory", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        when {
                            draft.note.isBlank() -> "Write a note first"
                            draft.hasMemory -> "Saving updates it on your Timeline"
                            else -> "It shows up on your Timeline"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(52.dp)) { Text("Cancel") }
                Button(onClick = onSave, modifier = Modifier.weight(1f).height(52.dp)) { Text("Save") }
            }
        }
    }
}

@Composable
fun ChoiceChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
fun RoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean = true,
    filled: Color? = null,
    size: Int = 48,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(size.dp),
        shape = CircleShape,
        color = filled ?: MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (filled != null) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = description,
                modifier = Modifier.size(20.dp),
                tint = if (enabled) androidx.compose.material3.LocalContentColor.current else MaterialTheme.colorScheme.outline,
            )
        }
    }
}

@Composable
fun SpacerW(width: Int) = Spacer(Modifier.width(width.dp))
