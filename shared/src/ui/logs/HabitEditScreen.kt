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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zerotwodev.recall.domain.HabitColor
import com.zerotwodev.recall.domain.HabitKind
import com.zerotwodev.recall.presentation.HabitEditViewModel
import com.zerotwodev.recall.ui.RecallIcons
import kotlinx.datetime.DayOfWeek

/** New habit, or editing one. */
@Composable
fun HabitEditScreen(
    viewModel: HabitEditViewModel,
    onClose: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(RecallIcons.Close, contentDescription = "Close") }
        }
        if (form.isLoading) return@Column
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(if (viewModel.isEditing) "Edit habit" else "New habit", style = MaterialTheme.typography.headlineMedium)

            OutlinedTextField(
                value = form.name,
                onValueChange = viewModel::setName,
                label = { Text("Name") },
                placeholder = { Text("Walk, water, read…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FieldLabel("How do you log it?")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(HabitKind.CHECK to "Done or not", HabitKind.COUNT to "Count", HabitKind.MINUTES to "Minutes").forEach { (kind, label) ->
                        ChoiceChip(label, form.kind == kind, Modifier.weight(1f)) { viewModel.setKind(kind) }
                    }
                }
                Text(
                    when (form.kind) {
                        HabitKind.CHECK -> "One tap to tick it off."
                        HabitKind.COUNT -> "Tap + each time, like glasses of water."
                        HabitKind.MINUTES -> "Add time as you go, like a walk or practice."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }

            if (form.kind != HabitKind.CHECK) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FieldLabel("Daily goal")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = form.goal,
                            onValueChange = viewModel::setGoal,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                            modifier = Modifier.width(110.dp),
                            shape = RoundedCornerShape(14.dp),
                            isError = form.goal.isNotEmpty() && form.goalNumber == null,
                        )
                        Text(form.kind.unit(), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FieldLabel("Which days")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayOfWeek.entries.forEach { day ->
                        val on = day in form.days
                        Surface(
                            onClick = { viewModel.toggleDay(day) },
                            modifier = Modifier.weight(1f).aspectRatio(1f).semantics {
                                contentDescription = day.name.lowercase().replaceFirstChar(Char::uppercase)
                                selected = on
                            },
                            shape = CircleShape,
                            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest,
                            contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            border = if (on) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Box(contentAlignment = Alignment.Center) { Text(day.short().take(1), style = MaterialTheme.typography.labelLarge) }
                        }
                    }
                }
                if (form.days.isEmpty()) Text("Pick at least one day.", style = MaterialTheme.typography.bodySmall, color = muted)
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FieldLabel("Colour")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    HabitColor.entries.forEach { color ->
                        val on = form.color == color
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable { viewModel.setColor(color) }
                                .then(if (on) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .padding(if (on) 5.dp else 0.dp)
                                .background(color.shade(), CircleShape)
                                .semantics {
                                    contentDescription = color.label()
                                    selected = on
                                    role = Role.RadioButton
                                },
                        )
                    }
                }
            }
        }
        Button(
            onClick = { viewModel.save(onSaved) },
            enabled = form.canSave,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).height(52.dp),
        ) {
            Text(if (viewModel.isEditing) "Save" else "Add habit")
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
