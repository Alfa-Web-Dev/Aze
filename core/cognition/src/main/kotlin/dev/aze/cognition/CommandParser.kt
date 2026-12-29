package dev.aze.cognition

import dev.aze.types.ActionRequest
import dev.aze.types.Origin
import dev.aze.types.Sensitivity
import dev.aze.types.Value

/**
 * Turns a direct phone command in English or Hinglish into an [ActionRequest].
 * Rules, not the model, so the same words always do the same thing. The whole message
 * must be the command; anything else is ordinary conversation.
 */
object CommandParser {
    private fun regex(pattern: String) = Regex("^(?:please |zara |aze,? )?$pattern$", RegexOption.IGNORE_CASE)

    private fun request(action: String, vararg args: Pair<String, String>) =
        ActionRequest(action, args.associate { it.first to Value(it.second, Origin.USER, Sensitivity.PUBLIC) })

    private const val VERB_KARO = """(?:karo|kar do|kardo|kar)"""

    private val torchOn = regex("""(?:(?:turn|switch) on (?:the )?(?:torch|flashlight)|(?:torch|flashlight) (?:on(?: $VERB_KARO)?|jalao|jala do|chalu $VERB_KARO))""")
    private val torchOff = regex("""(?:(?:turn|switch) off (?:the )?(?:torch|flashlight)|(?:torch|flashlight) (?:off(?: $VERB_KARO)?|band $VERB_KARO|bujhao|bujha do))""")

    private val timer = listOf(
        regex("""(?:set |start )?(?:a )?timer (?:for |of )?(\d{1,4}) ?(seconds?|secs?|minutes?|mins?|hours?|ghante|ghanta)"""),
        regex("""(\d{1,4}) ?(seconds?|secs?|minutes?|mins?|hours?|ghante|ghanta) (?:ka )?timer(?: (?:lagao|laga do|set $VERB_KARO|chalu $VERB_KARO))?"""),
    )

    private const val CLOCK = """(\d{1,2})(?:[:.](\d{2}))? ?(am|pm|a\.m\.?|p\.m\.?)?"""
    private const val DAYPART = """(?:(subah|savere|dopahar|shaam|sham|raat) (?:ko |ke )?)?"""
    private val alarmEnglish = regex("""(?:set (?:an )?alarm (?:for|at)|wake me (?:up )?at) $CLOCK""")
    private val alarmHinglish = regex("""$DAYPART$CLOCK (?:baje )?(?:ka |ke liye )?alarm (?:lagao|laga do|lagado|set $VERB_KARO)""")

    private val whatsapp = regex("""(?:send )?(?:a )?whatsapp (?:message )?(?:to )?(\+?[\d -]{10,16}) (?:saying |that |ki )?(.+)""")
    private val sms = regex("""(?:send )?(?:an? )?(?:sms|message|text) (?:to )?(\+?[\d -]{10,16}) (?:saying |that |ki )?(.+)""")
    private val dial = listOf(
        regex("""(?:call|dial) (\+?[\d -]{3,16})"""),
        regex("""(\+?[\d -]{3,16}) (?:ko )?(?:call|phone) (?:karo|kar do|lagao|laga do)"""),
    )

    private val youtube = listOf(
        regex("""search (?:on )?youtube (?:for )?(.+)"""),
        regex("""(?:search|play) (.+) on youtube"""),
        regex("""youtube (?:pe|par) (.+?) (?:search $VERB_KARO|chalao|chala do|dikhao)"""),
    )
    private val maps = listOf(
        regex("""(?:navigate to|directions to) (.+)"""),
        regex("""(.+?) (?:ka|ke liye) (?:rasta|raasta) (?:dikhao|batao)"""),
    )
    private val web = listOf(
        regex("""(?:google|search (?:the web |google )?for) (.+)"""),
        regex("""google (?:pe|par) (.+?) (?:search $VERB_KARO|dhundo)"""),
    )

    private val settings = regex("""(?:open )?(?:(wifi|wi-fi|bluetooth|display|sound|battery) )?settings?(?: (?:kholo|khol do|open $VERB_KARO))?""")
    private val open = listOf(
        regex("""(?:open|launch) (.+)"""),
        regex("""(.+?) (?:kholo|khol do|kholdo|open $VERB_KARO|chalu $VERB_KARO)"""),
    )

    fun parse(message: String): ActionRequest? {
        val text = message.trim().trimEnd('.', '!', '।').trim().replace(Regex("""\s+"""), " ")
        if (text.endsWith("?") || FactExtractor.looksSecret(text.replace(Regex("""\d"""), ""))) return null

        if (torchOn.matches(text)) return request("torch.set", "on" to "true")
        if (torchOff.matches(text)) return request("torch.set", "on" to "false")
        first(timer, text)?.let { (amount, unit) ->
            val scale = when (unit.lowercase().take(1)) { "s" -> 1; "m" -> 60; else -> 3600 }
            val seconds = amount.toInt() * scale
            return if (seconds in 1..86_400) request("timer.set", "seconds" to seconds.toString()) else null
        }
        alarmEnglish.find(text)?.destructured?.let { (h, m, half) -> return alarm("", h, m, half) }
        alarmHinglish.find(text)?.destructured?.let { (part, h, m, half) -> return alarm(part, h, m, half) }
        whatsapp.find(text)?.destructured?.let { (number, body) ->
            return request("draft.create", "app" to "whatsapp", "number" to digits(number), "body" to body)
        }
        sms.find(text)?.destructured?.let { (number, body) ->
            return request("draft.create", "app" to "sms", "number" to digits(number), "body" to body)
        }
        first(dial, text)?.let { return request("dialer.open", "number" to digits(it[0])) }
        settings.find(text)?.let {
            return request("settings.open", "page" to it.groupValues[1].lowercase().replace("-", ""))
        }
        first(youtube, text)?.let { return request("web.search", "site" to "youtube", "query" to it[0]) }
        first(maps, text)?.let { return request("maps.search", "query" to it[0]) }
        first(web, text)?.let { return request("web.search", "site" to "google", "query" to it[0]) }
        first(open, text)?.let { (name) ->
            // Long phrases are conversation ("open up about your feelings"), not app names.
            if (name.split(' ').size <= 3) return request("app.open", "name" to name)
        }
        return null
    }

    private fun first(patterns: List<Regex>, text: String): List<String>? =
        patterns.firstNotNullOfOrNull { it.find(text) }?.groupValues?.drop(1)

    private fun digits(number: String) = number.filter { it.isDigit() || it == '+' }

    private fun alarm(part: String, hourText: String, minuteText: String, half: String): ActionRequest? {
        var hour = hourText.toInt()
        val minute = minuteText.ifEmpty { "0" }.toInt()
        val pm = half.lowercase().startsWith("p")
        val am = half.lowercase().startsWith("a")
        if ((am || pm) && hour !in 1..12) return null
        val day = part.lowercase()
        hour = when {
            am -> hour % 12
            pm -> hour % 12 + 12
            day in setOf("subah", "savere") -> hour % 12
            day in setOf("shaam", "sham") && hour in 1..11 -> hour + 12
            day == "dopahar" && hour in 1..6 -> hour + 12
            day == "raat" && hour == 12 -> 0
            day == "raat" && hour in 6..11 -> hour + 12
            else -> hour
        }
        if (hour !in 0..23 || minute !in 0..59) return null
        return request("alarm.set", "hour" to hour.toString(), "minute" to minute.toString())
    }
}
