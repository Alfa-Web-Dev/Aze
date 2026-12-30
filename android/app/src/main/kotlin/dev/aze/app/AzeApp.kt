package dev.aze.app

import android.app.ActivityManager
import android.app.Application
import android.content.Intent
import android.widget.Toast
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import dev.aze.cognition.Brain
import dev.aze.cognition.BrainEvent
import dev.aze.cognition.CommandParser
import dev.aze.cognition.Lookup
import dev.aze.cognition.Research
import dev.aze.cognition.ScreenPlanner
import dev.aze.cognition.Source
import dev.aze.cognition.describe
import dev.aze.memory.Episode
import dev.aze.memory.PersistentMemory
import dev.aze.model.CatalogModel
import dev.aze.model.ModelCatalog
import dev.aze.policy.PolicyEngine
import dev.aze.tools.Outcome
import dev.aze.tools.ToolExecutor
import dev.aze.types.ActionRequest
import dev.aze.types.Origin
import dev.aze.types.Sensitivity
import dev.aze.types.Value
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Line(val fromUser: Boolean, val text: String)

data class UiState(
    val chatId: String = "",
    val lines: List<Line> = emptyList(),
    val status: String = "",
    val busy: Boolean = false,
)

/** Holds the model, the memory and the conversation so they survive screen changes. */
class AzeApp : Application() {
    val state = MutableStateFlow(UiState())
    var memory: PersistentMemory? = null
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var model: LiteRtModel? = null
    private var speech: TextToSpeech? = null
    val models by lazy { ModelStore(this) }
    private val memoryFile by lazy { File(filesDir, "memory.bin") }
    private val prefs by lazy { getSharedPreferences("aze", MODE_PRIVATE) }

    private val actions by lazy {
        val phone = PhoneActions(this)
        val policy = PolicyEngine({ if (phoneActions) phone.tools.keys else emptySet() })
        // Nothing here needs a confirmation dialog; if policy ever asks for one, the action is refused.
        ToolExecutor(policy, { _, _ -> false }, phone.tools)
    }

    private val secrets by lazy { SecretStore(prefs) }
    private val web by lazy { WebResearch { searchKey } }

    var searchKey: String
        get() = secrets.get("search_key")
        set(value) = secrets.set("search_key", value)

    // Outbound requests carrying anything personal would need confirmation, which is always refused here.
    private val research by lazy {
        ToolExecutor(PolicyEngine({ emptySet() }), { _, _ -> false }, mapOf("web.read" to web.tool))
    }

    var internetResearch: Boolean
        get() = prefs.getBoolean("internet", true)
        set(value) { prefs.edit().putBoolean("internet", value).apply() }

    /** Id of the catalog model in use, or "imported" for a file the user picked. */
    var activeModel: String
        get() = prefs.getString("model", "imported").orEmpty()
        private set(value) { prefs.edit().putString("model", value).apply() }

    private fun modelFile(): File? {
        val chosen = ModelCatalog.models.firstOrNull { it.id == activeModel }
        return (if (chosen != null) models.file(chosen) else models.imported)?.takeIf { it.exists() }
    }

    val hasModel: Boolean get() = modelFile() != null
    val useGpu: Boolean get() = prefs.getBoolean("gpu", false)

    var phoneActions: Boolean
        get() = prefs.getBoolean("actions", true)
        set(value) { prefs.edit().putBoolean("actions", value).apply() }

    var floatingButton: Boolean
        get() = prefs.getBoolean("bubble", true)
        set(value) {
            prefs.edit().putBoolean("bubble", value).apply()
            AzeAccessService.instance?.syncBubble()
        }

    @Volatile
    var taskRunning = false
        private set

    @Volatile
    private var stopRequested = false

    fun stopTask() { stopRequested = true }

    /**
     * Handles a message as a command for the screen, if it is one. [spoken] is true for the
     * floating button, where a plain instruction is a task; in chat that needs "phone pe …".
     */
    fun screenRequest(message: String, spoken: Boolean): Boolean {
        val store = memory ?: return false
        if (!phoneActions || state.value.busy) return false
        val direct = ScreenPlanner.direct(message)
        // Commands with their own safe route ("open youtube", "torch on karo") keep using it.
        if (direct == null && CommandParser.parse(message) != null) return false
        val goal = if (direct == null) ScreenPlanner.goal(message, spoken) ?: return false else null
        val chat = state.value.chatId
        state.update { it.copy(lines = it.lines + Line(true, message)) }

        fun finish(result: String) {
            val now = System.currentTimeMillis()
            store.record(Episode(UUID.randomUUID().toString(), true, message, now, chat))
            store.record(Episode(UUID.randomUUID().toString(), false, result, now, chat))
            state.update { it.copy(lines = it.lines + Line(false, result)) }
            Toast.makeText(this, result, Toast.LENGTH_LONG).show()
            if (speakReplies) speak(result)
        }

        val service = AzeAccessService.instance
        val engine = model
        if (service == null) {
            finish("Screen control band hai. Settings > Screen control se chalu karein.")
        } else if (goal != null && engine == null) {
            finish("Kai step wale kaam ke liye pehle model download karein.")
        } else {
            stopRequested = false
            taskRunning = true
            service.syncBubble()
            job("Phone pe kaam ho raha hai… ■ se rokein") {
                try {
                    val result = withContext(Dispatchers.Default) {
                        // Time for the speech dialog to close, so the app underneath is what gets read.
                        Thread.sleep(700)
                        val control = ScreenControl(service, actions, { stopRequested }) { step ->
                            state.update { it.copy(status = step) }
                        }
                        if (direct != null) control.direct(direct) else control.goal(goal!!, engine!!)
                    }
                    finish(result)
                } finally {
                    taskRunning = false
                    service.syncBubble()
                }
                ""
            }
        }
        return true
    }

    var speakReplies: Boolean
        get() = prefs.getBoolean("speak", false)
        set(value) {
            prefs.edit().putBoolean("speak", value).apply()
            if (value) startSpeech() else speech?.stop()
        }

    var instructions: String
        get() = prefs.getString("instructions", "").orEmpty()
        set(value) { prefs.edit().putString("instructions", value).apply() }

    override fun onCreate() {
        super.onCreate()
        openMemory()
        if (speakReplies) startSpeech()
        // A download may have finished while Aze was closed.
        val arrived = ModelCatalog.models.firstOrNull { models.state(it).kind == ModelState.Kind.DOWNLOADED }
        if (memory != null && arrived != null) installModel(arrived)
        else if (memory != null && hasModel) loadModel()
    }

    private fun startSpeech() {
        if (speech == null) speech = TextToSpeech(this) {}
    }

    private fun openMemory() {
        try {
            memory = PersistentMemory(memoryFile, memoryKey())
            openChat(memory?.episodes()?.lastOrNull()?.chatId ?: UUID.randomUUID().toString())
        } catch (e: Exception) {
            state.update { it.copy(status = "Memory could not be read: ${e.message}. Open Settings.") }
        }
    }

    /** Keeps the unreadable file for later inspection and starts with an empty memory. */
    fun setMemoryAside() {
        memoryFile.renameTo(File(filesDir, "memory.unreadable.${System.currentTimeMillis()}"))
        openMemory()
        refresh("")
        if (hasModel && model == null) loadModel()
    }

    private fun linesOf(chatId: String) =
        memory?.episodes().orEmpty().filter { it.chatId == chatId }.map { Line(it.fromUser, it.text) }

    fun openChat(chatId: String) {
        if (state.value.busy) return
        speech?.stop()
        state.update { it.copy(chatId = chatId, lines = linesOf(chatId), status = "") }
    }

    fun newChat() = openChat(UUID.randomUUID().toString())

    /** Chat ids with a title taken from the first message, most recently used first. */
    fun chats(): List<Pair<String, String>> {
        val all = memory?.episodes().orEmpty()
        val titles = all.filter { it.fromUser }.groupBy { it.chatId }.mapValues { it.value.first().text.take(40) }
        return all.asReversed().map { it.chatId }.distinct().map { it to (titles[it] ?: "Chat") }
    }

    fun deleteChat(chatId: String) {
        if (state.value.busy) return
        memory?.deleteChat(chatId)
        if (chatId == state.value.chatId) newChat()
    }

    /** One long job at a time: loading, importing or replying. */
    private fun job(status: String, block: suspend () -> String) {
        if (state.value.busy) return
        state.update { it.copy(busy = true, status = status) }
        scope.launch {
            val result = try {
                block()
            } catch (e: Throwable) {
                "Failed: ${e.message ?: e.javaClass.simpleName}"
            }
            state.update { it.copy(busy = false, status = result) }
        }
    }

    private suspend fun open(): String {
        val gpu = useGpu
        val path = checkNotNull(modelFile()) { "no model installed" }.path
        model = withContext(Dispatchers.Default) {
            model?.close()
            model = null
            LiteRtModel(path, gpu, cacheDir.path)
        }
        return ""
    }

    fun loadModel() = job("Model load ho raha hai…") { open() }

    fun setGpu(value: Boolean) {
        if (state.value.busy || value == useGpu) return
        prefs.edit().putBoolean("gpu", value).apply()
        if (hasModel) loadModel()
    }

    fun importModel(uri: Uri) = job("Model copy ho raha hai…") {
        val hash = withContext(Dispatchers.IO) { copyModel(uri) }
        model?.close()
        model = null
        activeModel = "imported"
        open()
        "Model ready. SHA-256: $hash"
    }

    /** Verifies a finished download and starts using it. */
    fun installModel(chosen: CatalogModel) = job("${chosen.name} check ho raha hai…") {
        withContext(Dispatchers.IO) { models.install(chosen) }
        activeModel = chosen.id
        open()
        "${chosen.name} ready"
    }

    fun useModel(id: String) {
        if (state.value.busy) return
        activeModel = id
        if (hasModel) loadModel()
    }

    fun deleteModel(chosen: CatalogModel) {
        if (state.value.busy) return
        if (activeModel == chosen.id) {
            model?.close()
            model = null
            activeModel = "imported"
        }
        models.delete(chosen)
        if (model == null && hasModel) loadModel()
    }

    private fun copyModel(uri: Uri): String {
        var name = ""
        var size = 0L
        contentResolver.query(uri, null, null, null, null)?.use {
            if (it.moveToFirst()) {
                name = it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
                size = it.getLong(it.getColumnIndexOrThrow(OpenableColumns.SIZE))
            }
        }
        require(name.endsWith(".litertlm")) { "choose a file ending in .litertlm" }
        val part = File(filesDir, "models/model.part")
        part.parentFile?.mkdirs()
        require(filesDir.usableSpace > size) { "not enough free storage for a second copy of the model" }
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            contentResolver.openInputStream(uri)!!.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(1 shl 20)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                    }
                }
            }
            check(part.renameTo(models.imported)) { "could not save the model" }
        } finally {
            part.delete()
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** [searchWeb] is the search switch next to the message box. */
    fun send(message: String, searchWeb: Boolean = false) {
        val store = memory ?: return
        if (state.value.busy) return
        if (!searchWeb && screenRequest(message, spoken = false)) return
        val chat = state.value.chatId
        speech?.stop()
        state.update { it.copy(lines = it.lines + Line(true, message)) }

        var command = if (phoneActions && !searchWeb) CommandParser.parse(message) else null
        // With a search key, "search for …" is answered here instead of opening the browser.
        var chosen = searchWeb
        if (command?.action == "web.search" && command.arguments["site"]?.text == "google" &&
            internetResearch && searchKey.isNotEmpty()
        ) {
            command = null
            chosen = true
        }
        if (command != null) {
            run(store, chat, message, command)
            return
        }
        val lookup = if (internetResearch) {
            Research.plan(message, store.facts().filter { it.subject == "user" }, chosen)
        } else {
            null
        }
        val engine = model
        if (engine == null && lookup == null) {
            val hint = "Baat karne ke liye pehle Settings me model download karein. Phone commands abhi bhi chalenge."
            state.update { it.copy(lines = it.lines + Line(false, hint)) }
            return
        }
        state.update { it.copy(lines = it.lines + Line(false, "…")) }
        job(if (lookup != null) "Net pe dhoondh raha hoon…" else "") {
            var sources = emptyList<Source>()
            var offline = ""
            if (lookup != null) {
                val found = withContext(Dispatchers.IO) { search(lookup) }
                sources = found.first
                offline = found.second
                state.update { it.copy(status = offline) }
            }
            val links = if (sources.isEmpty()) "" else
                "\n\nSources:\n" + sources.joinToString("\n") { "• ${it.title}\n${it.url}" }

            var notes = offline
            val reply = StringBuilder()
            if (engine == null) {
                reply.append(
                    if (sources.isEmpty()) "Net se jawab nahi mila, aur offline jawab ke liye model chahiye."
                    else sources.joinToString("\n\n") { "${it.title}: ${it.snippet}" },
                )
                val now = System.currentTimeMillis()
                store.record(Episode(UUID.randomUUID().toString(), true, message, now, chat))
                store.record(Episode(UUID.randomUUID().toString(), false, reply.toString() + links, now, chat))
            } else {
                val persona = "You are Aze, a friendly and concise personal assistant. $instructions"
                withContext(Dispatchers.Default) {
                    Brain(store, engine, persona).respond(message, chat, sources).collect { event ->
                        when (event) {
                            is BrainEvent.Learned ->
                                notes += "\nYaad rakha: " + event.claims.joinToString {
                                    val who = if (it.subject == "user") "" else "${it.subject} "
                                    "$who${it.predicate.replace('_', ' ')}: ${it.value}"
                                }
                            is BrainEvent.Connected ->
                                notes += "\nJoda: " + event.chains.joinToString("; ")
                            is BrainEvent.Piece -> {
                                reply.append(event.text)
                                val text = reply.toString()
                                state.update { it.copy(lines = it.lines.dropLast(1) + Line(false, text)) }
                            }
                        }
                    }
                }
            }
            // Links are shown now; they are not read aloud.
            val shown = reply.toString() + links
            state.update { it.copy(lines = it.lines.dropLast(1) + Line(false, shown)) }
            if (speakReplies) speak(reply.toString())
            notes.trim()
        }
    }

    /** Returns what was found and, if something went wrong, a note saying what. */
    private fun search(lookup: Lookup): Pair<List<Source>, String> {
        var problem = ""
        if (searchKey.isNotEmpty()) {
            try {
                val found = web.parse(fetch(if (lookup.link) "page" else "web", lookup.query))
                if (found.isNotEmpty()) return found to ""
            } catch (e: Exception) {
                problem = "Web search nahi chala (${e.message}). "
            }
        } else if (lookup.link) {
            return emptyList<Source>() to "Link padhne ke liye Settings me search key daalein."
        }
        // Without a key, or when search fails, the two free sources still work.
        if (!lookup.link) {
            try {
                val language = if (lookup.query.any { it in '\u0900'..'\u097F' }) "hi" else "en"
                val source = if (lookup.news) "news" else language
                val reply = fetch(source, lookup.query)
                val found = if (lookup.news) Research.parseNews(reply) else Research.parseWikipedia(reply, language)
                if (found.isNotEmpty()) return found to problem.trim()
            } catch (e: Exception) {
                return emptyList<Source>() to problem + "Net se nahi mil paya; apne data se jawab."
            }
        }
        return emptyList<Source>() to problem + "Net pe kuch nahi mila; apne data se jawab."
    }

    private fun fetch(source: String, query: String): String {
        val request = ActionRequest(
            "web.read",
            mapOf(
                "source" to Value(source, Origin.USER, Sensitivity.PUBLIC),
                "query" to Value(query, Origin.USER, Sensitivity.PUBLIC),
            ),
        )
        return when (val outcome = research.execute(request)) {
            is Outcome.Done -> outcome.result
            is Outcome.Refused -> error(outcome.reason)
        }
    }

    private fun run(store: PersistentMemory, chat: String, message: String, command: ActionRequest) {
        val result = try {
            when (val outcome = actions.execute(command)) {
                is Outcome.Done -> outcome.result
                is Outcome.Refused -> "Nahi kar sakta: ${outcome.reason}"
            }
        } catch (e: Exception) {
            // Typically no installed app can handle the request.
            "Ye nahi ho paya: ${e.message ?: e.javaClass.simpleName}"
        }
        val now = System.currentTimeMillis()
        store.record(Episode(UUID.randomUUID().toString(), true, message, now, chat))
        store.record(Episode(UUID.randomUUID().toString(), false, result, now, chat))
        state.update { it.copy(lines = it.lines + Line(false, result), status = "") }
        if (speakReplies) speak(result)
    }

    private fun speak(text: String) {
        speech?.speak(text.take(3900), TextToSpeech.QUEUE_FLUSH, null, "reply")
    }

    /** Call after facts or history are removed or replaced. */
    fun refresh(status: String) {
        state.update { it.copy(lines = linesOf(it.chatId), status = status) }
    }

    fun facts(): List<Pair<String, String>> = memory?.facts().orEmpty().map { it.id to describe(it) }

    fun deviceAdvice(): String {
        val info = ActivityManager.MemoryInfo()
        getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        val gigabytes = info.totalMem / 1e9
        val advice = when {
            gigabytes < 5.5 -> "Ye phone Gemma 4 ke liye shayad chhota hai; load fail ho sakta hai."
            gigabytes < 11 -> "gemma-4-E2B-it.litertlm use karein."
            else -> "gemma-4-E2B-it.litertlm se shuru karein; E4B behtar hai par bada aur dheema."
        }
        return "Usable RAM: %.1f GB. %s".format(gigabytes, advice)
    }
}
