package dev.aze.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** A plain chat screen. All state lives in [AzeApp]. */
class MainActivity : Activity() {
    private val app get() = application as AzeApp
    private var scope: CoroutineScope? = null

    private lateinit var chat: TextView
    private lateinit var status: TextView
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var send: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chat = TextView(this).apply { textSize = 17f; setTextIsSelectable(true) }
        status = TextView(this).apply { textSize = 13f }
        scroll = ScrollView(this).apply { addView(chat) }
        input = EditText(this).apply { id = View.generateViewId(); hint = "Message Aze"; maxLines = 5 }
        send = button("Send") {
            val text = input.text.toString().trim()
            if (text.isNotEmpty() && app.state.value.run { !busy } && app.hasModel) {
                input.text.clear()
                app.send(text)
            }
        }

        val menu = row(button("Model") { modelMenu() }, button("Memory") { memoryMenu() }, button("Backup") { backupMenu() })
        val entry = row().apply {
            addView(input, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(send)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(menu)
            addView(status)
            addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(entry)
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                val pad = (12 * resources.displayMetrics.density).toInt()
                view.setPadding(bars.left + pad, bars.top, bars.right + pad, bars.bottom)
                insets
            }
        }
        setContentView(root)
    }

    override fun onStart() {
        super.onStart()
        scope = MainScope().also { s ->
            s.launch(Dispatchers.Main) {
                app.state.collect { ui ->
                    chat.text = ui.lines.joinToString("\n\n") { "${it.speaker}: ${it.text}" }
                    status.text = ui.status
                    send.isEnabled = !ui.busy
                    scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                }
            }
        }
    }

    override fun onStop() {
        scope?.cancel()
        super.onStop()
    }

    private fun button(label: String, action: () -> Unit) =
        Button(this).apply { text = label; setOnClickListener { action() } }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        views.forEach { addView(it) }
    }

    private fun modelMenu() {
        if (app.state.value.busy) return
        AlertDialog.Builder(this)
            .setTitle("Model")
            .setItems(
                arrayOf(
                    "Import a .litertlm file",
                    if (app.useGpu) "Switch to CPU" else "Try the GPU (faster; can crash on some phones)",
                    "Which model should I use?",
                ),
            ) { _, choice ->
                when (choice) {
                    0 -> pick(PICK_MODEL)
                    1 -> app.switchGpu()
                    else -> message(
                        "Model",
                        app.deviceAdvice() + "\n\nIn your browser, open huggingface.co/litert-community, " +
                            "download the model file, then import it here. After importing you may delete the download.",
                    )
                }
            }
            .show()
    }

    private fun memoryMenu() {
        if (app.state.value.busy) return
        if (app.memory == null) {
            confirm("Set the unreadable memory file aside and start empty?") { app.setMemoryAside() }
            return
        }
        val facts = app.facts()
        val labels = facts.map { it.second } + "Erase all memory and history"
        AlertDialog.Builder(this)
            .setTitle(if (facts.isEmpty()) "Nothing remembered yet" else "Tap to forget")
            .setItems(labels.toTypedArray()) { _, choice ->
                if (choice < facts.size) {
                    confirm("Forget \"${facts[choice].second}\" and messages that mention it?") {
                        app.memory?.forget(facts[choice].first)
                        app.refresh("Forgotten")
                    }
                } else {
                    confirm("Erase everything Aze remembers? This cannot be undone.") {
                        app.memory?.eraseAll()
                        app.refresh("Memory erased")
                    }
                }
            }
            .show()
    }

    private fun backupMenu() {
        if (app.state.value.busy || app.memory == null) return
        AlertDialog.Builder(this)
            .setTitle("Backup (not encrypted: keep the file private)")
            .setItems(arrayOf("Export memory", "Restore from a backup")) { _, choice ->
                if (choice == 0) {
                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TITLE, "aze-memory.txt")
                    startActivityForResult(intent, EXPORT)
                } else {
                    pick(RESTORE)
                }
            }
            .show()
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
            RESTORE -> confirm("Replace current memory with this backup?") {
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

    private fun message(title: String, text: String) {
        AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton("OK", null).show()
    }

    private companion object {
        const val PICK_MODEL = 1
        const val EXPORT = 2
        const val RESTORE = 3
    }
}
