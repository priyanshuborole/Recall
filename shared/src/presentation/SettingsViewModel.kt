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
import com.zerotwodev.recall.domain.NotificationPermission
import com.zerotwodev.recall.domain.ReminderScheduler
import com.zerotwodev.recall.domain.AutoBackup
import com.zerotwodev.recall.domain.BackupStatus
import com.zerotwodev.recall.data.reminderMinuteOrNull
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
    private val reminderScheduler: ReminderScheduler,
    private val appLock: AppLock,
    private val memoryExport: MemoryExport,
    private val memoryImport: MemoryImport,
    private val autoBackup: AutoBackup,
) : ViewModel() {

    val backup: StateFlow<BackupStatus> = autoBackup.status

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    val settings: StateFlow<UserSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    /** What could stop the nightly question arriving: notifications turned off, or no exact timing. */
    data class ReminderHealth(val notificationsOff: Boolean = false, val mayBeLate: Boolean = false)

    private val _reminderHealth = MutableStateFlow(ReminderHealth())
    val reminderHealth: StateFlow<ReminderHealth> = _reminderHealth.asStateFlow()

    /** Called whenever the screen comes back, since both can change in the phone's settings. */
    fun refreshReminderHealth() {
        _reminderHealth.value = ReminderHealth(
            notificationsOff = !notificationPermission.isGranted(),
            mayBeLate = !reminderScheduler.isOnTime(),
        )
        // Moves the alarm onto exact timing once the phone allows it.
        repository.settings.value.reminderMinuteOrNull()?.let(reminderScheduler::schedule)
        autoBackup.refresh()
    }

    /** Turning it on asks for a folder, then saves the first backup straight away. */
    fun setBackupEnabled(enabled: Boolean) {
        if (!enabled) {
            autoBackup.turnOff()
            return
        }
        chooseBackupFolder()
    }

    fun chooseBackupFolder() {
        viewModelScope.launch {
            if (autoBackup.chooseFolder()) backUpNow()
        }
    }

    fun backUpNow() {
        if (autoBackup.status.value.running) return
        viewModelScope.launch {
            val ok = autoBackup.backUpNow()
            _messages.send(if (ok) "Backed up." else "The backup couldn’t be saved. Try choosing the folder again.")
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setReminderEnabled(enabled)
            if (enabled) notificationPermission.request()
            refreshReminderHealth()
        }
    }

    fun turnOnNotifications() {
        viewModelScope.launch {
            if (!notificationPermission.request()) notificationPermission.openSettings()
            refreshReminderHealth()
        }
    }

    fun allowOnTime() = reminderScheduler.openOnTimeSettings()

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
