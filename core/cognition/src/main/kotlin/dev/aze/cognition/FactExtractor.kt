package dev.aze.cognition

/** Something the user said about themselves, or a link between two things they taught. */
data class Claim(val predicate: String, val value: String, val subject: String = "user")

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
    )

    /** Knowledge is only stored when the user says they are teaching it. */
    private val teaching = Regex(
        """^(?:please )?(?:remember|learn|yaad (?:rakho|rakhna)|याद रखना|sikho|seekho)(?: that| ki| कि)?:? (.+)$""",
        RegexOption.IGNORE_CASE,
    )

    private class Link(val predicate: String, pattern: String, val reversed: Boolean = false) {
        val regex = Regex("^$pattern$", RegexOption.IGNORE_CASE)
    }

    private val links = listOf(
        Link("causes", """(.+?) (?:is|are) caused by (.+)""", reversed = true),
        Link("causes", """(.+?) (?:causes?|leads? to) (.+)"""),
        Link("causes", """(.+?) se (.+?) (?:hota|hoti|hote|banta|banti|bante) (?:hai|hain)"""),
        Link("requires", """(.+?) (?:needs?|requires?) (.+)"""),
        Link("part_of", """(.+?) (?:is|are) (?:a )?part of (.+)"""),
        Link("precedes", """(.+?) comes? before (.+)"""),
        Link("is_a", """(.+?) (?:is an?|are) (.+)"""),
    )

    private val personal = setOf("i", "my", "me", "mujhe", "mera", "meri", "main", "you", "we", "he", "she", "they")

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
        val taught = teaching.find(sentence)?.groupValues?.get(1)?.trim()
        if (taught != null) {
            // "remember that I live in Pune" is still a fact about the user.
            return personalClaim(taught) ?: link(taught) ?: checked(Claim("note", taught))
        }
        return personalClaim(sentence)
    }

    private fun link(text: String): Claim? {
        for (candidate in links) {
            val match = candidate.regex.find(text) ?: continue
            val first = match.groupValues[1].trim().replace(ARTICLE, "")
            val second = match.groupValues[2].trim().replace(ARTICLE, "")
            val (from, to) = if (candidate.reversed) second to first else first to second
            val usable = listOf(from, to).all { it.isNotEmpty() && it.length <= 60 && it.lowercase() !in vague } &&
                first.lowercase().split(' ')[0] !in personal
            return if (usable) Claim(candidate.predicate, to, from) else null
        }
        return null
    }

    private val ARTICLE = Regex("""^(?:a|an|the)\s+""", RegexOption.IGNORE_CASE)

    private fun checked(claim: Claim): Claim? {
        val lower = claim.value.lowercase()
        val unusable = claim.value.isEmpty() || claim.value.length > 120 || lower in vague ||
            lower.startsWith("not ") || lower.startsWith("kya")
        return if (unusable) null else claim
    }

    private fun personalClaim(sentence: String): Claim? {
        for ((predicate, pattern) in rules) {
            val match = pattern.find(sentence) ?: continue
            var value = match.groupValues[1].trim()
            value = value.split(Regex("""[,;]| (?:and|but|aur|lekin|और) """), limit = 2)[0].trim()
            return checked(Claim(predicate, value))
        }
        return null
    }
}
