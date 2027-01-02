package ai.skydive.agent.ui

import ai.skydive.agent.BuildConfig
import ai.skydive.agent.capabilities.MacroHub
import ai.skydive.agent.core.ActivityJournal
import ai.skydive.agent.core.AgentMode
import ai.skydive.agent.core.AgentPrefs
import ai.skydive.agent.core.AutomationFeature
import ai.skydive.agent.core.AutomationSettings
import ai.skydive.agent.core.MemoryStore
import ai.skydive.agent.core.PersonalMemory
import ai.skydive.agent.core.VoiceLanguagePref
import ai.skydive.agent.service.McpState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AzeSettings(onBack: () -> Unit, onOpen: (String) -> Unit) {
    AzePage("Settings", onBack) {
        AzeRow("AI model", icon = Icons.Rounded.AutoAwesome, detail = "Online key or offline download", onClick = { onOpen("ai") })
        AzeRow("Connections", icon = Icons.Rounded.Extension, detail = "GitHub and MCP servers", onClick = { onOpen("connectors") })
        AzeRow("Permissions", icon = Icons.Rounded.Lock, onClick = { onOpen("permissions") })
        AzeRow("Phone control", icon = Icons.Rounded.TouchApp, detail = "What Aze may do on this phone", onClick = { onOpen("phone") })
        AzeRow("Routines", icon = Icons.Rounded.PlayCircleOutline, onClick = { onOpen("routines") })
        AzeRow("Voice", icon = Icons.Rounded.Mic, onClick = { onOpen("voice") })
        AzeRow("Memory", icon = Icons.Rounded.Psychology, onClick = { onOpen("memory") })
        AzeRow("About you", icon = Icons.Rounded.Person, onClick = { onOpen("profile") })
        AzeRow("Appearance", icon = Icons.Rounded.DarkMode, onClick = { onOpen("look") })
        AzeRow("Computer link", icon = Icons.Rounded.Devices, detail = "Let an assistant on your computer use Aze", onClick = { onOpen("link") })
        AzeRow("History", icon = Icons.Rounded.History, onClick = { onOpen("history") })
    }
}

@Composable
internal fun ModelPage(onBack: () -> Unit) {
    AzePage("AI model", onBack) {
        val app = LocalContext.current.applicationContext
        AzeNote("Now using for online answers: ${AgentPrefs.getBrainProvider(app).displayLabel}")
        AzeSection("Online (fast)")
        KeyBox()
        AzeSection("On this phone (private, slower)")
        OfflineModels()
    }
}

@Composable
internal fun PhonePage(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext
    val mode by McpState.mode.collectAsState()
    var revision by remember { mutableIntStateOf(0) }
    AzePage("Phone control", onBack) {
        AzeSection("Mode")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((value, label) in listOf(AgentMode.ACT to "Act", AgentMode.GUIDE to "Only show me", AgentMode.PAUSE to "Pause")) {
                FilterChip(selected = mode == value, onClick = { setAgentMode(app, value) }, label = { Text(label) })
            }
        }
        AzeSection("Allowed actions")
        if (!BuildConfig.ENABLE_SCREEN_CONTROL) AzeNote("This version of Aze cannot control other apps.")
        else AutomationFeature.entries.forEach { feature ->
            val on = remember(revision) { AutomationSettings.isEnabled(app, feature) }
            AzeSwitchRow(feature.label, feature.subtitle, on) { enabled ->
                AutomationSettings.setEnabled(app, feature, enabled)
                if (feature == AutomationFeature.AUTO_SKIP_ADS) {
                    ai.skydive.agent.accessibility.SkydiveAccessibilityService.autoSkipAdsEnabled = enabled
                }
                McpState.bumpAutomationRevision()
                revision++
            }
        }
        AzeNote("Payments, banking and passwords are always blocked.")
    }
}

internal fun setAgentMode(context: android.content.Context, next: AgentMode) {
    McpState.setMode(next)
    AgentPrefs.setMode(context, next)
    if (next == AgentMode.PAUSE) {
        ai.skydive.agent.accessibility.SkydiveAccessibilityService.bumpEpoch("mode_pause", isUserTakeover = true)
        McpState.setHighlight(null)
        McpState.setCaption("Paused. It's all yours.")
    } else {
        ai.skydive.agent.control.ExecutionControlGate.resumeAfterUserConfirmation(
            userConfirmed = true,
            acknowledgeUnresolved = true,
        )
    }
}

@Composable
internal fun RoutinesPage(onBack: () -> Unit, onRun: (String) -> Unit) {
    val app = LocalContext.current.applicationContext
    var revision by remember { mutableIntStateOf(0) }
    val routines = remember(revision) { MacroHub.listMacros(app) }
    AzePage("Routines", onBack) {
        AzeNote("Run several phone actions with one tap. You can also say the routine's name.")
        routines.forEach { routine ->
            AzeRow(routine.name, detail = routine.description) {
                if (!routine.builtIn) {
                    IconButton(onClick = { MacroHub.deleteMacro(app, routine.id); revision++ }) {
                        Icon(Icons.Rounded.Delete, "Delete")
                    }
                }
                FilledTonalButton(onClick = { onRun(routine.id) }) { Text("Run") }
            }
        }
    }
}

@Composable
internal fun VoicePage(onBack: () -> Unit, onLanguage: (VoiceLanguagePref) -> Unit, onTest: () -> Unit) {
    val current by McpState.voiceLanguage.collectAsState()
    AzePage("Voice", onBack) {
        AzeSection("Language")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VoiceLanguagePref.entries.forEach { pref ->
                FilterChip(selected = current == pref, onClick = { onLanguage(pref) }, label = { Text(pref.label) })
            }
        }
        OutlinedButton(onClick = onTest) { Text("Test voice") }
        AzeSection("Other voices")
        AzeNote("Paste a Gemini or Cartesia key to choose another voice.")
        KeyBox()
    }
}

@Composable
internal fun MemoryPage(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext
    var revision by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { MemoryStore.listAll(app) } }
    val items by MemoryStore.items.collectAsState()
    val enabled by MemoryStore.enabled.collectAsState()
    val saveHistory by MemoryStore.saveHistory.collectAsState()
    val facts = remember(revision) { PersonalMemory.listFacts(app) }
    AzePage("Memory", onBack) {
        AzeSwitchRow("Remember things about me", null, enabled) { MemoryStore.setEnabled(app, it) }
        AzeSwitchRow("Save chat history", null, saveHistory) { MemoryStore.setSaveHistory(app, it) }
        OutlinedButton(onClick = { MemoryStore.clearHistory(app) }) { Text("Delete saved chat history") }
        AzeSection("Saved")
        if (items.isEmpty() && facts.isEmpty()) AzeNote("Nothing saved yet.")
        items.forEach { item ->
            AzeRow(item.description.ifBlank { item.file }, detail = item.text.take(160)) {
                IconButton(onClick = { MemoryStore.deleteByIdOrQuery(app, item.id) }) { Icon(Icons.Rounded.Delete, "Delete") }
            }
        }
        facts.forEach { fact ->
            AzeRow(fact) {
                IconButton(onClick = { PersonalMemory.forgetFactMatching(app, fact); revision++ }) {
                    Icon(Icons.Rounded.Delete, "Delete")
                }
            }
        }
    }
}

@Composable
internal fun ProfilePage(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext
    var name by remember { mutableStateOf(AgentPrefs.getUserName(app)) }
    var instructions by remember { mutableStateOf(AgentPrefs.getCustomInstructions(app)) }
    AzePage("About you", onBack) {
        OutlinedTextField(name, { name = it }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            instructions, { instructions = it },
            label = { Text("How should Aze answer?") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                AgentPrefs.setUserName(app, name)
                AgentPrefs.setCustomInstructions(app, instructions)
                McpState.notifyPrefsUpdated()
                onBack()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save") }
    }
}

@Composable
internal fun LookPage(current: String, onBack: () -> Unit, onSelect: (String) -> Unit) {
    AzePage("Appearance", onBack) {
        for ((value, label) in listOf("system" to "Same as phone", "light" to "Light", "dark" to "Dark")) {
            AzeRow(label, onClick = { onSelect(value) }) {
                RadioButton(selected = current == value, onClick = { onSelect(value) })
            }
        }
    }
}

@Composable
internal fun LinkPage(
    onBack: () -> Unit,
    onToggle: () -> Unit,
    onCopyPrompt: () -> Unit,
    onCopyConfig: () -> Unit,
    onCopyScript: () -> Unit,
    onNewToken: () -> Unit,
) {
    val running by McpState.running.collectAsState()
    val connected by McpState.agentConnected.collectAsState()
    val error by McpState.lastServerError.collectAsState()
    AzePage("Computer link", onBack) {
        AzeNote("Lets an assistant on your computer (MCP) use this phone. Anyone with the token can control Aze.")
        AzeSwitchRow("Listener", mcpLabel(running, running, connected, error), running) { onToggle() }
        AzeRow("Copy connect prompt", icon = Icons.Rounded.ContentCopy, onClick = onCopyPrompt)
        AzeRow("Copy setup file", icon = Icons.Rounded.ContentCopy, onClick = onCopyConfig)
        AzeRow("Copy one-tap pairing script", icon = Icons.Rounded.ContentCopy, onClick = onCopyScript)
        AzeRow("Make a new token", icon = Icons.Rounded.Refresh, detail = "Disconnects paired computers", onClick = onNewToken)
    }
}

@Composable
internal fun HistoryPage(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext
    val entries = remember { ActivityJournal.recent(app, 40) }
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    AzePage("History", onBack) {
        if (entries.isEmpty()) AzeNote("No actions yet.")
        entries.sortedByDescending { it.at }.forEach { entry ->
            AzeRow(entry.summary, detail = format.format(Date(entry.at)))
        }
    }
}
