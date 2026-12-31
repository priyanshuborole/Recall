package com.zerotwodev.recall.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zerotwodev.recall.AppContainer
import com.zerotwodev.recall.presentation.BigMomentViewModel
import com.zerotwodev.recall.presentation.CaptureReviewViewModel
import com.zerotwodev.recall.presentation.HabitDetailViewModel
import com.zerotwodev.recall.presentation.HabitEditViewModel
import com.zerotwodev.recall.presentation.HomeViewModel
import com.zerotwodev.recall.presentation.LogsViewModel
import com.zerotwodev.recall.presentation.MemoryDetailViewModel
import com.zerotwodev.recall.presentation.SettingsViewModel
import com.zerotwodev.recall.presentation.TimelineViewModel
import com.zerotwodev.recall.presentation.VoiceCaptureViewModel
import com.zerotwodev.recall.ui.bigmoment.BigMomentScreen
import com.zerotwodev.recall.ui.capture.CaptureReviewScreen
import com.zerotwodev.recall.ui.detail.MemoryDetailScreen
import com.zerotwodev.recall.ui.home.HomeScreen
import com.zerotwodev.recall.ui.logs.HabitDetailScreen
import com.zerotwodev.recall.ui.logs.HabitEditScreen
import com.zerotwodev.recall.ui.logs.LogsScreen
import com.zerotwodev.recall.ui.lock.LockScreen
import com.zerotwodev.recall.ui.lock.rememberAppLockState
import com.zerotwodev.recall.ui.onboarding.OnboardingScreen
import com.zerotwodev.recall.ui.settings.AppearanceScreen
import com.zerotwodev.recall.ui.settings.SettingsScreen
import com.zerotwodev.recall.ui.theme.RecallTheme
import com.zerotwodev.recall.ui.theme.isDark
import com.zerotwodev.recall.ui.timeline.TimelineScreen
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen
    data object Timeline : Screen
    data object Logs : Screen
    data class HabitDetail(val habitId: String) : Screen
    /**
     * A new habit when [habitId] is null. [visit] gives each opening a fresh form, since view models are
     * keyed and outlive the screen.
     */
    data class HabitEdit(val habitId: String?, val visit: String = kotlin.uuid.Uuid.random().toString()) : Screen
    data object Settings : Screen
    data object Appearance : Screen
    data class Detail(val memoryId: String) : Screen
    data class CaptureReview(val memoryId: String) : Screen
    data class EditMemory(val memoryId: String) : Screen
    data object BigMoment : Screen
}

/**
 * A small back stack that works the same on every platform.
 * Home is always the root; tabs sit on top of it so Back returns to Home.
 */
class Navigator {
    var stack: List<Screen> by mutableStateOf(listOf(Screen.Home))
        private set

    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun open(screen: Screen) {
        stack = stack + screen
    }

    fun switchTab(tab: Screen) {
        stack = if (tab == Screen.Home) listOf(Screen.Home) else listOf(Screen.Home, tab)
    }

    /** Returns false when already at Home, so the platform can close the app. */
    fun back(): Boolean {
        if (!canGoBack) return false
        stack = stack.dropLast(1)
        return true
    }
}

private data class Tab(val screen: Screen, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Screen.Home, "Home", RecallIcons.Home),
    Tab(Screen.Timeline, "Timeline", RecallIcons.Timeline),
    Tab(Screen.Logs, "Logs", RecallIcons.Logs),
    Tab(Screen.Settings, "Settings", RecallIcons.Settings),
)

/** The whole app. Each platform calls this with its own [AppContainer]. */
@Composable
fun App(
    container: AppContainer,
    navigator: Navigator = remember { Navigator() },
) {
    // The saved theme and mode drive the whole app; changing them on Appearance recolours it instantly.
    val settings by container.settingsRepository.settings.collectAsState()

    val appLockState = rememberAppLockState(settings.appLockEnabled, settings.lockAfter, container.clock, container.appLock)

    RecallTheme(theme = settings.theme, darkTheme = settings.themeMode.isDark()) {
        if (!settings.onboardingDone) {
            val scope = rememberCoroutineScope()
            OnboardingScreen(
                initialReminderMinute = settings.reminderMinuteOfDay,
                onFinish = { minute ->
                    scope.launch {
                        if (minute != null) {
                            container.settingsRepository.setReminderMinuteOfDay(minute)
                            // Asked here, right after choosing a time, so the prompt makes sense.
                            container.notificationPermission.request()
                        }
                        container.settingsRepository.setOnboardingDone()
                    }
                },
            )
            return@RecallTheme
        }
        // If the phone's screen lock was removed later, there is nothing to unlock with, so don't lock.
        if (settings.appLockEnabled && appLockState.locked && container.appLock.canLock()) {
            LockScreen(unlock = { if (container.appLock.unlock()) appLockState.locked = false })
            return@RecallTheme
        }
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        val current = navigator.current
        val isTab = current == Screen.Home || current == Screen.Timeline || current == Screen.Logs || current == Screen.Settings
        val showMessage: (String) -> Unit = { message ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(message)
            }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (isTab) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = current == tab.screen,
                                onClick = { navigator.switchTab(tab.screen) },
                                icon = { Icon(tab.icon, contentDescription = null) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            // The memory screen draws its photo behind the status bar, so it gets no top padding here.
            val direction = LocalLayoutDirection.current
            val applied = if (current is Screen.Detail) {
                PaddingValues(
                    start = padding.calculateStartPadding(direction),
                    end = padding.calculateEndPadding(direction),
                    bottom = padding.calculateBottomPadding(),
                )
            } else {
                padding
            }
            // Consuming the bar insets here lets screens add imePadding without counting the nav bar twice.
            Box(Modifier.fillMaxSize().padding(applied).consumeWindowInsets(applied)) {
                when (current) {
                    Screen.Home -> HomeScreen(
                        viewModel = viewModel { HomeViewModel(container.memoryRepository, container.photoPicker, container.clock) },
                        voiceViewModel = viewModel {
                            VoiceCaptureViewModel(container.speechTranscriber, container.micPermission, container.memoryRepository)
                        },
                        onOpenMemory = { navigator.open(Screen.Detail(it)) },
                        imageStore = container.imageStore,
                        onSeeAll = { navigator.switchTab(Screen.Timeline) },
                        onReview = { navigator.open(Screen.CaptureReview(it)) },
                        onBigMoment = { navigator.open(Screen.BigMoment) },
                        onMessage = showMessage,
                    )
                    Screen.BigMoment -> BigMomentScreen(
                        viewModel = viewModel { BigMomentViewModel(container.memoryRepository) },
                        onClose = { navigator.back() },
                        onSaved = { id ->
                            navigator.back()
                            navigator.open(Screen.CaptureReview(id))
                        },
                    )
                    is Screen.EditMemory -> CaptureReviewScreen(
                        viewModel = viewModel(key = "edit-${current.memoryId}") {
                            CaptureReviewViewModel(current.memoryId, container.memoryRepository, container.photoPicker)
                        },
                        imageStore = container.imageStore,
                        onClose = { navigator.back() },
                        onMessage = showMessage,
                        editing = true,
                    )
                    is Screen.CaptureReview -> CaptureReviewScreen(
                        viewModel = viewModel(key = "review-${current.memoryId}") {
                            CaptureReviewViewModel(current.memoryId, container.memoryRepository, container.photoPicker)
                        },
                        imageStore = container.imageStore,
                        onClose = { navigator.back() },
                        onMessage = showMessage,
                    )
                    Screen.Timeline -> TimelineScreen(
                        viewModel = viewModel { TimelineViewModel(container.memoryRepository) },
                        imageStore = container.imageStore,
                        onOpenMemory = { navigator.open(Screen.Detail(it)) },
                        onGoHome = { navigator.switchTab(Screen.Home) },
                    )
                    Screen.Logs -> LogsScreen(
                        viewModel = viewModel { LogsViewModel(container.habitRepository, container.clock) },
                        onOpenHabit = { navigator.open(Screen.HabitDetail(it)) },
                        onNewHabit = { navigator.open(Screen.HabitEdit(null)) },
                    )
                    is Screen.HabitDetail -> HabitDetailScreen(
                        viewModel = viewModel(key = "habit-${current.habitId}") {
                            HabitDetailViewModel(current.habitId, container.habitRepository, container.clock)
                        },
                        onBack = { navigator.back() },
                        onEdit = { navigator.open(Screen.HabitEdit(current.habitId)) },
                        onOpenMemory = { navigator.open(Screen.Detail(it)) },
                    )
                    is Screen.HabitEdit -> HabitEditScreen(
                        viewModel = viewModel(key = "habit-edit-${current.visit}") {
                            HabitEditViewModel(current.habitId, container.habitRepository)
                        },
                        onClose = { navigator.back() },
                        onSaved = { navigator.back() },
                    )
                    Screen.Settings -> SettingsScreen(
                        viewModel = viewModel { SettingsViewModel(container.settingsRepository, container.notificationPermission, container.reminderScheduler, container.appLock, container.memoryExport, container.memoryImport, container.autoBackup) },
                        onOpenAppearance = { navigator.open(Screen.Appearance) },
                        onMessage = showMessage,
                    )
                    Screen.Appearance -> AppearanceScreen(
                        // Same ViewModel instance as Settings (same type, no key).
                        viewModel = viewModel { SettingsViewModel(container.settingsRepository, container.notificationPermission, container.reminderScheduler, container.appLock, container.memoryExport, container.memoryImport, container.autoBackup) },
                        onBack = { navigator.back() },
                    )
                    is Screen.Detail -> MemoryDetailScreen(
                        viewModel = viewModel(key = "detail-${current.memoryId}") {
                            MemoryDetailViewModel(current.memoryId, container.memoryRepository)
                        },
                        imageStore = container.imageStore,
                        onEdit = { navigator.open(Screen.EditMemory(current.memoryId)) },
                        onBack = { navigator.back() },
                    )
                }
            }
        }
    }
}
