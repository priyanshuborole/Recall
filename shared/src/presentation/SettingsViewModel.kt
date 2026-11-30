package com.zerotwodev.recall.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zerotwodev.recall.domain.AppTheme
import com.zerotwodev.recall.domain.AppLock
import com.zerotwodev.recall.domain.ExportOutcome
import com.zerotwodev.recall.domain.ImportOutcome
import com.zerotwodev.recall.domain.LockAfter
import com.zerotwodev.recall.domain.MemoryExport
import com.zerotwodev.recall.domain.MemoryImport
import com.zerotwodev.recall.domain.ModelDownload
import com.zerotwodev.recall.domain.ModelStatus
import com.zerotwodev.recall.domain.NotificationPermission
import com.zerotwodev.recall.domain.OnDeviceModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import com.zerotwodev.recall.domain.SettingsRepository
import com.zerotwodev.recall.domain.ThemeMode
import com.zerotwodev.recall.domain.UserSettings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val notificationPermission: NotificationPermission,
    private val appLock: AppLock,
    private val memoryExport: MemoryExport,
    private val memoryImport: MemoryImport,
    private val model: OnDeviceModel? = null,
) : ViewModel() {

    private val _modelStatus = MutableStateFlow<ModelStatus?>(null)
    /** Null while checking. */
    val modelStatus: StateFlow<ModelStatus?> = _modelStatus.asStateFlow()

    init {
        viewModelScope.launch {
            val status = model?.status() ?: ModelStatus.UNAVAILABLE
            _modelStatus.value = status
            // Turned on earlier but the download didn't finish (app closed or updated): carry on.
            if (status != ModelStatus.READY && status != ModelStatus.UNAVAILABLE && repository.settings.value.suggestionsEnabled) {
                model?.startDownload()
            }
        }
        model?.download?.let { downloads ->
            viewModelScope.launch {
                downloads.collect { step ->
                    when (step) {
                        ModelDownload.Done -> _modelStatus.value = model.status()
                        ModelDownload.Failed -> if (repository.settings.value.suggestionsEnabled) {
                            repository.setSuggestionsEnabled(false)
                            _messages.send("The AI model didn't finish downloading. Check your connection and try again.")
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    /** The one-time model download, for the progress bar. */
    val modelDownload: StateFlow<ModelDownload> = model?.download ?: MutableStateFlow(ModelDownload.Idle)

    /** Turning it on fetches the phone's model first if it isn't there yet. */
    fun setSuggestionsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSuggestionsEnabled(enabled)
            if (enabled && _modelStatus.value != ModelStatus.READY) model?.startDownload()
        }
    }

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    val settings: StateFlow<UserSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setReminderEnabled(enabled)
            if (enabled) notificationPermission.request()
        }
    }

    fun setReminderTime(minuteOfDay: Int) {
        viewModelScope.launch { repository.setReminderMinuteOfDay(minuteOfDay) }
    }

    /** Both turning it on and off ask for the fingerprint or PIN, so someone else can't change it. */
    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (!appLock.canLock()) {
                _messages.send("Set a screen lock on your phone first. Recall uses it to lock your memories.")
                return@launch
            }
            if (appLock.unlock()) repository.setAppLockEnabled(enabled)
        }
    }

    fun setLockAfter(lockAfter: LockAfter) {
        viewModelScope.launch { repository.setLockAfter(lockAfter) }
    }

    fun setTheme(theme: AppTheme) {
        viewModelScope.launch { repository.setTheme(theme) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    private var exporting = false

    fun exportMemories() {
        if (exporting) return
        exporting = true
        viewModelScope.launch {
            val message = when (val outcome = memoryExport.export()) {
                is ExportOutcome.Saved -> buildString {
                    append(if (outcome.memoryCount == 1) "Exported 1 memory." else "Exported ${outcome.memoryCount} memories.")
                    if (outcome.missingFiles > 0) append(" ${outcome.missingFiles} missing file(s) were left out.")
                }
                ExportOutcome.Cancelled -> null
                ExportOutcome.Failed -> "The export couldn't be saved. Please try again."
            }
            message?.let { _messages.send(it) }
            exporting = false
        }
    }

    private var importing = false

    fun importMemories() {
        if (importing) return
        importing = true
        viewModelScope.launch {
            val message = when (val outcome = memoryImport.import()) {
                is ImportOutcome.Restored -> buildString {
                    append(if (outcome.restored == 1) "Restored 1 memory." else "Restored ${outcome.restored} memories.")
                    if (outcome.alreadyHere > 0) append(" ${outcome.alreadyHere} were already here.")
                    if (outcome.missingFiles > 0) append(" ${outcome.missingFiles} photo(s) were missing from the zip.")
                }
                ImportOutcome.NewerVersion -> "This export is from a newer version of Recall. Update the app, then try again."
                ImportOutcome.NotAnExport -> "That file isn't a Recall export."
                ImportOutcome.Cancelled -> null
                ImportOutcome.Failed -> "The import couldn't be finished. Nothing was changed."
            }
            message?.let { _messages.send(it) }
            importing = false
        }
    }
}
