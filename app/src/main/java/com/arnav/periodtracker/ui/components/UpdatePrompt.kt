package com.arnav.periodtracker.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.arnav.periodtracker.ui.theme.PTheme
import com.arnav.periodtracker.updates.UpdateChecker
import com.arnav.periodtracker.updates.UpdateState

/** The "new version" popup on Home. Saying "Not now" keeps it away until there's a newer version. */
@Composable
fun UpdateDialog(state: UpdateState.Available) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { UpdateChecker.dismiss(context) },
        title = { Text("Update available") },
        text = {
            Column {
                Text("Version ${state.version} is ready. After the download, Android asks you to confirm the install.")
                if (state.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(state.notes.trim(), style = MaterialTheme.typography.bodyMedium, color = PTheme.colors.inkMuted, maxLines = 8)
                }
            }
        },
        confirmButton = { TextButton(onClick = { UpdateChecker.startUpdate(context) }) { Text("Update") } },
        dismissButton = { TextButton(onClick = { UpdateChecker.dismiss(context) }) { Text("Not now") } }
    )
}

/** Everything after "Update" was tapped: progress, a step she has to do, or what went wrong. */
@Composable
fun UpdateCard(state: UpdateState) {
    val context = LocalContext.current
    when (state) {
        is UpdateState.Downloading -> GlassCard {
            Text("Downloading version ${state.version}", style = MaterialTheme.typography.titleMedium, color = PTheme.colors.ink)
            Spacer(Modifier.height(10.dp))
            UpdateProgress(state.percent)
        }
        is UpdateState.NeedsInstallPermission -> UpdateStep(
            "One more step", INSTALL_PERMISSION_TEXT, "Update"
        ) { UpdateChecker.startUpdate(context) }
        is UpdateState.ReadyToInstall -> UpdateStep(
            "Ready to install", "Version ${state.version} is downloaded.", "Install"
        ) { UpdateChecker.startUpdate(context) }
        is UpdateState.Failed -> UpdateStep(
            "The update didn't work", state.message, "Try again"
        ) { if (state.version != null) UpdateChecker.startUpdate(context) else UpdateChecker.checkNow(context) }
        else -> Unit
    }
}

const val INSTALL_PERMISSION_TEXT =
    "Allow Semicircle to install apps on the settings page that opened, then come back and tap Update."

@Composable
fun UpdateProgress(percent: Int) {
    LinearProgressIndicator(
        progress = { percent.coerceIn(0, 100) / 100f },
        color = PTheme.colors.periodFill,
        trackColor = PTheme.colors.controlFill,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun UpdateStep(title: String, body: String, action: String, onAction: () -> Unit) {
    val context = LocalContext.current
    GlassCard(contentPadding = PaddingValues(start = 18.dp, end = 10.dp, top = 14.dp, bottom = 6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = PTheme.colors.ink)
        Spacer(Modifier.height(2.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = PTheme.colors.inkMuted)
        Row(Modifier.align(Alignment.End)) {
            LinkButton("Not now", onClick = { UpdateChecker.dismiss(context) }, color = PTheme.colors.inkMuted)
            LinkButton(action, onClick = onAction, color = PTheme.colors.rose)
        }
    }
}
