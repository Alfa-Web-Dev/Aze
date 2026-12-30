package dev.aze.app

import dev.aze.cognition.Source
import dev.aze.tools.Tool
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONObject

/**
 * Aze's own network requests. It can reach Tavily, Wikipedia and Google News and nothing else
 * (model files are fetched separately by Android's download manager, see ModelStore). The Tavily key comes from [key], so it never appears in a request or audit log.
 */
class WebResearch(private val key: () -> String) {
    val tool = Tool { request ->
        val query = request.arguments.getValue("query").text
        val encoded = URLEncoder.encode(query, "UTF-8")
        when (val source = request.arguments.getValue("source").text) {
            "web" -> post(
                "https://api.tavily.com/search",
                JSONObject().put("query", query).put("max_results", 5).put("search_depth", "basic"),
            )
            // Tavily fetches the page, so the phone never connects to an arbitrary address.
            "page" -> post("https://api.tavily.com/extract", JSONObject().put("urls", JSONArray().put(query)))
            "news" -> send(open("https://news.google.com/rss/search?q=$encoded&hl=en-IN&gl=IN&ceid=IN:en"), null)
            "en", "hi" -> send(
                open(
                    "https://$source.wikipedia.org/w/api.php?action=query&format=xml&generator=search" +
                        "&gsrsearch=$encoded&gsrlimit=3&prop=extracts&exintro=1&explaintext=1&exlimit=3",
                ),
                null,
            )
            else -> error("unknown source")
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 6_000
        readTimeout = 15_000
        setRequestProperty("User-Agent", "Aze/0.5 (personal assistant; github.com/Alfa-Web-Dev/Aze)")
    }

    private fun post(url: String, body: JSONObject): String {
        val connection = open(url)
        connection.requestMethod = "POST"
        // A redirect must not carry the key somewhere else.
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Authorization", "Bearer ${key()}")
        connection.setRequestProperty("Content-Type", "application/json")
        connection.doOutput = true
        return send(connection, body.toString())
    }

    private fun send(connection: HttpURLConnection, body: String?): String {
        try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            check(code == 200) {
                when (code) {
                    401, 403 -> "search key galat hai"
                    429, 432, 433 -> "search ki free limit khatam"
                    else -> "server replied $code"
                }
            }
            val output = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    check(output.size() <= 2_000_000) { "reply too large" }
                }
            }
            return output.toString("UTF-8")
        } finally {
            connection.disconnect()
        }
    }

    /** Reads both search and extract replies. */
    fun parse(json: String): List<Source> {
        val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
        // Small models have little room, so each result is cut short; a single page gets more.
        val limit = if (results.length() == 1) 3000 else 700
        return (0 until results.length()).mapNotNull { index ->
            val item = results.getJSONObject(index)
            val url = item.optString("url")
            val text = item.optString("content").ifEmpty { item.optString("raw_content") }
                .replace(Regex("""\s+"""), " ").replace("<", "(").replace(">", ")").take(limit)
            if (!url.startsWith("http") || text.isBlank()) null
            else Source(item.optString("title").ifEmpty { url }.take(200), text, url)
        }
    }
}
