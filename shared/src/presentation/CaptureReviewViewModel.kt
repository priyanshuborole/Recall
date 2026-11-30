package com.zerotwodev.recall.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zerotwodev.recall.data.titleFrom
import com.zerotwodev.recall.domain.MAX_SUGGEST_CHARS
import com.zerotwodev.recall.domain.MemoryDetails
import com.zerotwodev.recall.domain.MemorySuggestions
import com.zerotwodev.recall.domain.MemoryType
import com.zerotwodev.recall.domain.ModelStatus
import com.zerotwodev.recall.domain.OnDeviceModel
import com.zerotwodev.recall.domain.SettingsRepository
import com.zerotwodev.recall.domain.SuggestionPrompt
import com.zerotwodev.recall.domain.MemoryRepository
import com.zerotwodev.recall.domain.Mood
import com.zerotwodev.recall.domain.Person
import com.zerotwodev.recall.domain.PhotoPickResult
import com.zerotwodev.recall.domain.PhotoPicker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val TITLE_SAVE_DELAY_MS = 500L
private const val GENERATE_TIMEOUT_MS = 30_000L

data class CaptureReviewUiState(
    val isLoading: Boolean = true,
    val details: MemoryDetails? = null,
    val allPeople: List<Person> = emptyList(),
)

/** What the suggestions card shows. */
sealed interface SuggestionsUi {
    data object Hidden : SuggestionsUi
    data object Working : SuggestionsUi
    /** The phone is still fetching its model. */
    data object Preparing : SuggestionsUi
    data class Ready(val suggestions: MemorySuggestions) : SuggestionsUi
}

/** The memory is already saved. Every change here is saved as it happens. */
class CaptureReviewViewModel(
    private val memoryId: String,
    private val repository: MemoryRepository,
    private val photoPicker: PhotoPicker,
    private val settings: SettingsRepository? = null,
    private val model: OnDeviceModel? = null,
) : ViewModel() {

    private val _suggestions = MutableStateFlow<SuggestionsUi>(SuggestionsUi.Hidden)
    val suggestions: StateFlow<SuggestionsUi> = _suggestions.asStateFlow()

    /** Goes up when a suggested title is used, so the title field shows it. */
    private val _titleRevision = MutableStateFlow(0)
    val titleRevision: StateFlow<Int> = _titleRevision.asStateFlow()

    private var suggestStarted = false

    val uiState: StateFlow<CaptureReviewUiState> = combine(
        repository.observeDetails(memoryId),
        repository.observePeople(),
    ) { details, people ->
        CaptureReviewUiState(isLoading = false, details = details, allPeople = people)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CaptureReviewUiState())

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private var pendingTitle: String? = null
    private var pendingBody: String? = null
    private var typingJob: Job? = null
    private var photoJob: Job? = null

    fun onTitleChange(title: String) {
        pendingTitle = title
        saveAfterPause()
    }

    fun onBodyChange(body: String) {
        pendingBody = body
        saveAfterPause()
    }

    private fun saveAfterPause() {
        typingJob?.cancel()
        typingJob = viewModelScope.launch {
            delay(TITLE_SAVE_DELAY_MS)
            flushTyping()
        }
    }

    /** Saves typing still waiting on the pause, for when the screen closes. */
    fun saveNow() {
        typingJob?.cancel()
        viewModelScope.launch { flushTyping() }
    }

    private suspend fun flushTyping() {
        val title = pendingTitle
        val body = pendingBody
        pendingTitle = null
        pendingBody = null
        withContext(NonCancellable) {
            title?.let { repository.setTitle(memoryId, it) }
            body?.let { repository.setBody(memoryId, it) }
        }
    }

    /** Asks the phone's model for a tidier note, a mood and a title. Runs once, and only when it can help. */
    fun suggest() {
        val model = model ?: return
        if (suggestStarted || settings?.settings?.value?.suggestionsEnabled != true) return
        suggestStarted = true
        viewModelScope.launch {
            val memory = repository.observeDetails(memoryId).first()?.memory ?: return@launch
            val fromVoice = memory.type == MemoryType.VOICE
            val text = (if (fromVoice) memory.transcript else memory.body)?.trim().orEmpty()
            if (text.split(Regex("\\s+")).size < 4 || text.length > MAX_SUGGEST_CHARS) return@launch
            val wantTitle = memory.title == titleFrom(memory.body)
            val wantMood = memory.mood == null
            if (!fromVoice && !wantTitle && !wantMood) return@launch
            val status = model.status()
            if (status == ModelStatus.UNAVAILABLE) return@launch
            if (status != ModelStatus.READY) {
                model.prepareInBackground()
                _suggestions.value = SuggestionsUi.Preparing
                return@launch
            }
            _suggestions.value = SuggestionsUi.Working
            // A small on-device model answers in seconds; never leave the card spinning.
            val reply = withTimeoutOrNull(GENERATE_TIMEOUT_MS) { model.generate(SuggestionPrompt.build(text, fromVoice)) }
            val parsed = reply?.let { SuggestionPrompt.parse(it, text) } ?: MemorySuggestions()
            val useful = MemorySuggestions(
                tidiedText = parsed.tidiedText.takeIf { fromVoice },
                mood = parsed.mood.takeIf { wantMood },
                title = parsed.title.takeIf { wantTitle && it != memory.title },
            )
            _suggestions.value = if (useful.isEmpty) SuggestionsUi.Hidden else SuggestionsUi.Ready(useful)
        }
    }

    fun useTidiedText() = takeSuggestion { s ->
        s.tidiedText?.let { repository.setVoiceText(memoryId, it) }
        s.copy(tidiedText = null)
    }

    fun useSuggestedMood() = takeSuggestion { s ->
        s.mood?.let { repository.setMood(memoryId, it) }
        s.copy(mood = null)
    }

    fun useSuggestedTitle() = takeSuggestion { s ->
        s.title?.let {
            pendingTitle = null
            repository.setTitle(memoryId, it)
            _titleRevision.update { r -> r + 1 }
        }
        s.copy(title = null)
    }

    fun dismissSuggestions() {
        _suggestions.value = SuggestionsUi.Hidden
    }

    private fun takeSuggestion(apply: suspend (MemorySuggestions) -> MemorySuggestions) {
        val current = (_suggestions.value as? SuggestionsUi.Ready)?.suggestions ?: return
        viewModelScope.launch {
            val rest = apply(current)
            _suggestions.value = if (rest.isEmpty) SuggestionsUi.Hidden else SuggestionsUi.Ready(rest)
        }
    }

    fun setMood(mood: Mood?) {
        viewModelScope.launch { repository.setMood(memoryId, mood) }
    }

    fun addPerson(name: String) {
        viewModelScope.launch { repository.addPerson(memoryId, name) }
    }

    fun removePerson(personId: String) {
        viewModelScope.launch { repository.removePerson(memoryId, personId) }
    }

    fun setPlace(name: String?) {
        viewModelScope.launch { repository.setPlace(memoryId, name) }
    }

    fun addPhotos() {
        if (photoJob?.isActive == true) return
        photoJob = viewModelScope.launch {
            when (val result = photoPicker.pick()) {
                PhotoPickResult.Cancelled -> Unit
                PhotoPickResult.Failed -> _messages.send("Those photos couldn't be added. Please try again.")
                is PhotoPickResult.Saved -> withContext(NonCancellable) {
                    try {
                        repository.addPhotos(memoryId, result.fileNames)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        result.fileNames.forEach { photoPicker.delete(it) }
                        _messages.trySend("Those photos couldn't be added. Please try again.")
                    }
                }
            }
        }
    }
}
