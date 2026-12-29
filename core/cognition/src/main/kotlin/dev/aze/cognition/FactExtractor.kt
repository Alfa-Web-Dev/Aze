package dev.aze.cognition

/** Something the user said about themselves. */
data class Claim(val predicate: String, val value: String)

/**
 * Rule-based perception of personal facts in English, Hinglish and Hindi.
 * Deliberately narrow: only code like this writes to memory, never the model's own output.
 */
object FactExtractor {
    private fun rule(predicate: String, pattern: String) =
        predicate to Regex("^$pattern$", RegexOption.IGNORE_CASE)

    private val rules = listOf(
        rule("name", """my name is (.+)"""),
        rule("name", """mera (?:naam|name) (.+?) (?:hai|h)"""),
        rule("name", """मेरा नाम (.+?) है"""),
        rule("city", """i live in (.+)"""),
        rule("city", """(?:main|mai|mein) (.+?) (?:mein|me) (?:rehta|rehti|rahta|rahti) (?:hoon|hu|hun)"""),
        rule("city", """मैं (.+?) में (?:रहता|रहती) हूँ"""),
        rule("work", """i work (?:at|for) (.+)"""),
        rule("dislikes", """i (?:don't|do not|dont) like (.+)"""),
        rule("dislikes", """i hate (.+)"""),
        rule("likes", """i (?:really )?(?:like|love|enjoy) (.+)"""),
        rule("dislikes", """mujhe (.+?) pasand (?:nahi|nahin) (?:hai|h)"""),
        rule("likes", """mujhe (.+?) pasand (?:hai|h)"""),
        rule("dislikes", """मुझे (.+?) पसंद नहीं है"""),
        rule("likes", """मुझे (.+?) पसंद है"""),
        rule("note", """(?:please )?remember (?:that )?(.+)"""),
        rule("note", """yaad (?:rakho|rakhna) (?:ki )?(.+)"""),
    )

    private val vague = setOf("it", "this", "that", "them", "you", "ye", "yeh", "woh", "wo", "यह", "वह")
    private val secret = Regex(
        """\b(password|passcode|otp|cvv|pin)\b|पासवर्ड|\b(?:\d[ -]?){12,19}\b""",
        RegexOption.IGNORE_CASE,
    )

    /** True for text that looks like a credential. It is never written to memory. */
    fun looksSecret(text: String): Boolean = secret.containsMatchIn(text)

    fun extract(message: String): List<Claim> {
        if (looksSecret(message)) return emptyList()
        // Keep the punctuation on each sentence so that questions can be skipped.
        return Regex("""[^.!?।\n]+[.!?।]?""").findAll(message)
            .map { it.value.trim() }
            .filterNot { it.endsWith("?") }
            .flatMap { it.split(CLAUSE) }
            .mapNotNull { claim(it.trimEnd('.', '!', '।').trim()) }
            .toList()
    }

    /** "… and I …" starts a second statement about the user. */
    private val CLAUSE = Regex("""\s+(?:and|but|aur|lekin|और)\s+(?=(?:i|my|mujhe|mera|main|मुझे|मेरा|मैं)\s)""", RegexOption.IGNORE_CASE)

    private fun claim(sentence: String): Claim? {
        for ((predicate, pattern) in rules) {
            val match = pattern.find(sentence) ?: continue
            var value = match.groupValues[1].trim()
            if (predicate != "note") {
                value = value.split(Regex("""[,;]| (?:and|but|aur|lekin|और) """), limit = 2)[0].trim()
            }
            val lower = value.lowercase()
            val unusable = value.isEmpty() || value.length > 120 || lower in vague ||
                lower.startsWith("not ") || lower.startsWith("kya")
            return if (unusable) null else Claim(predicate, value)
        }
        return null
    }
}
