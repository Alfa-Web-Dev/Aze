package dev.aze.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import dev.aze.model.CatalogModel
import dev.aze.model.ModelCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Settings in titled sections. */
class SettingsActivity : Activity() {
    private val app get() = application as AzeApp
    private var scope: CoroutineScope? = null
    private lateinit var status: TextView
    private lateinit var list: LinearLayout
    private val modelRows = mutableMapOf<String, TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), dp(24))
        }
        status = label("", 12f, R.color.subtext).apply {
            setPadding(dp(20), dp(4), dp(20), dp(4))
            setTextIsSelectable(true)
        }
        val top = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            addView(iconButton(R.drawable.ic_back, "Back") { finish() }, LinearLayout.LayoutParams(dp(48), dp(48)))
            addView(label("Settings", 19f).apply { setPadding(dp(8), 0, 0, 0) })
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(top)
            addView(status)
            addView(ScrollView(context).apply { addView(list) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            padForSystemBars()
        }
        setContentView(page)
        build()
    }

    private fun build() {
        list.removeAllViews()

        section("Models")
        modelRows.clear()
        ModelCatalog.models.forEach { model ->
            val content = texts(model.name, describe(model))
            modelRows[model.id] = content.getChildAt(1) as TextView
            content.setOnClickListener { if (!app.state.value.busy) tapped(model) }
            card(content)
        }
        item(
            "Import model file",
            if (app.activeModel == "imported" && app.hasModel) "In use" else "Use a .litertlm file from your phone",
        ) { pick(PICK_MODEL) }
        if (app.activeModel != "imported" && app.models.imported.exists()) {
            item("Use imported model", "Switch back to your own file") {
                app.useModel("imported")
                build()
            }
        }
        item("Which model should I use?", app.deviceAdvice()) { message(app.deviceAdvice()) }
        toggle("Use GPU", "Faster, but can crash on some phones", app.useGpu) { app.setGpu(it) }

        section("Personalization")
        item("Custom instructions", app.instructions.ifEmpty { "How should Aze talk to you?" }) { editInstructions() }
        toggle("Speak replies", "Read answers aloud", app.speakReplies) { app.speakReplies = it }

        section("Phone")
        toggle("Phone actions", "Open apps, alarms, timer, torch, drafts, search", app.phoneActions) { app.phoneActions = it }

        item(
            "Screen control",
            if (AzeAccessService.instance != null) "On: Aze can tap, type and scroll for you" else "Off. Tap to set up",
        ) { setUpScreenControl() }
        toggle("Floating button", "Talk to Aze from over any app (needs screen control)", app.floatingButton) {
            app.floatingButton = it
        }

        section("Internet")
        toggle(
            "Internet research",
            "Sends your search words to the web. Memory and chat history are not sent",
            app.internetResearch,
        ) { app.internetResearch = it }
        item(
            "Web search key (Tavily)",
            if (app.searchKey.isEmpty()) "Not set: only Wikipedia and news headlines" else "Saved: full web search",
        ) { editSearchKey() }

        section("Memory and data")
        item("Memory", "See and forget what Aze knows") { showMemory() }
        item("Export backup", "Not encrypted: keep the file private") { export() }
        item("Restore backup", "Replaces current memory and chats") { pick(RESTORE) }
        item("Erase everything", "All facts and chats") {
            confirm("Erase everything Aze remembers? This cannot be undone.") {
                app.memory?.eraseAll()
                app.refresh("Memory erased")
            }
        }

        section("About")
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        item("Aze $version", "Thinks on this phone. Uses the internet for model downloads and research.") {}
    }

    private fun section(title: String) {
        list.addView(label(title, 13f, R.color.subtext).apply { setPadding(dp(4), dp(20), 0, dp(6)) })
    }

    private fun texts(title: String, detail: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(label(title, 16f))
        addView(label(detail, 13f, R.color.subtext))
    }

    private fun card(content: LinearLayout) {
        content.background = rounded(R.color.surface, 14)
        content.setPadding(dp(16), dp(12), dp(16), dp(12))
        list.addView(content, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(6) })
    }

    private fun item(title: String, detail: String, onClick: () -> Unit) {
        val content = texts(title, detail)
        content.setOnClickListener { if (!app.state.value.busy) onClick() }
        card(content)
    }

    private fun toggle(title: String, detail: String, value: Boolean, onChange: (Boolean) -> Unit) {
        val switch = Switch(this).apply {
            isChecked = value
            setOnCheckedChangeListener { _, checked -> onChange(checked) }
        }
        val content = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(texts(title, detail), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(switch)
        }
        card(content)
    }

    private fun editInstructions() {
        val field = EditText(this).apply {
            setText(app.instructions)
            hint = "e.g. Hinglish me chhote jawab do"
            minLines = 3
        }
        AlertDialog.Builder(this)
            .setTitle("Custom instructions")
            .setView(field)
            .setPositiveButton("Save") { _, _ ->
                app.instructions = field.text.toString().trim().take(1000)
                build()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun editSearchKey() {
        val field = EditText(this).apply {
            hint = "tvly-…"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this)
            .setTitle("Web search key")
            .setMessage("Free key: app.tavily.com par account banayein. Khali save karne se key hat jayegi.")
            .setView(field)
            .setPositiveButton("Save") { _, _ ->
                app.searchKey = field.text.toString().trim()
                build()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun describe(model: CatalogModel): String {
        val size = "%.1f GB".format(model.bytes / 1e9)
        val state = app.models.state(model)
        val line = when (state.kind) {
            ModelState.Kind.INSTALLED -> if (app.activeModel == model.id) "✓ In use" else "Downloaded. Tap to use or delete"
            ModelState.Kind.DOWNLOADING -> "Downloading ${state.percent}%. Tap to cancel"
            ModelState.Kind.WAITING -> "Waiting for network (${state.percent}%). Tap to cancel"
            ModelState.Kind.DOWNLOADED -> "Downloaded. Checking…"
            ModelState.Kind.FAILED -> "Download failed. Tap to try again"
            ModelState.Kind.ABSENT -> "Tap to download • $size"
        }
        return "${model.note}\n$line"
    }

    private fun tapped(model: CatalogModel) {
        when (app.models.state(model).kind) {
            ModelState.Kind.INSTALLED -> AlertDialog.Builder(this)
                .setTitle(model.name)
                .setPositiveButton("Use") { _, _ ->
                    app.useModel(model.id)
                    build()
                }
                .setNegativeButton("Delete") { _, _ ->
                    confirm("Delete ${model.name} from this phone?") {
                        app.deleteModel(model)
                        build()
                    }
                }
                .show()
            ModelState.Kind.DOWNLOADING, ModelState.Kind.WAITING -> confirm("Cancel this download?") {
                app.models.cancel(model)
                build()
            }
            ModelState.Kind.DOWNLOADED -> app.installModel(model)
            else -> AlertDialog.Builder(this)
                .setTitle(model.name)
                .setMessage("%.1f GB download hoga.".format(model.bytes / 1e9))
                .setPositiveButton("Wi-Fi only") { _, _ -> download(model, false) }
                .setNeutralButton("Mobile data bhi") { _, _ -> download(model, true) }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun download(model: CatalogModel, mobileData: Boolean) {
        runCatching { app.models.start(model, mobileData) }.onFailure { message("Download shuru nahi hua: ${it.message}") }
        build()
    }

    /** Refreshes download progress, and checks a file as soon as it has arrived. */
    private fun watchDownloads() {
        ModelCatalog.models.forEach { model ->
            modelRows[model.id]?.text = describe(model)
            if (!app.state.value.busy && app.models.state(model).kind == ModelState.Kind.DOWNLOADED) app.installModel(model)
        }
    }

    private fun setUpScreenControl() {
        AlertDialog.Builder(this)
            .setTitle("Screen control")
            .setMessage(
                "Aze aapke diye hue kaam ke liye screen padh kar tap, type aur scroll karega. " +
                    "Payment, bank, password aur permission screens ko nahi chhooyega.\n\n" +
                    "Agli screen pe: Installed apps > Aze > On.\n\n" +
                    "Agar Android \"Restricted setting\" bole: phone Settings > Apps > Aze > ⋮ > " +
                    "Allow restricted settings, phir dobara try karein.",
            )
            .setPositiveButton("Open settings") { _, _ ->
                startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        // Screen control may have just been switched on or off.
        build()
    }

    private fun showMemory() {
        if (app.memory == null) {
            confirm("Set the unreadable memory file aside and start empty?") { app.setMemoryAside() }
            return
        }
        val facts = app.facts()
        if (facts.isEmpty()) {
            message("Abhi kuch yaad nahi hai.")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Tap to forget")
            .setItems(facts.map { it.second }.toTypedArray()) { _, choice ->
                confirm("Forget \"${facts[choice].second}\"?") {
                    app.memory?.forget(facts[choice].first)
                    app.refresh("Forgotten")
                }
            }
            .show()
    }

    private fun export() {
        if (app.memory == null) return
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TITLE, "aze-memory.txt")
        startActivityForResult(intent, EXPORT)
    }

    private fun pick(request: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        startActivityForResult(intent, request)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri: Uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            PICK_MODEL -> app.importModel(uri)
            EXPORT -> attempt("Backup saved") {
                contentResolver.openOutputStream(uri, "wt")!!.use {
                    it.write(app.memory!!.export().toByteArray(Charsets.UTF_8))
                }
            }
            RESTORE -> confirm("Replace current memory and chats with this backup?") {
                attempt("Backup restored") {
                    val text = contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                    app.memory!!.import(text)
                }
            }
        }
    }

    private fun attempt(success: String, action: () -> Unit) {
        val result = runCatching(action).fold({ success }, { "Failed: ${it.message}" })
        app.refresh(result)
    }

    private fun confirm(question: String, action: () -> Unit) {
        AlertDialog.Builder(this)
            .setMessage(question)
            .setPositiveButton("Yes") { _, _ -> action() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun message(text: String) {
        AlertDialog.Builder(this).setMessage(text).setPositiveButton("OK", null).show()
    }

    override fun onStart() {
        super.onStart()
        scope = MainScope().also { s ->
            s.launch {
                var busy = app.state.value.busy
                app.state.collect { ui ->
                    status.text = ui.status
                    // Refresh the rows once an import or load finishes.
                    if (busy && !ui.busy) build()
                    busy = ui.busy
                }
            }
            s.launch {
                while (true) {
                    watchDownloads()
                    delay(1_000)
                }
            }
        }
    }

    override fun onStop() {
        scope?.cancel()
        super.onStop()
    }

    private companion object {
        const val PICK_MODEL = 1
        const val EXPORT = 2
        const val RESTORE = 3
    }
}
