package com.zerotwodev.recall

import com.zerotwodev.recall.domain.MemoryRepository
import com.zerotwodev.recall.domain.AppLock
import com.zerotwodev.recall.domain.MemoryExport
import com.zerotwodev.recall.domain.HabitRepository
import com.zerotwodev.recall.domain.MemoryImport
import com.zerotwodev.recall.domain.AutoBackup
import com.zerotwodev.recall.domain.MicPermission
import com.zerotwodev.recall.domain.NotificationPermission
import com.zerotwodev.recall.domain.ReminderScheduler
import com.zerotwodev.recall.domain.PhotoPicker
import com.zerotwodev.recall.domain.SettingsRepository
import com.zerotwodev.recall.domain.SpeechTranscriber
import com.zerotwodev.recall.ui.ImageStore
import kotlin.time.Clock

/**
 * Everything the screens need, created once per app launch by each platform's
 * `createAppContainer(...)` (see src@android and src@ios).
 * Plain constructor injection keeps it working on every target without a DI framework.
 */
class AppContainer(
    val memoryRepository: MemoryRepository,
    val habitRepository: HabitRepository,
    val settingsRepository: SettingsRepository,
    val speechTranscriber: SpeechTranscriber,
    val micPermission: MicPermission,
    val photoPicker: PhotoPicker,
    val imageStore: ImageStore,
    val reminderScheduler: ReminderScheduler,
    val notificationPermission: NotificationPermission,
    val appLock: AppLock,
    val memoryExport: MemoryExport,
    val memoryImport: MemoryImport,
    val autoBackup: AutoBackup,
    val clock: Clock = Clock.System,
)
