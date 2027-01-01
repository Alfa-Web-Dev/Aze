package ai.skydive.agent

import ai.skydive.agent.core.AzeMemory
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import javax.crypto.KeyGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AzeMemoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun freshMemory() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        AzeMemory.keyProvider = { key }
        AzeMemory.resetForTest(context)
    }

    @Test fun taughtLinksAreConnectedAndForgettable() {
        assertEquals(1, AzeMemory.learn(context, "remember that heat causes evaporation").size)
        assertEquals(1, AzeMemory.learn(context, "Remember that evaporation causes clouds.").size)
        // Saying it again changes nothing.
        assertTrue(AzeMemory.learn(context, "remember that heat causes evaporation").isEmpty())

        val notes = AzeMemory.notes(context, "why do clouds form?")
        assertTrue(notes, notes.contains("heat → evaporation → clouds"))

        assertEquals(2, AzeMemory.forget(context, "evaporation"))
        assertEquals("", AzeMemory.notes(context, "why do clouds form?"))
    }

    @Test fun questionsPersonalFactsAndSecretsAreNotLinks() {
        assertTrue(AzeMemory.learn(context, "does heat cause rain?").isEmpty())
        assertTrue(AzeMemory.learn(context, "remember that I live in Pune").isEmpty())
        assertTrue(AzeMemory.learn(context, "remember that my password is banana").isEmpty())
        assertTrue(AzeMemory.learn(context, "remember to call mom").isEmpty())
    }
}
