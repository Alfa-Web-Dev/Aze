package dev.aze.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import dev.aze.cognition.CommandParser

/**
 * An invisible screen over the current app: it shows the phone's speech dialog, then either runs
 * the command where you are or opens the chat for a conversation.
 */
class VoiceActivity : Activity() {
    private val app get() = application as AzeApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Aze sun raha hai…")
        try {
            startActivityForResult(intent, 1)
        } catch (e: ActivityNotFoundException) {
            say("Is phone par voice input available nahi hai.")
            finish()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val said = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (resultCode == RESULT_OK && said != null) handle(said)
        finish()
    }

    private fun handle(said: String) {
        if (app.memory == null || app.state.value.busy) {
            say("Aze abhi busy hai.")
            return
        }
        if (app.screenRequest(said, spoken = true)) return
        val command = app.phoneActions && CommandParser.parse(said) != null
        if (!command) startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        app.send(said)
        // Say what was heard and what happened, so a misheard command is noticed.
        if (command) say("\"$said\"\n${app.state.value.lines.lastOrNull()?.text.orEmpty()}")
    }

    private fun say(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()
}
