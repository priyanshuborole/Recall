package com.zerotwodev.recall.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zerotwodev.recall.domain.Memory
import com.zerotwodev.recall.domain.MemoryDetails
import com.zerotwodev.recall.domain.MemoryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface MemoryDetailUiState {
    data object Loading : MemoryDetailUiState
    data object NotFound : MemoryDetailUiState
    data class Loaded(val details: MemoryDetails) : MemoryDetailUiState {
        val memory: Memory get() = details.memory
    }
}

class MemoryDetailViewModel(
    private val memoryId: String,
    private val repository: MemoryRepository,
) : ViewModel() {

    val uiState: StateFlow<MemoryDetailUiState> = repository.observeDetails(memoryId)
        .map { details -> details?.let { MemoryDetailUiState.Loaded(it) } ?: MemoryDetailUiState.NotFound }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MemoryDetailUiState.Loading)

    fun setHidden(hidden: Boolean) {
        viewModelScope.launch { repository.setHidden(memoryId, hidden) }
    }

    private var lessonJob: Job? = null

    /** Saved after a short pause in typing, and straight away by [saveLessonNow]. */
    fun onLessonChange(text: String) {
        lessonJob?.cancel()
        lessonJob = viewModelScope.launch {
            delay(500)
            repository.setLesson(memoryId, text)
        }
        pendingLesson = text
    }

    private var pendingLesson: String? = null

    fun saveLessonNow() {
        val text = pendingLesson ?: return
        pendingLesson = null
        lessonJob?.cancel()
        viewModelScope.launch { withContext(NonCancellable) { repository.setLesson(memoryId, text) } }
    }

    fun addReflection(text: String) {
        viewModelScope.launch { repository.addReflection(memoryId, text) }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.delete(memoryId)
            onDeleted()
        }
    }
}
