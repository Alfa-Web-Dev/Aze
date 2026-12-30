package dev.aze.app

import dev.aze.tools.Tool
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** The only code in Aze that touches the network. It can reach these two free services and nothing else. */
object WebResearch {
    val tool = Tool { request ->
        val query = URLEncoder.encode(request.arguments.getValue("query").text, "UTF-8")
        val url = when (val source = request.arguments.getValue("source").text) {
            "news" -> "https://news.google.com/rss/search?q=$query&hl=en-IN&gl=IN&ceid=IN:en"
            "en", "hi" -> "https://$source.wikipedia.org/w/api.php?action=query&format=xml&generator=search" +
                "&gsrsearch=$query&gsrlimit=3&prop=extracts&exintro=1&explaintext=1&exlimit=3"
            else -> error("unknown source")
        }
        fetch(url)
    }

    private fun fetch(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 6_000
        connection.readTimeout = 8_000
        connection.setRequestProperty("User-Agent", "Aze/0.4 (personal assistant; github.com/Alfa-Web-Dev/Aze)")
        try {
            check(connection.responseCode == 200) { "server replied ${connection.responseCode}" }
            val output = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    check(output.size() <= 1_000_000) { "reply too large" }
                }
            }
            return output.toString("UTF-8")
        } finally {
            connection.disconnect()
        }
    }
}
