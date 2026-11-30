package com.zerotwodev.recall.ui.settings

import androidx.compose.foundation.clickable
import com.zerotwodev.recall.domain.LockAfter
import com.zerotwodev.recall.domain.ModelStatus
import com.zerotwodev.recall.domain.ModelDownload
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.LinearProgressIndicator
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
import com.zerotwodev.recall.presentation.SettingsViewModel
import com.zerotwodev.recall.util.minuteOfDayText

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenAppearance: () -> Unit,
    onMessage: (String) -> Unit = {},
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val modelStatus by viewModel.modelStatus.collectAsStateWithLifecycle()
    val modelDownload by viewModel.modelDownload.collectAsStateWithLifecycle()
    var pickTime by remember { mutableStateOf(false) }
    var pickLockAfter by remember { mutableStateOf(false) }
    val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
    LaunchedEffect(viewModel) { viewModel.messages.collect { onMessage(it) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 20.dp))

        SectionTitle("Reminder")
        ListItem(
            headlineContent = { Text("Nightly question") },
            supportingContent = { Text("“What’s one thing from today worth remembering?”") },
            trailingContent = { Switch(checked = settings.reminderEnabled, onCheckedChange = viewModel::setReminderEnabled) },
            colors = itemColors,
        )
        ListItem(
            headlineContent = { Text("Time") },
            trailingContent = { Text(minuteOfDayText(settings.reminderMinuteOfDay)) },
            modifier = Modifier.clickable(enabled = settings.reminderEnabled) { pickTime = true },
            colors = itemColors,
        )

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
        SectionTitle("Suggestions")
        val available = modelStatus != null && modelStatus != ModelStatus.UNAVAILABLE
        val downloading = settings.suggestionsEnabled && modelDownload is ModelDownload.Running
        if (settings.suggestionsEnabled && modelDownload is ModelDownload.WaitingForWifi) {
            Text(
                "Waiting for Wi-Fi. Your phone only downloads its AI model on Wi-Fi that isn’t marked as metered " +
                    "(a phone hotspot usually is). It starts on its own once you’re on one.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
            )
        }
        ListItem(
            headlineContent = { Text("Suggest on this phone") },
            supportingContent = {
                Text(
                    when {
                        modelStatus == null -> "Checking this phone…"
                        !available -> "This phone doesn’t have a built-in AI model, so Recall works without suggestions."
                        modelStatus == ModelStatus.READY ->
                            "Tidy voice notes and suggest a mood and title, using your phone’s own AI. Nothing leaves your phone."
                        else ->
                            "Tidy voice notes and suggest a mood and title, using your phone’s own AI. Nothing leaves your phone. " +
                                "Turning it on downloads the model once; Wi-Fi is best."
                    },
                )
            },
            trailingContent = {
                Switch(
                    checked = available && settings.suggestionsEnabled,
                    onCheckedChange = viewModel::setSuggestionsEnabled,
                    enabled = available,
                )
            },
            colors = itemColors,
        )
        if (downloading) {
            val fraction = (modelDownload as ModelDownload.Running).fraction
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp)) {
                Text(
                    if (fraction == null) "Downloading your phone’s AI model…" else "Downloading your phone’s AI model · ${(fraction * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                if (fraction == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                }
                Text(
                    "You can leave this screen. It keeps going.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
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
            headlineContent = { Text("Your memories stay on this device") },
            supportingContent = { Text("Nothing is sent to our servers.") },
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

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
    )
}
