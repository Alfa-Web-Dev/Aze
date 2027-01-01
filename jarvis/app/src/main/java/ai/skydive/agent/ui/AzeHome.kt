@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ai.skydive.agent.ui

import ai.skydive.agent.brain.OnDeviceLiteRtBrain
import ai.skydive.agent.control.ExecutionControlGate
import ai.skydive.agent.control.OneTaskModelOverride
import ai.skydive.agent.service.ChatTimelineItem
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

/*
 * Aze's home, side menu, settings frame and plugins page: a flat black, chat-first layout.
 * Everything here only calls into the existing screens and callbacks; no behaviour lives here.
 */

private val AzeBlue = Color(0xFF2F7CF6)

/** Neutral black (or white) colours for the chat-first screens, following the user's light/dark choice. */
@Composable
internal fun AzeTheme(content: @Composable () -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val colors = if (dark) {
        darkColorScheme(
            primary = AzeBlue, onPrimary = Color.White,
            primaryContainer = Color(0xFF1B3358), onPrimaryContainer = Color(0xFFD8E6FF),
            background = Color.Black, onBackground = Color(0xFFF2F2F2),
            surface = Color.Black, onSurface = Color(0xFFF2F2F2),
            surfaceVariant = Color(0xFF212121), onSurfaceVariant = Color(0xFF9B9B9B),
            surfaceContainerLow = Color(0xFF171717), surfaceContainer = Color(0xFF1C1C1C),
            surfaceContainerHigh = Color(0xFF212121), surfaceContainerHighest = Color(0xFF2A2A2A),
            outline = Color(0xFF3A3A3A), outlineVariant = Color(0xFF303030)
        )
    } else {
        lightColorScheme(
            primary = AzeBlue, onPrimary = Color.White,
            background = Color.White, onBackground = Color(0xFF111111),
            surface = Color.White, onSurface = Color(0xFF111111),
            surfaceVariant = Color(0xFFF0F0F0), onSurfaceVariant = Color(0xFF666666),
            surfaceContainerLow = Color(0xFFF5F5F5), surfaceContainer = Color(0xFFF2F2F2),
            surfaceContainerHigh = Color(0xFFEDEDED), surfaceContainerHighest = Color(0xFFE6E6E6),
            outline = Color(0xFFD0D0D0), outlineVariant = Color(0xFFE2E2E2)
        )
    }
    MaterialTheme(colorScheme = colors, typography = MaterialTheme.typography, content = content)
}

@Composable
private fun RoundButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(48.dp)
    ) { Box(contentAlignment = Alignment.Center) { content() } }
}

@Composable
private fun RoundIconButton(icon: ImageVector, label: String, onClick: () -> Unit) =
    RoundButton(onClick) { Icon(icon, label, Modifier.size(22.dp)) }

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(icon, null, Modifier.size(23.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun AzeHome(
    tab: HomeTab,
    messages: List<ChatTimelineItem>,
    isThinking: Boolean,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onNewChat: () -> Unit,
    onLiveCall: () -> Unit,
    onReadAloud: (String) -> Unit,
    onShowChat: () -> Unit,
    onShowVoice: () -> Unit,
    onPhoneTools: () -> Unit,
    onRoutines: () -> Unit,
    onAutomation: () -> Unit,
    onCharacters: () -> Unit,
    onSettings: (String?) -> Unit,
    onScreenOcr: () -> Unit,
    onToggleFlashlight: () -> Unit,
    otherTab: @Composable () -> Unit
) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var showPlugins by remember { mutableStateOf(false) }
    var confirmNewChat by remember { mutableStateOf(false) }

    fun closeThen(action: () -> Unit) {
        scope.launch { drawer.close() }
        action()
    }

    fun newChat() {
        onShowChat()
        if (messages.isNotEmpty()) confirmNewChat = true
    }

    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen && tab != HomeTab.CHAT) { onShowChat() }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(0.82f)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Aze", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    RoundIconButton(Icons.Rounded.Search, "Search settings") { closeThen { onSettings(null) } }
                }
                val recent = remember(messages) {
                    messages.filter { it.sender == "user" }.asReversed().take(30)
                }
                LazyColumn(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    item { MenuRow(Icons.Rounded.GraphicEq, "Voice assistant") { closeThen(onShowVoice) } }
                    item { MenuRow(Icons.Rounded.TouchApp, "Phone controls") { closeThen(onPhoneTools) } }
                    item { MenuRow(Icons.Rounded.PlayCircleOutline, "Routines") { closeThen(onRoutines) } }
                    item { MenuRow(Icons.Rounded.AutoMode, "Automation") { closeThen(onAutomation) } }
                    item { MenuRow(Icons.Rounded.Extension, "Plugins") { closeThen { showPlugins = true } } }
                    item { MenuRow(Icons.Rounded.Face, "Characters") { closeThen(onCharacters) } }
                    if (recent.isNotEmpty()) {
                        item {
                            HorizontalDivider(Modifier.padding(horizontal = 8.dp, vertical = 10.dp))
                        }
                        items(recent, key = { it.id }) { message ->
                            Text(
                                message.text,
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                    closeThen(onShowChat)
                                    scope.launch {
                                        val index = messages.indexOfFirst { it.id == message.id }
                                        if (index >= 0) list.scrollToItem(index)
                                    }
                                }.padding(horizontal = 12.dp, vertical = 12.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Button(
                        onClick = { closeThen(::newChat) },
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 13.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Chat", style = MaterialTheme.typography.titleMedium)
                    }
                    RoundIconButton(Icons.Rounded.Person, "Settings") { closeThen { onSettings(null) } }
                }
            }
        }
    ) {
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .statusBarsPadding().navigationBarsPadding().imePadding()
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RoundButton({ scope.launch { drawer.open() } }) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(20.dp, 2.dp).background(MaterialTheme.colorScheme.onSurface, CircleShape))
                        Box(Modifier.size(13.dp, 2.dp).background(MaterialTheme.colorScheme.onSurface, CircleShape))
                    }
                }
                Surface(
                    onClick = if (tab == HomeTab.CHAT) onPhoneTools else onShowChat,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.height(48.dp)
                ) {
                    Row(
                        Modifier.padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            if (tab == HomeTab.CHAT) Icons.Rounded.TouchApp else Icons.Rounded.ChatBubbleOutline,
                            null, Modifier.size(19.dp), tint = AzeBlue
                        )
                        Text(if (tab == HomeTab.CHAT) "Phone tools" else "Back to chat", fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.weight(1f))
                RoundIconButton(Icons.Rounded.Edit, "New chat", ::newChat)
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (tab == HomeTab.CHAT) {
                    AzeChat(
                        messages, isThinking, draft, list, onDraftChange, onSend, onLiveCall, onReadAloud,
                        onPhoneTools, onScreenOcr, onToggleFlashlight
                    )
                } else {
                    Box(Modifier.fillMaxSize().padding(horizontal = 16.dp)) { otherTab() }
                }
            }
        }
    }

    if (confirmNewChat) {
        AlertDialog(
            onDismissRequest = { confirmNewChat = false },
            title = { Text("Start a new chat?") },
            text = { Text("The current chat will be deleted from this phone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmNewChat = false
                    onNewChat()
                }) { Text("New chat") }
            },
            dismissButton = { TextButton(onClick = { confirmNewChat = false }) { Text("Cancel") } }
        )
    }

    if (showPlugins) {
        AzePlugins(
            onDismiss = { showPlugins = false },
            onPhoneTools = { showPlugins = false; onPhoneTools() },
            onRoutines = { showPlugins = false; onRoutines() },
            onAutomation = { showPlugins = false; onAutomation() },
            onSettings = { page -> showPlugins = false; onSettings(page) }
        )
    }
}

@Composable
private fun AzeChat(
    messages: List<ChatTimelineItem>,
    isThinking: Boolean,
    draft: String,
    list: androidx.compose.foundation.lazy.LazyListState,
    onDraftChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onLiveCall: () -> Unit,
    onReadAloud: (String) -> Unit,
    onPhoneTools: () -> Unit,
    onScreenOcr: () -> Unit,
    onToggleFlashlight: () -> Unit
) {
    val streaming by ai.skydive.agent.brain.HybridJarvisBrain.streamingReply.collectAsState()
    val clipboard = LocalClipboardManager.current
    var reportId by remember { mutableStateOf<String?>(null) }
    var hidden by remember { mutableStateOf(setOf<String>()) }

    LaunchedEffect(messages.size, isThinking) {
        val target = if (isThinking) messages.size else messages.size - 1
        if (target >= 0) list.animateScrollToItem(target)
    }
    reportId?.let { id ->
        ReportAiResponseDialog(
            onDismiss = { reportId = null },
            onReported = { _, hide -> if (hide) hidden = hidden + id }
        )
    }

    Column(Modifier.fillMaxSize()) {
        if (messages.isEmpty() && !isThinking) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.Bottom
            ) {
                Suggestion(Icons.Rounded.School, "Learn something") { onDraftChange("Teach me about ") }
                Suggestion(Icons.Rounded.TouchApp, "Control my phone", onPhoneTools)
                Suggestion(Icons.Rounded.Edit, "Write or edit") { onDraftChange("Help me write ") }
            }
        } else {
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    val isUser = message.sender == "user"
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                    ) {
                        val card = message.richCard
                        if (message.id in hidden) {
                            Text("Response hidden after report.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else if (card != null) {
                            RichExplanationBubbleCard(card = card, onReadAloud = onReadAloud)
                        } else if (isUser) {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.widthIn(max = 300.dp)
                            ) {
                                SelectionContainer {
                                    Text(message.text, Modifier.padding(horizontal = 16.dp, vertical = 11.dp), lineHeight = 22.sp)
                                }
                            }
                        } else {
                            SelectionContainer { Text(message.text, lineHeight = 24.sp) }
                        }
                        if (!isUser && message.id !in hidden) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                MessageAction(Icons.Rounded.ContentCopy, "Copy") {
                                    clipboard.setText(AnnotatedString(message.text))
                                }
                                MessageAction(Icons.Rounded.VolumeUp, "Read aloud") { onReadAloud(message.text) }
                                MessageAction(Icons.Rounded.Flag, "Report AI response") { reportId = message.id }
                            }
                        }
                    }
                }
                if (isThinking) {
                    item(key = "thinking") {
                        if (streaming.isBlank()) DeepDiveThinkingIndicator(label = "Thinking")
                        else Text(streaming, lineHeight = 24.sp)
                    }
                }
            }
        }
        MemoryToastPill(modifier = Modifier.padding(horizontal = 16.dp))
        AzeInput(draft, onDraftChange, onSend, onLiveCall, onPhoneTools, onScreenOcr, onToggleFlashlight)
    }
}

@Composable
private fun Suggestion(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MessageAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(icon, label, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AzeInput(
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onLiveCall: () -> Unit,
    onPhoneTools: () -> Unit,
    onScreenOcr: () -> Unit,
    onToggleFlashlight: () -> Unit
) {
    val context = LocalContext.current
    var showMore by remember { mutableStateOf(false) }
    val dictate = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!heard.isNullOrBlank()) onDraftChange(if (draft.isBlank()) heard else "${draft.trimEnd()} $heard")
    }

    Surface(
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.Bottom) {
            IconButton(onClick = { showMore = true }) { Icon(Icons.Rounded.Add, "More tools") }
            Box(Modifier.weight(1f).heightIn(min = 48.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
                if (draft.isEmpty()) {
                    Text("Ask Aze", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(AzeBlue),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                )
            }
            IconButton(onClick = {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                runCatching { dictate.launch(intent) }.onFailure {
                    Toast.makeText(context, "Voice typing is not available on this phone", Toast.LENGTH_SHORT).show()
                }
            }) { Icon(Icons.Rounded.Mic, "Voice typing") }
            val canSend = draft.isNotBlank()
            Surface(
                onClick = { if (canSend) onSend(draft) else onLiveCall() },
                shape = CircleShape,
                color = AzeBlue,
                contentColor = Color.White,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (canSend) Icons.Rounded.ArrowUpward else Icons.Rounded.GraphicEq,
                        if (canSend) "Send" else "Start voice call"
                    )
                }
            }
        }
    }

    if (showMore) {
        ModalBottomSheet(
            onDismissRequest = { showMore = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp).navigationBarsPadding()
            ) {
                MenuRow(Icons.Rounded.TouchApp, "Phone tools") { showMore = false; onPhoneTools() }
                MenuRow(Icons.Rounded.DocumentScanner, "Read my screen") { showMore = false; onScreenOcr() }
                MenuRow(Icons.Rounded.FlashlightOn, "Flashlight") { onToggleFlashlight() }
                SystemPickerActions()
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("Model for the next message", style = MaterialTheme.typography.labelLarge)
                val selected by ExecutionControlGate.oneTaskModel.collectAsState()
                Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (option in OneTaskModelOverride.entries) {
                        FilterChip(
                            selected = selected == option,
                            onClick = {
                                ExecutionControlGate.selectOneTaskModel(option)
                                if (option == OneTaskModelOverride.QWEN_LOCAL) {
                                    OnDeviceLiteRtBrain.prepareOffline(context.applicationContext)
                                }
                            },
                            label = { Text(option.label) }
                        )
                    }
                }
            }
        }
    }
}

/** Full-screen page with a round back button, centred title and an optional info button. */
@Composable
internal fun AzePage(
    title: String,
    onBack: () -> Unit,
    onInfo: (() -> Unit)? = null,
    bottom: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                    Text(
                        title,
                        Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (onInfo != null) RoundIconButton(Icons.Rounded.Info, "Help", onInfo)
                    else Spacer(Modifier.size(48.dp))
                }
                content()
                bottom()
            }
        }
    }
}

private data class Plugin(val group: String, val name: String, val detail: String, val icon: ImageVector, val open: () -> Unit)

/** The abilities built into the app and the ones that need setup. Each card opens its real screen. */
@Composable
private fun AzePlugins(
    onDismiss: () -> Unit,
    onPhoneTools: () -> Unit,
    onRoutines: () -> Unit,
    onAutomation: () -> Unit,
    onSettings: (String?) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val plugins = listOf(
        Plugin("Built in", "Phone controls", "Apps, screen and phone tools", Icons.Rounded.TouchApp, onPhoneTools),
        Plugin("Built in", "Automation", "Calls, replies and scrolling", Icons.Rounded.AutoMode, onAutomation),
        Plugin("Built in", "Routines", "Your saved multi-step macros", Icons.Rounded.PlayCircleOutline, onRoutines),
        Plugin("Built in", "Memory", "What Aze remembers about you", Icons.Rounded.Psychology) { onSettings(PrefPage.MEMORY.name) },
        Plugin("Needs setup", "On-device AI", "Download a model for offline chat", Icons.Rounded.CloudDownload) { onSettings(PrefPage.OFFLINE.name) },
        Plugin("Needs setup", "Online AI", "Use your own API key", Icons.Rounded.AutoAwesome) { onSettings(PrefPage.AI.name) },
        Plugin("Needs setup", "AntiGem MCP", "Research and coding from a computer", Icons.Rounded.Devices) { onSettings(PrefPage.MCP.name) },
        Plugin("Needs setup", "Custom voice server", "Your own speech server", Icons.Rounded.Dns) { onSettings(PrefPage.LOCAL.name) }
    ).filter { query.isBlank() || "${it.name} ${it.detail}".contains(query.trim(), ignoreCase = true) }

    AzePage(
        title = "Plugins",
        onBack = onDismiss,
        bottom = {
            TextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                shape = CircleShape,
                placeholder = { Text("Search plugins") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)
            )
        }
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            plugins.groupBy { it.group }.forEach { (group, entries) ->
                Text(group, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                entries.forEach { plugin ->
                    Surface(
                        onClick = plugin.open,
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(plugin.icon, null, Modifier.size(28.dp), tint = AzeBlue)
                            Column(Modifier.weight(1f)) {
                                Text(plugin.name, style = MaterialTheme.typography.titleMedium)
                                Text(plugin.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(
                                if (group == "Built in") Icons.Rounded.ChevronRight else Icons.Rounded.Add,
                                null, tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            if (plugins.isEmpty()) Text("No matching plugins", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
        }
    }
}
