package ai.skydive.agent.ui

import ai.skydive.agent.BuildConfig
import ai.skydive.agent.core.AgentPrefs
import ai.skydive.agent.permissions.SkydivePermissionsState
import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Remembers that the first-run setup was finished, so it is shown once. */
object Onboarding {
    private const val FILE = "aze_ui"
    private const val KEY = "onboarded_v2"

    fun done(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun finish(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY, true).apply()
        AgentPrefs.setVoiceSetupDoneOnce(context, true)
        AgentPrefs.setPermissionsCompletedOnce(context, true)
        AgentPrefs.setSetupComplete(context, true)
    }
}

/** Every permission Aze uses, with its state. Shared by first-run setup and Settings. */
@Composable
internal fun PermissionList(
    permissions: SkydivePermissionsState,
    onMicAndNotifications: () -> Unit,
    onScreenControl: () -> Unit,
    onOverlay: () -> Unit,
    onAppInfo: () -> Unit,
) {
    var explain by remember { mutableStateOf(false) }
    PermissionRow(
        Icons.Rounded.Mic, "Microphone", "To talk to Aze", permissions.microphone, onMicAndNotifications,
    )
    PermissionRow(
        Icons.Rounded.Notifications, "Notifications", "For calls and finished tasks",
        permissions.backgroundAlert, onMicAndNotifications,
    )
    if (BuildConfig.ENABLE_SCREEN_CONTROL) {
        PermissionRow(
            Icons.Rounded.TouchApp, "Screen control", "To tap, scroll and type in other apps",
            permissions.screenControl,
        ) { explain = true }
        PermissionRow(
            Icons.Rounded.Layers, "Display over apps", "For the floating button", permissions.floatingHelper, onOverlay,
        )
        if (!permissions.screenControl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AzeNote(
                "If Android says the setting is restricted: open App info, tap the three dots, choose " +
                    "Allow restricted settings, then try Screen control again.",
            )
            TextButton(onClick = onAppInfo) { Text("Open App info") }
        }
    }
    if (explain) {
        AlertDialog(
            onDismissRequest = { explain = false },
            title = { Text("Screen control") },
            text = {
                Text(
                    "Aze uses Android's Accessibility service to read what is on screen and to tap, scroll " +
                        "and type for you when you ask. Password, PIN and OTP fields are ignored. " +
                        "You can turn it off at any time.",
                )
            },
            confirmButton = { TextButton(onClick = { explain = false; onScreenControl() }) { Text("Agree and open") } },
            dismissButton = { TextButton(onClick = { explain = false }) { Text("Not now") } },
        )
    }
}

@Composable
private fun PermissionRow(icon: ImageVector, title: String, detail: String, granted: Boolean, onAllow: () -> Unit) {
    AzeRow(title, icon = icon, detail = detail) {
        if (granted) Icon(Icons.Rounded.CheckCircle, "Allowed")
        else FilledTonalButton(onClick = onAllow) { Text("Allow") }
    }
}

@Composable
internal fun AzeOnboarding(
    permissions: SkydivePermissionsState,
    onRefresh: () -> Unit,
    onScreenControl: () -> Unit,
    onOverlay: () -> Unit,
    onAppInfo: () -> Unit,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var asked by remember { mutableStateOf(false) }
    val runtime = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onRefresh()
    }
    fun askRuntime() {
        val wanted = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        // After a refusal Android stops showing the dialog, so a second tap opens App info.
        if (asked && !permissions.microphone) onAppInfo() else runtime.launch(wanted.toTypedArray())
        asked = true
    }
    LaunchedEffect(Unit) { if (!permissions.microphone || !permissions.backgroundAlert) askRuntime() }

    if (step == 0) {
        AzePage("Set up Aze", onBack = { (context as? android.app.Activity)?.finish() }) {
            Text("Allow access once, then just ask.", style = MaterialTheme.typography.bodyLarge)
            PermissionList(permissions, ::askRuntime, onScreenControl, onOverlay, onAppInfo)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { step = 1 }, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
        }
    } else {
        AzePage("How should Aze answer?", onBack = { step = 0 }) {
            AzeSection("Fast: free online AI (best for slower phones)")
            AzeNote("Needs internet. Your messages are sent to the service whose key you paste. Free plans have limits.")
            KeyBox(onSaved = onFinish)
            AzeSection("Private: on this phone")
            AzeNote("Works without internet after a download, but replies are slow on low-end phones.")
            OfflineModels()
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onFinish, modifier = Modifier.fillMaxWidth()) { Text("Start using Aze") }
        }
    }
}
