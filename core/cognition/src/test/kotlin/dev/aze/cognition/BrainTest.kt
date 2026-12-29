package dev.aze.cognition

import dev.aze.memory.PersistentMemory
import dev.aze.model.FakeModel
import java.io.File
import javax.crypto.KeyGenerator
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrainTest {
    private val file = File.createTempFile("aze", ".bin").apply { delete(); deleteOnExit() }
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private var lastSystem = ""
    private var time = 1_000_000L
    private val memory = PersistentMemory(file, key)
    private val brain = Brain(memory, FakeModel(reply = { lastSystem = it.system; "ok" }), clock = { time += 1000; time })

    private fun say(text: String) = runBlocking { brain.respond(text).toList() }
    private fun known() = memory.facts().map { "${it.predicate}=${it.obj}" }.toSet()

    @Test fun learnsInThreeLanguagesAndSkipsQuestions() {
        say("My name is Asha and I like tea.")
        say("main Pune mein rehta hoon")
        say("मुझे क्रिकेट पसंद है")
        say("Do you think I like rain?")
        say("mera naam kya hai")
        assertEquals(setOf("name=Asha", "city=Pune", "likes=क्रिकेट", "likes=tea"), known())
        assertFalse("likes=rain?" in known())
        assertFalse(known().any { it.startsWith("name=kya") })
    }

    @Test fun newCityReplacesTheOldOneInThePrompt() {
        say("I live in Pune")
        say("I live in Delhi")
        say("where do I live?")
        assertEquals(setOf("city=Delhi"), known())
        assertTrue("city: Delhi" in lastSystem)
        assertFalse("city: Pune" in lastSystem)
    }

    @Test fun changingAnOpinionDropsTheOpposite() {
        say("I like coffee")
        say("I don't like coffee")
        assertEquals(setOf("dislikes=coffee"), known())
    }

    @Test fun forgetErasesTheFactAndTheMessagesThatMentionIt() {
        say("I live in Pune")
        say("I live in Delhi")
        say("is Pune nice?")
        say("forget my city")
        assertTrue(known().isEmpty())
        assertFalse(memory.export().contains("Pune"))
        assertFalse(memory.export().contains("Delhi"))
    }

    @Test fun ordinaryForgetPhraseGoesToTheModel() {
        say("I like tea")
        say("forget about the meeting")
        assertEquals(setOf("likes=tea"), known())
    }

    @Test fun secretsAreNeverStored() {
        say("remember that my password is hunter2")
        say("my card is 4111 1111 1111 1111")
        assertTrue(known().isEmpty())
        assertFalse(memory.export().contains("hunter2"))
        assertFalse(memory.export().contains("4111"))
    }

    @Test fun memorySurvivesRestartAndIsEncryptedOnDisk() {
        say("My name is Asha")
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains("Asha"))
        assertEquals(memory.export(), PersistentMemory(file, key).export())
    }

    @Test(expected = Exception::class)
    fun wrongKeyDoesNotSilentlyStartEmpty() {
        say("My name is Asha")
        PersistentMemory(file, KeyGenerator.getInstance("AES").apply { init(256) }.generateKey())
    }

    @Test fun badBackupChangesNothing() {
        say("My name is Asha")
        val before = memory.export()
        assertTrue(runCatching { memory.import("AZE1\nS\tbroken") }.isFailure)
        assertTrue(runCatching { memory.import("hello") }.isFailure)
        assertEquals(before, memory.export())
    }

    @Test fun backupKeepsTabsAndNewlines() {
        say("line one\twith tab\nline two \\ slash")
        val backup = memory.export()
        memory.eraseAll()
        memory.import(backup)
        assertEquals(backup, memory.export())
    }
}
