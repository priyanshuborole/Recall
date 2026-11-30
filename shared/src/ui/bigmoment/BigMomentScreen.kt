package com.zerotwodev.recall.ui.bigmoment

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zerotwodev.recall.domain.Mood
import com.zerotwodev.recall.presentation.BigMomentAnswers
import com.zerotwodev.recall.presentation.BigMomentViewModel
import com.zerotwodev.recall.ui.RecallIcons
import com.zerotwodev.recall.ui.components.MoodChip

private data class Question(val title: String, val hint: String, val required: Boolean = false)

private val questions = listOf(
    Question("What happened?", "Tell it the way you’d tell a friend.", required = true),
    Question("Who was there?", "Names, separated by commas."),
    Question("Where were you?", "A place, a city, a room."),
    Question("How did it feel?", "Pick the closest one."),
    Question("What do you want to remember most?", "A detail, a sound, something someone said."),
    Question("Anything for future you?", "A note to read in a few years."),
)
private const val MOOD_STEP = 3

/** One question at a time. Only the first needs an answer; the rest can be skipped. */
@Composable
fun BigMomentScreen(viewModel: BigMomentViewModel, onClose: () -> Unit, onSaved: (String) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var answers by remember { mutableStateOf(BigMomentAnswers()) }
    val question = questions[step]
    val last = step == questions.lastIndex
    val canGoOn = !question.required || answers.whatHappened.isNotBlank()

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 20.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (step == 0) onClose() else step-- }) {
                Icon(if (step == 0) RecallIcons.Close else RecallIcons.Back, contentDescription = if (step == 0) "Close" else "Previous question")
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                questions.indices.forEach { i ->
                    Box(
                        Modifier.width(18.dp).height(4.dp).clip(CircleShape)
                            .background(if (i <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    )
                }
            }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(
                "Big moment · ${step + 1} of ${questions.size}",
                modifier = Modifier.padding(top = 20.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(question.title, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp, lineHeight = 34.sp))
            Text(
                question.hint,
                modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (step == MOOD_STEP) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Mood.entries.forEach { mood ->
                        MoodChip(mood, selected = answers.mood == mood, onClick = {
                            answers = answers.copy(mood = if (answers.mood == mood) null else mood)
                        })
                    }
                }
            } else {
                AnswerField(
                    key = step,
                    value = when (step) {
                        0 -> answers.whatHappened
                        1 -> answers.people
                        2 -> answers.place
                        4 -> answers.rememberMost
                        else -> answers.futureYou
                    },
                    singleLine = step == 1 || step == 2,
                    description = question.title,
                ) { text ->
                    answers = when (step) {
                        0 -> answers.copy(whatHappened = text)
                        1 -> answers.copy(people = text)
                        2 -> answers.copy(place = text)
                        4 -> answers.copy(rememberMost = text)
                        else -> answers.copy(futureYou = text)
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!question.required && !last) TextButton(onClick = { step++ }) { Text("Skip") }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { if (last) viewModel.save(answers, onSaved) else step++ },
                enabled = canGoOn,
                shape = CircleShape,
                modifier = Modifier.height(52.dp),
            ) { Text(if (last) "Save memory" else "Next", fontSize = 16.sp, modifier = Modifier.padding(horizontal = 12.dp)) }
        }
    }
}

@Composable
private fun AnswerField(key: Int, value: String, singleLine: Boolean, description: String, onChange: (String) -> Unit) {
    val focus = remember(key) { FocusRequester() }
    LaunchedEffect(key) { focus.requestFocus() }
    // The whole bordered box is the text field, so a tap anywhere in it brings the keyboard back.
    BasicTextField(
        value = value,
        onValueChange = { onChange(if (singleLine) it.replace("\n", "") else it) },
        singleLine = singleLine,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (singleLine) 52.dp else 140.dp)
            .focusRequester(focus)
            .semantics { contentDescription = description },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground, fontSize = 17.sp),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (singleLine) 52.dp else 140.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                    .padding(14.dp),
            ) { inner() }
        },
    )
}
