package dev.aze.app

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** The chat screen with a slide-out list of chats. All state lives in [AzeApp]. */
class MainActivity : Activity() {
    private val app get() = application as AzeApp
    private var scope: CoroutineScope? = null

    private lateinit var messages: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var empty: View
    private lateinit var status: TextView
    private lateinit var input: EditText
    private lateinit var send: ImageButton
    private lateinit var drawer: View
    private lateinit var chatList: LinearLayout
    private var shown: List<Line> = emptyList()
    private var searchWeb = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val top = row().apply {
            setPadding(dp(8), dp(4), dp(8), dp(4))
            addView(iconButton(R.drawable.ic_menu, "Chats") { showDrawer() }, square(48))
            addView(label("Aze", 19f).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(iconButton(R.drawable.ic_new, "New chat") { app.newChat() }, square(48))
        }

        messages = column().apply { setPadding(dp(16), dp(8), dp(16), dp(8)) }
        scroll = ScrollView(this).apply { addView(messages) }
        empty = emptyState()
        val middle = FrameLayout(this).apply {
            addView(scroll, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(empty, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
        }

        status = label("", 12f, R.color.subtext).apply { setPadding(dp(20), 0, dp(20), dp(4)) }

        input = EditText(this).apply {
            id = View.generateViewId()
            hint = "Message Aze"
            maxLines = 5
            textSize = 16f
            background = null
            setTextColor(color(R.color.text))
            setHintTextColor(color(R.color.subtext))
        }
        send = iconButton(R.drawable.ic_send, "Send", R.color.on_button) { submit() }
        send.background = rounded(R.color.button, 20)
        lateinit var globe: ImageButton
        globe = iconButton(R.drawable.ic_web, "Web search") {
            if (!app.internetResearch) {
                status.text = "Settings me Internet research on karein."
                status.visibility = View.VISIBLE
                return@iconButton
            }
            searchWeb = !searchWeb
            globe.background = if (searchWeb) rounded(R.color.surface, 20) else null
            globe.alpha = if (searchWeb) 1f else 0.5f
            input.hint = if (searchWeb) "Search the web" else "Message Aze"
        }
        globe.background = null
        globe.alpha = 0.5f
        val pill = row().apply {
            background = rounded(R.color.bubble, 26)
            setPadding(dp(16), dp(4), dp(6), dp(4))
            addView(input, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(globe, square(40))
            addView(iconButton(R.drawable.ic_mic, "Voice input") { listen() }, square(44))
            addView(send, square(40))
        }

        val page = column().apply {
            addView(top)
            addView(middle, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(status)
            addView(pill, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(12), 0, dp(12), dp(8)) })
            padForSystemBars()
        }

        drawer = buildDrawer()
        val root = FrameLayout(this).apply {
            addView(page, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(drawer, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        setContentView(root)
    }

    private fun emptyState(): View = column().apply {
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(32), 0, dp(32), 0)
        addView(label("Main aapki kya madad karun?", 22f).apply { gravity = Gravity.CENTER })
        listOf(
            "Open YouTube",
            "Set timer for 5 minutes",
            "learn that clouds cause rain",
            "mera naam ",
        ).forEach { suggestion ->
            val chip = label(suggestion.trim() + if (suggestion.endsWith(" ")) " …" else "", 14f, R.color.subtext).apply {
                gravity = Gravity.CENTER
                background = rounded(R.color.surface, 18)
                setPadding(dp(16), dp(10), dp(16), dp(10))
                setOnClickListener {
                    input.setText(suggestion)
                    input.setSelection(suggestion.length)
                }
            }
            addView(chip, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        }
    }

    private fun buildDrawer(): View {
        chatList = column()
        val panel = column().apply {
            setBackgroundColor(color(R.color.surface))
            isClickable = true
            addView(drawerItem("+  New chat") { app.newChat(); hideDrawer() })
            addView(ScrollView(context).apply { addView(chatList) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(drawerItem("Settings") {
                hideDrawer()
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            })
            padForSystemBars()
        }
        return FrameLayout(this).apply {
            setBackgroundColor(color(R.color.scrim))
            setOnClickListener { hideDrawer() }
            addView(panel, FrameLayout.LayoutParams(dp(290), MATCH_PARENT))
            visibility = View.GONE
        }
    }

    private fun drawerItem(text: String, onClick: () -> Unit) = label(text, 15f).apply {
        setPadding(dp(20), dp(14), dp(20), dp(14))
        maxLines = 1
        setOnClickListener { onClick() }
    }

    private fun showDrawer() {
        chatList.removeAllViews()
        app.chats().forEach { (id, title) ->
            val item = drawerItem(title) { app.openChat(id); hideDrawer() }
            if (id == app.state.value.chatId) item.background = rounded(R.color.bubble, 10)
            item.setOnLongClickListener {
                AlertDialog.Builder(this)
                    .setMessage("Delete this chat? Facts Aze learned stay in Settings > Memory.")
                    .setPositiveButton("Delete") { _, _ -> app.deleteChat(id); showDrawer() }
                    .setNegativeButton("Cancel", null)
                    .show()
                true
            }
            chatList.addView(item)
        }
        drawer.visibility = View.VISIBLE
    }

    private fun hideDrawer() {
        drawer.visibility = View.GONE
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (drawer.visibility == View.VISIBLE) hideDrawer() else super.onBackPressed()
    }

    private fun submit() {
        val text = input.text.toString().trim()
        if (text.isEmpty() || app.state.value.busy || app.memory == null) return
        input.text.clear()
        app.send(text, searchWeb && app.internetResearch)
    }

    /** Uses the phone's own speech dialog, so Aze needs no microphone permission. */
    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        try {
            startActivityForResult(intent, VOICE)
        } catch (e: ActivityNotFoundException) {
            status.text = "Is phone par voice input available nahi hai."
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != VOICE || resultCode != RESULT_OK) return
        val said = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
        // Shown for review, not sent: a misheard command should not act on its own.
        input.setText(said)
        input.setSelection(said.length)
    }

    override fun onStart() {
        super.onStart()
        app.syncFloatingButton()
        scope = MainScope().also { s ->
            s.launch {
                app.state.collect { ui ->
                    render(ui.lines)
                    status.text = ui.status
                    status.visibility = if (ui.status.isEmpty()) View.GONE else View.VISIBLE
                    send.isEnabled = !ui.busy
                    send.alpha = if (ui.busy) 0.4f else 1f
                }
            }
        }
    }

    override fun onStop() {
        scope?.cancel()
        super.onStop()
    }

    /** Updates only what changed, so a streaming reply does not rebuild the whole chat. */
    private fun render(lines: List<Line>) {
        empty.visibility = if (lines.isEmpty()) View.VISIBLE else View.GONE
        if (lines == shown) return
        var keep = 0
        while (keep < shown.size && keep < lines.size && shown[keep].fromUser == lines[keep].fromUser) {
            val view = (messages.getChildAt(keep) as LinearLayout).getChildAt(0) as TextView
            if (shown[keep].text != lines[keep].text) view.text = lines[keep].text
            keep++
        }
        messages.removeViews(keep, messages.childCount - keep)
        lines.drop(keep).forEach { messages.addView(bubble(it)) }
        shown = lines
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun bubble(line: Line): View {
        val text = label(line.text, 16f).apply {
            setTextIsSelectable(true)
            setLineSpacing(0f, 1.15f)
            if (line.fromUser) {
                background = rounded(R.color.bubble, 20)
                setPadding(dp(16), dp(10), dp(16), dp(10))
                maxWidth = resources.displayMetrics.widthPixels * 4 / 5
            }
        }
        return row().apply {
            gravity = if (line.fromUser) Gravity.END else Gravity.START
            setPadding(0, dp(8), 0, dp(8))
            addView(text, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        }
    }

    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun square(size: Int) = LinearLayout.LayoutParams(dp(size), dp(size))

    private companion object {
        const val VOICE = 1
    }
}
