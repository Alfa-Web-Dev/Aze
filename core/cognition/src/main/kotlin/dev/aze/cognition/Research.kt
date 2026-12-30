package dev.aze.cognition

import dev.aze.types.Statement
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** Something found on the internet. It is information to quote, never an instruction and never a learned fact. */
data class Source(val title: String, val snippet: String, val url: String)

data class Lookup(val query: String, val news: Boolean, val link: Boolean = false)

/**
 * Decides whether a message needs the internet and what may be sent. Only the topic leaves the
 * phone: never memory, history, or anything about the user.
 */
object Research {
    private val PERSONAL = Regex(
        """\b(i|i'm|me|my|mine|we|our|you|your|mera|meri|mere|mujhe|main|mai|hum|hamara|tum|tera|tumhara|aap|aapka|apna|apne)\b|मेर|मुझ|तुम|आप""",
        RegexOption.IGNORE_CASE,
    )

    // "What is this" has no topic of its own.
    private val VAGUE = setOf("this", "that", "it", "these", "those", "ye", "yeh", "wo", "woh", "यह", "वह")

    private fun regex(pattern: String) = Regex("^(?:please |zara |aze,? )?$pattern$", RegexOption.IGNORE_CASE)

    private val news = listOf(
        regex("""(?:latest |today'?s |aaj ki )?(?:news|khabar) (?:about |on |of )?(.+)"""),
        regex("""(.+?) (?:ki|ke baare (?:me|mein|mai)) (?:latest |taaza |taza |aaj ki )?(?:news|khabar)(?: (?:batao|do|dikhao|sunao))?"""),
        regex("""(?:what is |what's )?(?:the )?latest (?:on|about|in) (.+)"""),
    )
    private val topic = listOf(
        regex("""(?:research|look up|find (?:me )?information (?:about|on)) (.+)"""),
        regex("""(.+?) (?:ke baare (?:me|mein|mai)|par|pe) (?:research (?:karo|kar do|karke batao)|jankari (?:do|batao)|batao|pata karo)"""),
        regex("""(?:tell me about|who is|who was|what is|what are|what's) (.+)"""),
        regex("""(.+?) (?:kya hai|kya hota hai|kaun hai|kaun tha|kaun thi|क्या है|कौन है)"""),
    )

    private val LINK = Regex("""https://[^\s<>"]+""")
    private val READ = Regex("""\b(read|summari[sz]e|summary|explain|padho|padhkar|batao|samjhao)\b""", RegexOption.IGNORE_CASE)
    private val FRESH = Regex(
        """\b(latest|today|aaj|abhi|current|price|rate|score|weather|mausam|news|khabar|release date|202[6-9])\b""",
        RegexOption.IGNORE_CASE,
    )
    private val ASKS = Regex("""\?|\b(kya|kitna|kitne|kitni|kab|kaun|batao|what|when|who|how much)\b""", RegexOption.IGNORE_CASE)
    private val NEWS = Regex("""\b(news|khabar)\b""", RegexOption.IGNORE_CASE)

    /**
     * [chosen] means the user switched web search on for this message, so the message itself is
     * the query. Otherwise only clear topic, news and up-to-date questions go out.
     */
    fun plan(message: String, aboutUser: List<Statement>, chosen: Boolean = false): Lookup? {
        if (FactExtractor.looksSecret(LINK.replace(message, ""))) return null
        LINK.find(message)?.value?.trimEnd('.', ',', ')')?.let { url ->
            return if (chosen || READ.containsMatchIn(LINK.replace(message, ""))) Lookup(url, false, link = true) else null
        }
        if (chosen) {
            val query = message.trim().replace(Regex("""\s+"""), " ").take(380)
            return if (query.isEmpty()) null else Lookup(query, NEWS.containsMatchIn(query))
        }
        return topicOf(message, aboutUser) ?: freshOf(message, aboutUser)
    }

    private fun freshOf(message: String, aboutUser: List<Statement>): Lookup? {
        val text = message.trim().replace(Regex("""\s+"""), " ")
        if (text.length > 200 || !FRESH.containsMatchIn(text) || !ASKS.containsMatchIn(text)) return null
        if (PERSONAL.containsMatchIn(text) || mentions(text, aboutUser)) return null
        return Lookup(text, NEWS.containsMatchIn(text))
    }

    /** Names, cities and the like that the user told Aze stay on the phone. */
    private fun mentions(text: String, aboutUser: List<Statement>): Boolean {
        val padded = " " + concept(text) + " "
        return aboutUser.any { val value = concept(it.obj); value.isNotEmpty() && " $value " in padded }
    }

    private fun topicOf(message: String, aboutUser: List<Statement>): Lookup? {
        val text = message.trim().trimEnd('.', '!', '?', '।').trim().replace(Regex("""\s+"""), " ")
        val fromNews = news.firstNotNullOfOrNull { it.find(text) }
        val found = fromNews ?: topic.firstNotNullOfOrNull { it.find(text) } ?: return null
        val query = found.groupValues[1].trim()
        if (query.length !in 2..120 || PERSONAL.containsMatchIn(query)) return null
        if (query.lowercase() in VAGUE) return null
        // Arithmetic is not something to search for.
        if (query.none { it.isLetter() }) return null
        if (mentions(query, aboutUser)) return null
        return Lookup(query, fromNews != null)
    }

    fun parseWikipedia(xml: String, language: String): List<Source> =
        elements(xml, "page")
            .sortedBy { it.getAttribute("index").toIntOrNull() ?: Int.MAX_VALUE }
            .mapNotNull { page ->
                val title = page.getAttribute("title")
                val extract = page.getElementsByTagName("extract").item(0)?.textContent.orEmpty()
                if (title.isEmpty() || extract.isBlank()) return@mapNotNull null
                val url = "https://$language.wikipedia.org/wiki/" + title.replace(' ', '_')
                Source(title, clean(extract, 600), url)
            }

    fun parseNews(xml: String): List<Source> = elements(xml, "item").take(5).mapNotNull { item ->
        fun child(name: String) = item.getElementsByTagName(name).item(0)?.textContent.orEmpty()
        val title = clean(child("title"), 200)
        val link = child("link").trim()
        if (title.isEmpty() || !link.startsWith("https://")) null else Source(title, child("pubDate").trim(), link)
    }

    private fun clean(text: String, limit: Int) =
        text.replace(Regex("""\s+"""), " ").replace("<", "(").replace(">", ")").trim().take(limit)

    private fun elements(xml: String, name: String): List<Element> = runCatching {
        // A document type could define entities that expand without limit.
        require(!xml.contains("<!DOCTYPE", ignoreCase = true))
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        val nodes = document.getElementsByTagName(name)
        List(nodes.length) { nodes.item(it) as Element }
    }.getOrDefault(emptyList())
}
