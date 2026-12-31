package com.zerotwodev.recall.ui.settings

import androidx.compose.foundation.clickable
import com.zerotwodev.recall.domain.LockAfter
import androidx.compose.ui.Alignment
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.zerotwodev.recall.presentation.SettingsViewModel
import com.zerotwodev.recall.util.minuteOfDayText
import com.zerotwodev.recall.util.sinceText
import com.zerotwodev.recall.domain.BACKUPS_KEPT
import com.zerotwodev.recall.domain.BackupStatus
import kotlin.time.Clock

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenAppearance: () -> Unit,
    onMessage: (String) -> Unit = {},
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val health by viewModel.reminderHealth.collectAsStateWithLifecycle()
    val backup by viewModel.backup.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshReminderHealth()
        onPauseOrDispose {}
    }
    var pickTime by remember { mutableStateOf(false) }
    var pickLockAfter by remember { mutableStateOf(false) }
    val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
    LaunchedEffect(viewModel) { viewModel.messages.collect { onMessage(it) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 20.dp))

        SectionTitle("Reminder")
        ListItem(
            headlineContent = { Text("Nightly question") },
            supportingContent = { Text("“What’s one thing from today worth remembering?” It also names any habits not logged yet.") },
            trailingContent = { Switch(checked = settings.reminderEnabled, onCheckedChange = viewModel::setReminderEnabled) },
            colors = itemColors,
        )
        ListItem(
            headlineContent = { Text("Time") },
            trailingContent = { Text(minuteOfDayText(settings.reminderMinuteOfDay)) },
            modifier = Modifier.clickable(enabled = settings.reminderEnabled) { pickTime = true },
            colors = itemColors,
        )
        if (settings.reminderEnabled && health.notificationsOff) {
            ReminderProblem(
                text = "Notifications are off for Recall, so the question can’t appear.",
                action = "Turn on",
                onClick = viewModel::turnOnNotifications,
            )
        } else if (settings.reminderEnabled && health.mayBeLate) {
            ReminderProblem(
                text = "Your phone may deliver it up to an hour late.",
                action = "Allow on time",
                onClick = viewModel::allowOnTime,
            )
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SectionTitle("Privacy")
        ListItem(
            headlineContent = { Text("App lock") },
            supportingContent = { Text("Ask for your fingerprint or phone PIN to open Recall") },
            trailingContent = { Switch(checked = settings.appLockEnabled, onCheckedChange = viewModel::setAppLockEnabled) },
            colors = itemColors,
        )
        if (settings.appLockEnabled) {
            ListItem(
                headlineContent = { Text("Lock again") },
                supportingContent = { Text(settings.lockAfter.label) },
                modifier = Modifier.clickable { pickLockAfter = true },
                colors = itemColors,
            )
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SectionTitle("Appearance")
        ListItem(
            headlineContent = { Text("Theme") },
            supportingContent = { Text(themeSummary(settings.theme, settings.themeMode)) },
            trailingContent = { Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) },
            modifier = Modifier.clickable(onClick = onOpenAppearance),
            colors = itemColors,
        )

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SectionTitle("Your data")
        ListItem(
            headlineContent = { Text("Back up every night") },
            supportingContent = { Text(backupSummary(backup)) },
            trailingContent = { Switch(checked = backup.enabled, onCheckedChange = viewModel::setBackupEnabled) },
            colors = itemColors,
        )
        if (backup.enabled) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp)) {
                TextButton(onClick = viewModel::backUpNow, enabled = !backup.running) {
                    Text(if (backup.running) "Backing up…" else "Back up now")
                }
                TextButton(onClick = viewModel::chooseBackupFolder) { Text("Change folder") }
            }
        }
        ListItem(
            headlineContent = { Text("Export memories") },
            supportingContent = { Text("A zip with your words and photos, saved where you choose") },
            modifier = Modifier.clickable(onClick = viewModel::exportMemories),
            colors = itemColors,
        )
        ListItem(
            headlineContent = { Text("Import memories") },
            supportingContent = { Text("Add memories from a Recall export. Nothing here is replaced.") },
            modifier = Modifier.clickable(onClick = viewModel::importMemories),
            colors = itemColors,
        )

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SectionTitle("About")
        ListItem(
            headlineContent = { Text("Your memories stay yours") },
            supportingContent = { Text("Nothing is sent to our servers. Backups go only to the folder you choose.") },
            colors = itemColors,
        )
    }

    if (pickLockAfter) {
        AlertDialog(
            onDismissRequest = { pickLockAfter = false },
            title = { Text("Lock again") },
            text = {
                Column {
                    LockAfter.entries.forEach { option ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setLockAfter(option)
                                    pickLockAfter = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.lockAfter == option, onClick = null)
                            Text(option.label, modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickLockAfter = false }) { Text("Close") } },
        )
    }

    if (pickTime) {
        val state = rememberTimePickerState(
            initialHour = settings.reminderMinuteOfDay / 60,
            initialMinute = settings.reminderMinuteOfDay % 60,
        )
        AlertDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setReminderTime(state.hour * 60 + state.minute)
                    pickTime = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel") } },
            text = { TimePicker(state = state) },
        )
    }
}

private fun backupSummary(backup: BackupStatus): String {
    if (!backup.enabled) {
        return "Saves your memories, habits and photos to a folder you choose, such as one in Google Drive, " +
            "while your phone charges. Keeps the last $BACKUPS_KEPT."
    }
    val folder = backup.folderName?.let { "To “$it”. " } ?: ""
    val last = when {
        backup.lastFailed -> "The last backup didn’t work. Try Back up now, or choose the folder again."
        backup.lastBackupAt != null -> "Last backup ${backup.lastBackupAt.sinceText(Clock.System.now())}."
        else -> "No backup yet."
    }
    return folder + last
}

@Composable
private fun ReminderProblem(text: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onClick) { Text(action) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
    )
}
