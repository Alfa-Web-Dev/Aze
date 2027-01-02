package ai.skydive.agent

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import ai.skydive.agent.accessibility.SkydiveAccessibilityService
import ai.skydive.agent.agent.PhoneAgentBackend
import ai.skydive.agent.brain.LocalModelManager
import ai.skydive.agent.brain.OnDeviceLiteRtBrain
import ai.skydive.agent.capabilities.ImageToolsHub
import ai.skydive.agent.capabilities.MacroHub
import ai.skydive.agent.capabilities.SystemSettingsHub
import ai.skydive.agent.core.ActivityJournal
import ai.skydive.agent.core.AgentPrefs
import ai.skydive.agent.core.PendingConfirmation
import ai.skydive.agent.mcp.AntiGemBridgeHelper
import ai.skydive.agent.overlay.OverlayService
import ai.skydive.agent.permissions.PermissionChecker
import ai.skydive.agent.service.McpService
import ai.skydive.agent.service.McpState
import ai.skydive.agent.service.VoiceOrbState
import ai.skydive.agent.ui.*
import ai.skydive.agent.voice.VoiceAssistantEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

class MainActivity : ComponentActivity() {

    private var incomingText by mutableStateOf<String?>(null)
    private var incomingImage by mutableStateOf<android.net.Uri?>(null)

    private lateinit var backend: PhoneAgentBackend
    private lateinit var voiceEngine: VoiceAssistantEngine
    private val autoListenTrigger = MutableStateFlow(0)
    private val inPipMode = MutableStateFlow(false)
    @Volatile
    private var suspendOverlayForSettings = false

    private fun isOverlayHudAvailable(): Boolean =
        !suspendOverlayForSettings &&
            BuildConfig.ENABLE_SCREEN_CONTROL &&
            ai.skydive.agent.core.AutomationSettings.isEnabled(
                applicationContext,
                ai.skydive.agent.core.AutomationFeature.FLOATING_OVERLAY_HUD
            ) &&
            Settings.canDrawOverlays(applicationContext)

    // Sideload builds never show Android's opaque square PiP rectangle box — always use the
    // transparent circular Crystal Medallion overlay (or clean call notification if overlay is off).
    private fun shouldUseLiveCallPip(): Boolean = !BuildConfig.ENABLE_SCREEN_CONTROL && !isOverlayHudAvailable()

    private fun startOverlayIfAllowed() {
        if (isOverlayHudAvailable()) {
            OverlayService.start(applicationContext)
        }
        syncPipAutoEnter(McpState.isInLiveCall.value)
    }

    private fun buildLiveCallPipParams(autoEnter: Boolean): android.app.PictureInPictureParams {
        val builder = android.app.PictureInPictureParams.Builder()
            .setAspectRatio(android.util.Rational(1, 1))
        if (McpState.isInLiveCall.value) {
            fun action(id: String, label: String, icon: Int): android.app.RemoteAction {
                val intent = Intent(this, ai.skydive.agent.service.CallActionReceiver::class.java)
                    .setAction("ai.skydive.agent.$id")
                val pending = android.app.PendingIntent.getBroadcast(
                    this, 0, intent, android.app.PendingIntent.FLAG_IMMUTABLE)
                return android.app.RemoteAction(android.graphics.drawable.Icon.createWithResource(this, icon),
                    label, label, pending)
            }
            val muted = McpState.callMuted.value
            builder.setActions(listOf(
                action("MUTE", if (muted) "Unmute" else "Mute",
                    if (muted) android.R.drawable.ic_btn_speak_now else android.R.drawable.ic_lock_silent_mode),
                action("END", "End call", android.R.drawable.ic_menu_close_clear_cancel)
            ))
        }
        val decor = window?.decorView
        if (decor != null && decor.width > 0 && decor.height > 0) {
            val side = minOf(decor.width, decor.height) / 2
            val left = (decor.width - side) / 2
            val top = (decor.height - side) / 2
            builder.setSourceRectHint(android.graphics.Rect(left, top, left + side, top + side))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun syncPipAutoEnter(liveCallActive: Boolean) {
        if (BuildConfig.ENABLE_SCREEN_CONTROL) return
        val allowAutoEnter = liveCallActive && shouldUseLiveCallPip()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S || isInPictureInPictureMode) {
            runCatching { setPictureInPictureParams(buildLiveCallPipParams(autoEnter = allowAutoEnter)) }
        }
    }

    private fun floatLiveCall() {
        if (!McpState.isInLiveCall.value || isInPictureInPictureMode || isFinishing) return
        if (isOverlayHudAvailable()) {
            OverlayService.start(applicationContext)
            moveTaskToBack(true)
            return
        }
        if (BuildConfig.ENABLE_SCREEN_CONTROL) {
            // Never enter Android's buggy square PiP mode on sideload builds; keep the voice call
            // active cleanly in background and prompt for Display over other apps for the circle.
            android.widget.Toast.makeText(
                this,
                "Call running in background — allow Display over other apps for the floating circle.",
                android.widget.Toast.LENGTH_LONG
            ).show()
            moveTaskToBack(true)
            return
        }
        val entered = runCatching { enterPictureInPictureMode(buildLiveCallPipParams(false)) }.getOrDefault(false)
        if (!entered) android.widget.Toast.makeText(this,
            "Allow picture-in-picture to float the call.", android.widget.Toast.LENGTH_LONG).show()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!BuildConfig.ENABLE_SCREEN_CONTROL &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
            McpState.isInLiveCall.value &&
            shouldUseLiveCallPip()
        ) {
            runCatching { enterPictureInPictureMode(buildLiveCallPipParams(autoEnter = false)) }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (BuildConfig.ENABLE_SCREEN_CONTROL) {
            inPipMode.value = false
            McpState.setInPipMode(false)
            return
        }
        inPipMode.value = isInPictureInPictureMode
        McpState.setInPipMode(isInPictureInPictureMode)
    }

    override fun onStart() {
        super.onStart()
        val decor = window.decorView
        decor.post {
            if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                ai.skydive.agent.holo.JarvisHoloOverlayManager.bindWindow(decor.windowToken)
            }
        }
    }

    override fun onStop() {
        ai.skydive.agent.holo.JarvisHoloOverlayManager.unbindWindow(window.decorView.windowToken)
        super.onStop()
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val type = intent.type.orEmpty()
        if (type.startsWith("text/")) {
            val sharedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            if (sharedText.isNotEmpty()) {
                incomingImage = null
                incomingText = sharedText.take(16_000).dropLastWhile { it.isHighSurrogate() }
            }
        } else if (type.startsWith("image/")) {
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM) as? android.net.Uri
            }
            if (uri?.scheme == "content" && intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0) {
                incomingText = null
                incomingImage = uri
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A delayed lesson intent or a system recreation must never undo an explicit Quit.
        if (ai.skydive.agent.core.JarvisPolicy.asleep(this) &&
            (savedInstanceState != null || intent.action == ai.skydive.agent.education.LessonPresenter.ACTION_SHOW)) {
            finish()
            return
        }
        ai.skydive.agent.automation.MistakeRuleEngine.init(applicationContext)
        ai.skydive.agent.core.JarvisPolicy.wake(this)
        enableEdgeToEdge()
        inPipMode.value = false
        McpState.setInPipMode(false)

        McpState.setMode(AgentPrefs.getMode(applicationContext))
        McpState.setActivePort(AgentPrefs.getPort(applicationContext))
        McpState.setVoiceLanguage(AgentPrefs.getVoiceLanguage(applicationContext))
        McpState.setJarvisCharacter(AgentPrefs.getJarvisCharacter(applicationContext))
        McpState.setColorPalette(AgentPrefs.getColorPalette(applicationContext))
        McpState.setFontPreset(AgentPrefs.getFontPreset(applicationContext))
        SkydiveAccessibilityService.autoSkipAdsEnabled = AgentPrefs.isAutoSkipAdsEnabled(applicationContext)

        // Retain VoiceAssistantEngine + PhoneAgentBackend across rotations and app switches!
        val (sharedBackend, sharedVoice) = VoiceAssistantEngine.getShared(applicationContext)
        backend = sharedBackend
        voiceEngine = sharedVoice

        // Avoid competing with online voice startup for RAM and CPU.
        lifecycleScope.launch(Dispatchers.IO) {
            if (ai.skydive.agent.brain.FastRoute.preferNetwork(applicationContext, ai.skydive.agent.control.OneTaskModelOverride.AUTO)) return@launch
            LocalModelManager.activeReadyModel(applicationContext)?.let { spec ->
                OnDeviceLiteRtBrain.warmUp(applicationContext, spec, AgentPrefs.getOnDeviceBackend(applicationContext))
            }
        }

        checkAutoListenIntent(intent)
        if (savedInstanceState == null) handleIncomingShareIntent(intent)

        setContent {
            var themePref by rememberSaveable { mutableStateOf(AgentPrefs.getThemePreference(applicationContext)) }
            var page by rememberSaveable { mutableStateOf("chat") }
            var onboarded by rememberSaveable { mutableStateOf(Onboarding.done(applicationContext)) }
            var draft by rememberSaveable { mutableStateOf("") }
            var showCall by rememberSaveable { mutableStateOf(true) }

            AzeTheme(themePref) {
                val scope = rememberCoroutineScope()
                val serverRunning by McpState.running.collectAsState()
                val orbState by McpState.orbState.collectAsState()
                val chatMessages by McpState.chatTimeline.collectAsState()
                val pendingConfirmation by McpState.pendingConfirmation.collectAsState()
                val listenSignal by autoListenTrigger.collectAsState()
                val isInPip by inPipMode.collectAsState()
                val isInLiveCall by McpState.isInLiveCall.collectAsState()
                val pipMuted by McpState.callMuted.collectAsState()
                val autoRevision by McpState.automationRevision.collectAsState()
                LaunchedEffect(isInLiveCall, pipMuted, isInPip, autoRevision) { syncPipAutoEnter(isInLiveCall) }
                LaunchedEffect(isInLiveCall) { if (isInLiveCall) showCall = true }

                val agentConnected by McpState.agentConnected.collectAsState()
                LaunchedEffect(agentConnected) {
                    if (agentConnected) AgentPrefs.setMcpPairedOnce(applicationContext, true)
                }

                // Keep the status bar readable when the app theme differs from the phone's.
                val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
                SideEffect {
                    androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
                }

                var permissions by remember { mutableStateOf(PermissionChecker.checkAll(applicationContext)) }
                var userStoppedMcp by rememberSaveable { mutableStateOf(false) }

                fun refreshPermissions() {
                    scope.launch {
                        permissions = withContext(Dispatchers.IO) { PermissionChecker.checkAll(applicationContext) }
                    }
                }

                val a11yLive by McpState.accessibilityConnected.collectAsState()
                LaunchedEffect(a11yLive) { refreshPermissions() }

                fun openScreenControl() {
                    AgentPrefs.setAccessibilityDisclosureAccepted(applicationContext, true)
                    if (!PermissionChecker.isAccessibilityEnabled(applicationContext)) {
                        suspendOverlayForSettings = true
                        PermissionChecker.pauseOverlayForSystemSettings(applicationContext)
                        android.widget.Toast.makeText(
                            this@MainActivity, "Find Aze Screen Control and switch it on",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                    PermissionChecker.openAccessibilitySettings(this@MainActivity)
                }
                fun openAppInfo() = PermissionChecker.openAppInfoSettings(this@MainActivity)
                fun openOverlay() = PermissionChecker.openOverlaySettings(this@MainActivity)

                var pendingVoiceConsent by remember { mutableStateOf(false) }
                var resumeCallAfterGrant by rememberSaveable { mutableStateOf(false) }
                val callPermission = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    val requested = resumeCallAfterGrant
                    resumeCallAfterGrant = false
                    refreshPermissions()
                    if (granted && requested && AgentPrefs.isAiConsentAccepted(applicationContext)) {
                        voiceEngine.startLiveCall()
                    }
                }

                fun beginCall() {
                    ai.skydive.agent.core.JarvisPolicy.wake(this@MainActivity)
                    showCall = true
                    if (!AgentPrefs.isAiConsentAccepted(applicationContext)) {
                        pendingVoiceConsent = true
                    } else if (ContextCompat.checkSelfPermission(applicationContext,
                            Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        voiceEngine.startLiveCall()
                    } else {
                        resumeCallAfterGrant = true
                        callPermission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }

                // A tile or floating-button tap still respects first-run setup and consent.
                LaunchedEffect(listenSignal) {
                    if (listenSignal > 0 && onboarded && !isInLiveCall) beginCall()
                }

                LaunchedEffect(serverRunning, userStoppedMcp) {
                    if (serverRunning && !userStoppedMcp) startOverlayIfAllowed()
                }

                LaunchedEffect(pendingConfirmation?.id) {
                    pendingConfirmation?.spokenPrompt?.takeIf { it.isNotBlank() }?.let { prompt ->
                        voiceEngine.speak(prompt, fastLocal = true)
                    }
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_START -> {
                                if (ai.skydive.agent.core.JarvisPolicy.sleeping) return@LifecycleEventObserver
                                McpState.setAppInForeground(true)
                            }
                            Lifecycle.Event.ON_RESUME -> {
                                if (ai.skydive.agent.core.JarvisPolicy.sleeping) return@LifecycleEventObserver
                                McpState.setAppInForeground(true)
                                val (freshBackend, freshVoice) = VoiceAssistantEngine.getShared(applicationContext)
                                backend = freshBackend
                                voiceEngine = freshVoice
                                suspendOverlayForSettings = false
                                refreshPermissions()
                                syncPipAutoEnter(McpState.isInLiveCall.value)
                                if (!userStoppedMcp && !McpState.running.value &&
                                    (BuildConfig.ENABLE_SCREEN_CONTROL || AgentPrefs.isMcpPairedOnce(applicationContext))) {
                                    McpService.start(applicationContext)
                                }
                                if (McpState.running.value) startOverlayIfAllowed()
                            }
                            Lifecycle.Event.ON_STOP -> McpState.setAppInForeground(false)
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        McpState.setAppInForeground(false)
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                fun executeCommand(text: String, speakReply: Boolean) {
                    val trimmed = text.trim()
                    if (trimmed.isEmpty()) return
                    scope.launch(Dispatchers.IO) {
                        ai.skydive.agent.brain.JarvisCommandRouter.handle(
                            context = applicationContext,
                            backend = backend,
                            rawText = trimmed,
                            source = if (speakReply) "voice" else "chat",
                            callbacks = object : ai.skydive.agent.brain.JarvisCommandRouter.Callbacks {
                                override val speakReply: Boolean = speakReply
                                override fun onBargeIn() = voiceEngine.bargeIn()
                                override fun onSpeak(text: String, fastLocal: Boolean) = voiceEngine.speak(text, fastLocal = fastLocal)
                                override fun onEnqueueSpeak(text: String, fastLocal: Boolean) = voiceEngine.enqueueSpeak(text, fastLocal = fastLocal)
                                override fun onStateUpdated() = refreshPermissions()
                            }
                        )
                    }
                }

                fun copyToClipboard(label: String, text: String) {
                    if (text.isBlank()) return
                    val clip = ClipData.newPlainText(label, text)
                    clip.description.extras = android.os.PersistableBundle().apply {
                        putBoolean("android.content.extra.IS_SENSITIVE", true)
                    }
                    (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
                    android.widget.Toast.makeText(this@MainActivity, "Copied", android.widget.Toast.LENGTH_SHORT).show()
                }

                fun quickAction(run: () -> String) {
                    scope.launch(Dispatchers.IO) {
                        val message = runCatching(run).getOrDefault("That didn't work.")
                        withContext(Dispatchers.Main) {
                            android.widget.Toast.makeText(this@MainActivity, message, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                fun readScreen() = quickAction {
                    val result = ImageToolsHub.extractScreenText(applicationContext, script = "auto")
                    if (result.ok && result.text.isNotBlank()) {
                        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                            .setPrimaryClip(ClipData.newPlainText("Aze screen text", result.text))
                        "Screen text copied"
                    } else if (!PermissionChecker.isAccessibilityEnabled(applicationContext)) {
                        "Turn on Screen control first"
                    } else {
                        "No readable text on screen"
                    }
                }

                fun confirm(conf: PendingConfirmation) {
                    if (!McpState.consumeConfirmation(conf)) return
                    scope.launch(Dispatchers.IO) {
                        val res = backend.call(conf.toolName, conf.confirmedArgs)
                        val reply = res.payload["detail"]?.jsonPrimitive?.contentOrNull
                            ?: res.payload["error"]?.jsonPrimitive?.contentOrNull
                            ?: if (res.isError) "Couldn't complete that right now." else "Done!"
                        ActivityJournal.record(applicationContext, "confirmed_action", reply)
                        McpState.sendAgentReply(reply, speak = true)
                    }
                }

                if (isInPip && !BuildConfig.ENABLE_SCREEN_CONTROL) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), Alignment.Center) {
                        VoiceCircle(Modifier.size(72.dp))
                    }
                    return@AzeTheme
                }

                val back = { page = "chat" }
                val toSettings = { page = "settings" }
                if (!onboarded) {
                    AzeOnboarding(
                        permissions = permissions,
                        onRefresh = ::refreshPermissions,
                        onScreenControl = ::openScreenControl,
                        onOverlay = ::openOverlay,
                        onAppInfo = ::openAppInfo,
                        onFinish = {
                            Onboarding.finish(applicationContext)
                            McpState.notifyPrefsUpdated()
                            startOverlayIfAllowed()
                            onboarded = true
                        }
                    )
                } else if (isInLiveCall && showCall) {
                    AzeCall(
                        onMute = { voiceEngine.toggleCallMute() },
                        onInterrupt = { voiceEngine.interruptCallSpeech() },
                        onMinimise = { showCall = false; floatLiveCall() },
                        onEnd = { voiceEngine.endLiveCall() }
                    )
                } else when (page) {
                    "settings" -> AzeSettings(back) { page = it }
                    "ai" -> ModelPage(toSettings)
                    "connectors" -> AzeConnectorsPage(back)
                    "permissions" -> AzePage("Permissions", toSettings) {
                        val runtime = rememberLauncherForActivityResult(
                            ActivityResultContracts.RequestMultiplePermissions()
                        ) { result ->
                            refreshPermissions()
                            if (result.values.any { !it }) openAppInfo()
                        }
                        PermissionList(
                            permissions,
                            onMicAndNotifications = {
                                val wanted = mutableListOf(Manifest.permission.RECORD_AUDIO)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    wanted.add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                runtime.launch(wanted.toTypedArray())
                            },
                            onScreenControl = ::openScreenControl,
                            onOverlay = ::openOverlay,
                            onAppInfo = ::openAppInfo
                        )
                    }
                    "phone" -> PhonePage(toSettings)
                    "routines" -> RoutinesPage(back) { id ->
                        quickAction {
                            MacroHub.runMacro(applicationContext, backend, id)
                            "Routine finished"
                        }
                    }
                    "voice" -> VoicePage(
                        toSettings,
                        onLanguage = { pref ->
                            McpState.setVoiceLanguage(pref)
                            AgentPrefs.setVoiceLanguage(applicationContext, pref)
                            voiceEngine.onVoiceLanguageChanged()
                        },
                        onTest = { voiceEngine.speak("Hello, I am Aze.") }
                    )
                    "memory" -> MemoryPage(toSettings)
                    "profile" -> ProfilePage(toSettings)
                    "look" -> LookPage(themePref, toSettings) { next ->
                        themePref = next
                        AgentPrefs.setThemePreference(applicationContext, next)
                    }
                    "link" -> LinkPage(
                        toSettings,
                        onToggle = {
                            if (serverRunning) {
                                userStoppedMcp = true
                                McpService.stop(applicationContext)
                            } else {
                                userStoppedMcp = false
                                McpService.start(applicationContext)
                                startOverlayIfAllowed()
                            }
                        },
                        onCopyPrompt = {
                            copyToClipboard("Aze connect prompt", AgentPrefs.connectPrompt(
                                applicationContext, AgentPrefs.jsonConfig(applicationContext)))
                        },
                        onCopyConfig = { copyToClipboard("Aze setup", AgentPrefs.jsonConfig(applicationContext)) },
                        onCopyScript = {
                            copyToClipboard("Aze pairing script",
                                AntiGemBridgeHelper.oneTapPairAllAgentsScript(applicationContext))
                        },
                        onNewToken = {
                            AgentPrefs.rotateToken(applicationContext)
                            McpState.notifyTokenRotated()
                            McpService.restart(applicationContext)
                        }
                    )
                    "history" -> HistoryPage(toSettings)
                    else -> AzeHome(
                        messages = chatMessages,
                        thinking = orbState == VoiceOrbState.THINKING,
                        draft = draft,
                        onDraftChange = { draft = it },
                        onSend = { text -> draft = ""; executeCommand(text, speakReply = false) },
                        onNewChat = { McpState.clearChatTimeline() },
                        onCall = ::beginCall,
                        onReadAloud = { voiceEngine.speak(it.take(2_000)) },
                        onReadScreen = ::readScreen,
                        onFlashlight = {
                            quickAction { SystemSettingsHub.setFlashlight(applicationContext, null).detail }
                        },
                        onOpen = { page = it }
                    )
                }

                ConnectorApprovalDialog()

                if (pendingVoiceConsent) {
                    AiPrivacyConsentDialog(
                        onAccept = {
                            AgentPrefs.setAiConsentAccepted(applicationContext, true)
                            pendingVoiceConsent = false
                            beginCall()
                        },
                        onDismiss = { pendingVoiceConsent = false }
                    )
                }

                pendingConfirmation?.let { conf ->
                    AlertDialog(
                        onDismissRequest = { McpState.clearConfirmation() },
                        title = { Text(conf.title) },
                        text = { Text(conf.detail) },
                        confirmButton = { TextButton(onClick = { confirm(conf) }) { Text(conf.confirmLabel) } },
                        dismissButton = {
                            TextButton(onClick = {
                                McpState.clearConfirmation()
                                McpState.setCaption("Cancelled. Nothing was sent or changed.")
                            }) { Text("Cancel") }
                        }
                    )
                }

                val sharedText = incomingText
                val sharedPhoto = incomingImage
                if (onboarded && (sharedText != null || sharedPhoto != null)) {
                    fun clearShare() {
                        incomingImage = null
                        incomingText = null
                    }
                    var highlights by remember(sharedText) { mutableStateOf<String?>(null) }
                    LaunchedEffect(sharedText) {
                        if (sharedText != null) highlights = withContext(Dispatchers.Default) {
                            ai.skydive.agent.brain.SharedTextSummary.summarize(sharedText)
                        }
                    }
                    AlertDialog(
                        onDismissRequest = ::clearShare,
                        title = { Text(if (sharedText != null) "Key sentences (on this phone)" else "Shared photo") },
                        text = {
                            SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                                Text(
                                    if (sharedText != null) highlights ?: "Reading shared text…"
                                    else "Read the text in this photo?"
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                if (sharedPhoto != null) {
                                    scope.launch {
                                        val text = withContext(Dispatchers.IO) {
                                            runCatching {
                                                ImageToolsHub.extractText(applicationContext, sharedPhoto.toString()).text.trim()
                                            }.getOrDefault("")
                                        }
                                        draft = text.take(4_000)
                                        page = "chat"
                                    }
                                }
                                clearShare()
                            }) { Text(if (sharedPhoto != null) "Read text" else "Done") }
                        },
                        dismissButton = {
                            if (sharedPhoto != null) TextButton(onClick = ::clearShare) { Text("Cancel") }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == ai.skydive.agent.education.LessonPresenter.ACTION_SHOW &&
            ai.skydive.agent.core.JarvisPolicy.asleep(this)) return
        ai.skydive.agent.core.JarvisPolicy.wake(this)
        setIntent(intent)
        checkAutoListenIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun checkAutoListenIntent(intent: Intent?) {
        if (VoiceLaunch.consume(intent)) {
            autoListenTrigger.value = autoListenTrigger.value + 1
        }
    }

    override fun onDestroy() {
        // Do NOT destroy VoiceAssistantEngine on rotation or while an active JARVIS voice session is running!
        if (::voiceEngine.isInitialized && !ai.skydive.agent.core.JarvisPolicy.sleeping && !isChangingConfigurations && isFinishing && !voiceEngine.isContinuousSessionActive() && !McpState.isInLiveCall.value) {
            voiceEngine.bargeIn()
        }
        super.onDestroy()
    }
}
