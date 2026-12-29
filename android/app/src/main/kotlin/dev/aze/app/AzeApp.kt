package dev.aze.app

import android.app.ActivityManager
import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import dev.aze.cognition.Brain
import dev.aze.cognition.BrainEvent
import dev.aze.cognition.describe
import dev.aze.memory.PersistentMemory
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Line(val speaker: String, val text: String)

data class UiState(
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
    private val modelFile by lazy { File(filesDir, "models/model.litertlm") }
    private val memoryFile by lazy { File(filesDir, "memory.bin") }
    private val prefs by lazy { getSharedPreferences("aze", MODE_PRIVATE) }

    val hasModel: Boolean get() = modelFile.exists()
    var useGpu: Boolean
        get() = prefs.getBoolean("gpu", false)
        private set(value) { prefs.edit().putBoolean("gpu", value).apply() }

    override fun onCreate() {
        super.onCreate()
        openMemory()
        if (memory != null && hasModel) loadModel()
    }

    private fun openMemory() {
        try {
            val opened = PersistentMemory(memoryFile, memoryKey())
            memory = opened
            state.update { s ->
                s.copy(
                    lines = opened.episodes().takeLast(50).map { Line(if (it.fromUser) "You" else "Aze", it.text) },
                    status = if (hasModel) "" else "No model yet. Tap Model.",
                )
            }
        } catch (e: Exception) {
            state.update { it.copy(status = "Memory could not be read: ${e.message}. Tap Memory.") }
        }
    }

    /** Keeps the unreadable file for later inspection and starts with an empty memory. */
    fun setMemoryAside() {
        memoryFile.renameTo(File(filesDir, "memory.unreadable.${System.currentTimeMillis()}"))
        openMemory()
        if (hasModel && model == null) loadModel()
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
        val start = System.currentTimeMillis()
        model = withContext(Dispatchers.Default) {
            model?.close()
            model = null
            LiteRtModel(modelFile.path, gpu, cacheDir.path)
        }
        val seconds = (System.currentTimeMillis() - start) / 1000.0
        return "Ready on ${if (gpu) "GPU" else "CPU"} (loaded in %.1f s)".format(seconds)
    }

    fun loadModel() = job("Loading model…") { open() }

    fun switchGpu() {
        if (state.value.busy) return
        useGpu = !useGpu
        if (hasModel) loadModel()
    }

    fun importModel(uri: Uri) = job("Copying model…") {
        val hash = withContext(Dispatchers.IO) { copyModel(uri) }
        model?.close()
        model = null
        open() + "\nModel SHA-256: $hash"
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
            check(part.renameTo(modelFile)) { "could not save the model" }
        } finally {
            part.delete()
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun send(message: String) {
        val engine = model
        val store = memory
        if (engine == null || store == null || state.value.busy) return
        state.update { it.copy(lines = it.lines + Line("You", message) + Line("Aze", "")) }
        job("Thinking…") {
            val start = System.currentTimeMillis()
            var first = 0L
            var pieces = 0
            var notes = ""
            val reply = StringBuilder()
            withContext(Dispatchers.Default) {
                Brain(store, engine).respond(message).collect { event ->
                    when (event) {
                        is BrainEvent.Learned ->
                            notes += "Remembered " + event.claims.joinToString {
                                val who = if (it.subject == "user") "" else "${it.subject} "
                                "$who${it.predicate.replace('_', ' ')}: ${it.value}"
                            }
                        is BrainEvent.Connected ->
                            notes += "\nConnected: " + event.chains.joinToString("; ")
                        is BrainEvent.Piece -> {
                            if (first == 0L) first = System.currentTimeMillis()
                            pieces++
                            reply.append(event.text)
                            val text = reply.toString()
                            state.update { it.copy(lines = it.lines.dropLast(1) + Line("Aze", text)) }
                        }
                    }
                }
            }
            val wait = (first - start).coerceAtLeast(0) / 1000.0
            val rate = pieces * 1000.0 / (System.currentTimeMillis() - first).coerceAtLeast(1)
            listOf(notes, "First words in %.1f s, about %.0f pieces/s".format(wait, rate))
                .filter { it.isNotEmpty() }
                .joinToString("\n")
        }
    }

    /** Call after facts or history are removed or replaced. */
    fun refresh(status: String) {
        val store = memory ?: return
        state.update { s ->
            s.copy(
                lines = store.episodes().takeLast(50).map { Line(if (it.fromUser) "You" else "Aze", it.text) },
                status = status,
            )
        }
    }

    fun facts(): List<Pair<String, String>> = memory?.facts().orEmpty().map { it.id to describe(it) }

    fun deviceAdvice(): String {
        val info = ActivityManager.MemoryInfo()
        getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        val gigabytes = info.totalMem / 1e9
        val advice = when {
            gigabytes < 5.5 -> "This phone is likely too small for Gemma 4. It may fail to load."
            gigabytes < 11 -> "Use gemma-4-E2B-it.litertlm."
            else -> "Start with gemma-4-E2B-it.litertlm; E4B is stronger but larger and slower."
        }
        return "Usable RAM: %.1f GB. %s".format(gigabytes, advice)
    }
}
