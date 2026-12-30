package dev.aze.tools

import dev.aze.types.Element
import dev.aze.types.Screen
import dev.aze.types.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTaskTest {
    private class Device(var screen: Screen) : ScreenDevice {
        val done = mutableListOf<Step>()
        override fun read() = screen
        override fun perform(step: Step) = done.add(step)
        override fun settle() = Unit
    }

    private fun screen(app: String, label: String, password: Boolean = false) =
        Screen(app, listOf(Element(0, label, clickable = true, password = password)))

    private fun run(device: Device, answer: Boolean = false, vararg steps: Step): String {
        val queue = ArrayDeque(steps.toList())
        return ScreenTask(device, { answer }, { false }).run { _, _ -> queue.removeFirstOrNull() ?: Step.Done("ok") }
    }

    @Test
    fun ordinaryTapsRunAndSendingAsksFirst() {
        val plain = Device(screen("com.chat", "Asha"))
        assertEquals("ok", run(plain, false, Step.Tap(0)))
        assertEquals(1, plain.done.size)

        val send = Device(screen("com.chat", "Send"))
        assertTrue(run(send, false, Step.Tap(0)).startsWith("Aapne mana"))
        assertTrue(send.done.isEmpty())
        run(send, true, Step.Tap(0))
        assertEquals(1, send.done.size)
    }

    @Test
    fun moneySecretsAndPermissionScreensAreClosedEvenIfApproved() {
        val cases = listOf(
            screen("com.google.android.apps.nbu.paisa.user", "Contacts"),
            screen("net.one97.paytm", "Home"),
            screen("com.shop", "Pay now"),
            screen("com.site", "Username", password = true),
            screen("com.google.android.permissioncontroller", "Allow"),
            screen("com.android.settings", "Accessibility"),
        )
        cases.forEach {
            val device = Device(it)
            assertTrue(it.app, run(device, true, Step.Tap(0)).startsWith("Ruk gaya"))
            assertTrue(device.done.isEmpty())
        }
    }

    @Test
    fun loopsStop() {
        val device = Device(screen("com.chat", "Next"))
        assertTrue(run(device, true, Step.Tap(0), Step.Tap(0), Step.Tap(0)).startsWith("Ek hi step"))
    }
}
