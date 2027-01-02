package ai.skydive.agent.ui

import ai.skydive.agent.brain.LocalModelManager
import ai.skydive.agent.core.AgentPrefs
import ai.skydive.agent.voice.DetectedKeyKind
import ai.skydive.agent.voice.SmartVoiceKeyHub
import ai.skydive.agent.voice.SpeakerOption
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun openWeb(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Paste one key; the provider is recognised from the key itself. */
@Composable
internal fun KeyBox(onSaved: () -> Unit = {}) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var voices by remember { mutableStateOf(listOf<SpeakerOption>()) }

    OutlinedTextField(
        value = key,
        onValueChange = { key = it },
        label = { Text("Paste your API key") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        enabled = key.isNotBlank() && !busy,
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            busy = true
            message = null
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { SmartVoiceKeyHub.verifyAndLoadSpeakers(app, key) }.getOrNull()
                }
                busy = false
                message = result?.message ?: "Couldn't check the key. Check your internet connection."
                if (result?.ok == true) {
                    // Using your own key means messages go to that service.
                    AgentPrefs.setAiConsentAccepted(app, true)
                    voices = result.speakers
                    key = ""
                    onSaved()
                }
            }
        },
    ) { Text(if (busy) "Checking…" else "Save key") }
    message?.let { AzeNote(it) }
    voices.take(8).forEach { voice ->
        AzeRow(voice.name, detail = voice.description, onClick = {
            if (voice.provider == DetectedKeyKind.CARTESIA) {
                AgentPrefs.setCartesiaVoiceId(app, voice.id)
                AgentPrefs.setCartesiaVoiceName(app, voice.name)
            } else {
                AgentPrefs.setGeminiVoiceName(app, voice.id)
            }
            message = "Voice set to ${voice.name}"
            voices = emptyList()
        })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { openWeb(context, "https://console.groq.com/keys") }) { Text("Get Groq key") }
        OutlinedButton(onClick = { openWeb(context, "https://aistudio.google.com/apikey") }) { Text("Get Gemini key") }
    }
}

/** Models that run on the phone itself. */
@Composable
internal fun OfflineModels() {
    val app = LocalContext.current.applicationContext
    val state by LocalModelManager.downloadState.collectAsState()
    var revision by remember { mutableIntStateOf(0) }

    LocalModelManager.CATALOG.forEach { spec ->
        val downloaded = remember(revision, state.activeModelId) { LocalModelManager.isDownloaded(app, spec) }
        val running = state.activeModelId == spec.id
        AzeRow(
            spec.displayName,
            detail = "${spec.sizeLabel} · needs ${spec.minRamGb} GB RAM" +
                if (running) " · ${state.statusText ?: "${(state.progress * 100).toInt()}%"}" else "",
        ) {
            TextButton(onClick = {
                when {
                    running -> LocalModelManager.cancelDownload()
                    downloaded -> LocalModelManager.deleteModel(app, spec)
                    else -> {
                        AgentPrefs.setOnDeviceModelId(app, spec.id)
                        LocalModelManager.installRuntimeAndDownloadModel(app, spec)
                    }
                }
                revision++
            }) { Text(if (running) "Cancel" else if (downloaded) "Delete" else "Download") }
        }
        if (running) LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp))
    }
    state.error?.let { AzeNote(it) }
}
