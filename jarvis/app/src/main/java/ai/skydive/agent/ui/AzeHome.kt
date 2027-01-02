@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ai.skydive.agent.ui

import ai.skydive.agent.brain.HybridJarvisBrain
import ai.skydive.agent.capabilities.ImageToolsHub
import ai.skydive.agent.connectors.ConnectorAgent
import ai.skydive.agent.connectors.Connectors
import ai.skydive.agent.service.ChatTimelineItem
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The chat screen: a side menu, the conversation and one message box. */
@Composable
internal fun AzeHome(
    messages: List<ChatTimelineItem>,
    thinking: Boolean,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onNewChat: () -> Unit,
    onCall: () -> Unit,
    onReadAloud: (String) -> Unit,
    onReadScreen: () -> Unit,
    onFlashlight: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var confirmNew by remember { mutableStateOf(false) }

    fun closeThen(action: () -> Unit) {
        scope.launch { drawer.close() }
        action()
    }

    fun newChat() {
        if (messages.isNotEmpty()) confirmNew = true
    }
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.fillMaxHeight().padding(horizontal = 8.dp)) {
                    AzeRow("New chat", icon = Icons.Rounded.Edit, onClick = { closeThen(::newChat) })
                    AzeRow("Connections", icon = Icons.Rounded.Extension, onClick = { closeThen { onOpen("connectors") } })
                    AzeRow("Routines", icon = Icons.Rounded.PlayCircleOutline, onClick = { closeThen { onOpen("routines") } })
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    LazyColumn(Modifier.weight(1f)) {
                        items(messages.filter { it.sender == "user" }.asReversed().take(30), key = { it.id }) { item ->
                            AzeRow(item.text.take(60), onClick = { closeThen { onDraftChange(item.text) } })
                        }
                    }
                    AzeRow("Settings", icon = Icons.Rounded.Settings, onClick = { closeThen { onOpen("settings") } })
                }
            }
        },
    ) {
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .statusBarsPadding().navigationBarsPadding().imePadding(),
        ) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BarButton(Icons.Rounded.Menu, "Menu") { scope.launch { drawer.open() } }
                Text(
                    "Aze",
                    Modifier.weight(1f).padding(start = 4.dp),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                BarButton(Icons.Rounded.Edit, "New chat", ::newChat)
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (messages.isEmpty() && !thinking) {
                    Text(
                        "How can I help?",
                        Modifier.align(Alignment.Center),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                } else {
                    Messages(messages, thinking, onReadAloud)
                }
            }
            InputBar(draft, onDraftChange, onSend, onCall, onReadScreen, onFlashlight)
        }
    }

    if (confirmNew) {
        AlertDialog(
            onDismissRequest = { confirmNew = false },
            title = { Text("Start a new chat?") },
            text = { Text("The current chat will be removed from this screen.") },
            confirmButton = { TextButton(onClick = { confirmNew = false; onNewChat() }) { Text("New chat") } },
            dismissButton = { TextButton(onClick = { confirmNew = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, label, tint = MaterialTheme.colorScheme.onBackground) }
}

@Composable
private fun Messages(messages: List<ChatTimelineItem>, thinking: Boolean, onReadAloud: (String) -> Unit) {
    val list = rememberLazyListState()
    val streaming by HybridJarvisBrain.streamingReply.collectAsState()
    val working by ConnectorAgent.working.collectAsState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var reportId by remember { mutableStateOf<String?>(null) }
    var hidden by remember { mutableStateOf(setOf<String>()) }

    LaunchedEffect(messages.size, thinking) {
        val target = if (thinking) messages.size else messages.size - 1
        if (target >= 0) list.animateScrollToItem(target)
    }
    reportId?.let { id ->
        ReportAiResponseDialog(
            onDismiss = { reportId = null },
            onReported = { _, hide -> if (hide) hidden = hidden + id },
        )
    }
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(messages, key = { it.id }) { message ->
            val mine = message.sender == "user"
            val card = message.richCard
            Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                val color = MaterialTheme.colorScheme.onBackground
                if (message.id in hidden) {
                    Text("Response hidden after report.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (mine) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.widthIn(max = 300.dp),
                    ) {
                        SelectionContainer { Text(message.text, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) }
                    }
                } else {
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (card != null) {
                                Text(card.title, style = MaterialTheme.typography.titleMedium, color = color)
                                Text(card.summary, color = color, lineHeight = 24.sp)
                                card.highlights.forEach { Text("• $it", color = color) }
                            } else {
                                Text(message.text, color = color, lineHeight = 24.sp)
                            }
                        }
                    }
                    if (card != null && card.sourceUrl.startsWith("https://")) {
                        TextButton(onClick = { openWeb(context, card.sourceUrl) }) { Text("Open source") }
                    }
                    Row {
                        MessageAction(Icons.Rounded.ContentCopy, "Copy") { clipboard.setText(AnnotatedString(message.text)) }
                        MessageAction(Icons.Rounded.VolumeUp, "Read aloud") { onReadAloud(message.text) }
                        MessageAction(Icons.Rounded.Flag, "Report AI response") { reportId = message.id }
                    }
                }
            }
        }
        if (thinking || working != null) {
            item(key = "thinking") {
                Text(
                    streaming.ifBlank { working?.let { "$it…" } ?: "Thinking…" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MessageAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(36.dp)) {
        Icon(icon, label, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InputBar(
    draft: String,
    onDraftChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onCall: () -> Unit,
    onReadScreen: () -> Unit,
    onFlashlight: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    var more by remember { mutableStateOf(false) }
    val useConnections by ConnectorAgent.always.collectAsState()

    fun append(text: String) = onDraftChange(if (draft.isBlank()) text else "${draft.trimEnd()} $text")

    val dictate = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::append)
    }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { ImageToolsHub.extractText(app, uri.toString()).text.trim() }.getOrDefault("")
            }
            if (text.isEmpty()) Toast.makeText(app, "No readable text found", Toast.LENGTH_SHORT).show()
            else append(text.take(4_000))
        }
    }

    if (useConnections) {
        AssistChip(
            onClick = { ConnectorAgent.always.value = false },
            label = { Text("Using connections") },
            trailingIcon = { Icon(Icons.Rounded.Close, "Turn off", Modifier.size(16.dp)) },
            modifier = Modifier.padding(start = 16.dp),
        )
    }
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.Bottom) {
            IconButton(onClick = { more = true }) { Icon(Icons.Rounded.Add, "More") }
            Box(Modifier.weight(1f).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                if (draft.isEmpty()) Text("Message Aze", color = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                )
            }
            IconButton(onClick = {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                runCatching { dictate.launch(intent) }.onFailure {
                    Toast.makeText(app, "Voice typing is not available on this phone", Toast.LENGTH_SHORT).show()
                }
            }) { Icon(Icons.Rounded.Mic, "Voice typing") }
            val canSend = draft.isNotBlank()
            FilledIconButton(onClick = { if (canSend) onSend(draft) else onCall() }) {
                Icon(
                    if (canSend) Icons.Rounded.ArrowUpward else Icons.Rounded.GraphicEq,
                    if (canSend) "Send" else "Start voice call",
                )
            }
        }
    }

    if (more) {
        ModalBottomSheet(onDismissRequest = { more = false }) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).navigationBarsPadding()) {
                AzeRow("Text from a photo", icon = Icons.Rounded.Image, onClick = {
                    more = false
                    runCatching { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                })
                AzeRow("Read my screen", icon = Icons.Rounded.DocumentScanner, onClick = { more = false; onReadScreen() })
                AzeRow("Flashlight", icon = Icons.Rounded.FlashlightOn, onClick = onFlashlight)
                if (Connectors.all(app).isNotEmpty()) {
                    AzeSwitchRow("Use connections", "Send my messages to connected services", useConnections) {
                        ConnectorAgent.always.value = it
                    }
                }
            }
        }
    }
}
