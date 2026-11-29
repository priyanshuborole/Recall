package com.zerotwodev.recall.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zerotwodev.recall.domain.AppTheme
import com.zerotwodev.recall.domain.AppLock
import com.zerotwodev.recall.domain.ExportOutcome
import com.zerotwodev.recall.domain.MemoryExport
import com.zerotwodev.recall.domain.NotificationPermission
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
) : ViewModel() {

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
}
