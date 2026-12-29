package dev.aze.cognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandParserTest {
    private fun parsed(text: String) = CommandParser.parse(text)?.let { request ->
        request.action + request.arguments.entries.joinToString("") { " ${it.key}=${it.value.text}" }
    }

    @Test fun englishAndHinglishCommands() {
        val expected = mapOf(
            "open YouTube" to "app.open name=YouTube",
            "WhatsApp kholo" to "app.open name=WhatsApp",
            "torch on karo" to "torch.set on=true",
            "turn off the flashlight" to "torch.set on=false",
            "set timer for 10 minutes" to "timer.set seconds=600",
            "2 ghante ka timer lagao" to "timer.set seconds=7200",
            "set alarm for 6:30 pm" to "alarm.set hour=18 minute=30",
            "wake me up at 12 am" to "alarm.set hour=0 minute=0",
            "subah 6 baje ka alarm lagao" to "alarm.set hour=6 minute=0",
            "shaam 5:15 baje alarm laga do" to "alarm.set hour=17 minute=15",
            "call 98765 43210" to "dialer.open number=9876543210",
            "whatsapp 9876543210 saying I am late" to "draft.create app=whatsapp number=9876543210 body=I am late",
            "youtube pe lofi songs chalao" to "web.search site=youtube query=lofi songs",
            "navigate to Pune station" to "maps.search query=Pune station",
            "google weather in Delhi" to "web.search site=google query=weather in Delhi",
            "wifi settings kholo" to "settings.open page=wifi",
        )
        expected.forEach { (said, action) -> assertEquals(said, action, parsed(said)) }
    }

    @Test fun conversationIsNotACommand() {
        listOf(
            "how do I open a bank account?",
            "open up about how you are feeling today",
            "I set an alarm yesterday",
            "can you explain what a timer is",
            "call me Asha",
            "set alarm for 25:00",
        ).forEach { assertNull(it, parsed(it)) }
    }
}
