package com.zerotwodev.recall.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zerotwodev.recall.domain.MemoryDraft
import com.zerotwodev.recall.domain.MemoryRepository
import com.zerotwodev.recall.domain.MemoryType
import com.zerotwodev.recall.domain.Mood
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The answers from Big Moment mode. Only [whatHappened] is required. */
data class BigMomentAnswers(
    val whatHappened: String = "",
    val people: String = "",
    val place: String = "",
    val mood: Mood? = null,
    val rememberMost: String = "",
    val futureYou: String = "",
)

/** The memory text: what happened, then the two reflective answers under their own headings. */
fun BigMomentAnswers.body(): String = buildList {
    add(whatHappened.trim())
    rememberMost.trim().takeIf { it.isNotEmpty() }?.let { add("What I want to remember most\n$it") }
    futureYou.trim().takeIf { it.isNotEmpty() }?.let { add("For future me\n$it") }
}.joinToString("\n\n")

/** Names typed as "Amma, Papa and Rahul" become three people. */
fun BigMomentAnswers.peopleNames(): List<String> =
    people.split(",", " and ", "&", "\n").map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

class BigMomentViewModel(private val repository: MemoryRepository) : ViewModel() {
    private var saving = false

    fun save(answers: BigMomentAnswers, onSaved: (String) -> Unit) {
        if (saving || answers.whatHappened.isBlank()) return
        saving = true
        viewModelScope.launch {
            val id = withContext(NonCancellable) {
                val id = repository.create(MemoryDraft(body = answers.body(), type = MemoryType.TEXT, mood = answers.mood))
                answers.peopleNames().forEach { repository.addPerson(id, it) }
                answers.place.trim().takeIf { it.isNotEmpty() }?.let { repository.setPlace(id, it) }
                id
            }
            saving = false
            onSaved(id)
        }
    }
}
