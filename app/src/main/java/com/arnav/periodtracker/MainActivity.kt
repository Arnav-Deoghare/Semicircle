package com.arnav.periodtracker

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arnav.periodtracker.notifications.NotificationHelper
import com.arnav.periodtracker.notifications.ReminderKind
import com.arnav.periodtracker.ui.components.GradientBackground
import com.arnav.periodtracker.ui.navigation.SemicircleNavGraph
import com.arnav.periodtracker.ui.screens.OnboardingScreen
import com.arnav.periodtracker.ui.theme.SemicircleTheme
import com.arnav.periodtracker.ui.theme.resolvesToDark
import com.arnav.periodtracker.viewmodel.CycleViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: CycleViewModel by viewModels()

    /** The reminder she tapped, until she closes its message. */
    private var tappedReminder by mutableStateOf<ReminderKind?>(null)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* no-op either way */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tappedReminder = if (savedInstanceState == null) NotificationHelper.tappedReminder(intent)
        else savedInstanceState.getString(KEY_REMINDER)?.let(ReminderKind::valueOf)
        enableEdgeToEdge()

        setContent {
            val isLoaded by viewModel.isLoaded.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val dark = settings.darkModePreference.resolvesToDark()

            // The app's own theme can differ from the phone's, so the clock and battery icons
            // have to follow the app's.
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }

            SemicircleTheme(dark = dark) {
                when {
                    // Saved settings take a moment to read. Until then we don't know whether
                    // onboarding was done, so show neither screen rather than flash the wrong one.
                    !isLoaded -> GradientBackground { }
                    !settings.onboardingComplete -> OnboardingScreen(
                        onFinished = { viewModel.updateSettings { it.copy(onboardingComplete = true) } }
                    )
                    else -> {
                        // Asked here, not on top of the first welcome page. Without it, Android
                        // 13+ silently drops every reminder.
                        LaunchedEffect(Unit) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        SemicircleNavGraph(viewModel = viewModel)
                        tappedReminder?.let { ReminderDialog(it, onClose = { tappedReminder = null }) }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        NotificationHelper.tappedReminder(intent)?.let { tappedReminder = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_REMINDER, tappedReminder?.name)
    }

    private companion object {
        const val KEY_REMINDER = "tapped_reminder"
    }
}

/** What the reminder was about. The notification itself leaves it out, for privacy. */
@Composable
private fun ReminderDialog(kind: ReminderKind, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(kind.title) },
        text = { Text(kind.message) },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}
