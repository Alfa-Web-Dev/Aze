package ai.skydive.agent.connectors

import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.serialization.json.*

/** One tool a connected server offers. [readOnly] is the server's own statement that it changes nothing. */
data class McpTool(val name: String, val description: String, val schema: JsonObject, val readOnly: Boolean)

class McpException(message: String) : Exception(message)

data class HttpReply(val code: Int, val headers: Map<String, String>, val body: String)

fun interface HttpPost {
    fun post(url: String, headers: Map<String, String>, body: String): HttpReply
}

/** Plain HTTPS POST. Redirects are refused so a token is never carried to another host. */
object Https : HttpPost {
    private const val MAX_CHARS = 2_000_000

    override fun post(url: String, headers: Map<String, String>, body: String): HttpReply {
        require(url.startsWith("https://")) { "Only https addresses are allowed." }
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = 10_000
            connection.readTimeout = 45_000
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            connection.outputStream.use { it.write(body.toByteArray()) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readLimited(headers["Accept"]?.contains("event-stream") == true) }
            val replyHeaders = connection.headerFields.entries
                .filter { it.key != null }
                .associate { it.key.lowercase() to it.value.joinToString(",") }
            HttpReply(code, replyHeaders, text.orEmpty())
        } finally {
            connection.disconnect()
        }
    }

    /** An event stream may stay open after the answer, so stop at the first message that carries one. */
    private fun BufferedReader.readLimited(events: Boolean): String {
        val out = StringBuilder()
        while (out.length < MAX_CHARS) {
            val line = readLine() ?: break
            out.appendLine(line)
            if (events && line.startsWith("data:") && ("\"result\"" in line || "\"error\"" in line)) break
        }
        return out.toString()
    }
}

/**
 * A small client for the Model Context Protocol over Streamable HTTP, the same way desktop
 * assistants connect to GitHub and other services.
 */
class McpClient(private val url: String, private val token: String, private val http: HttpPost = Https) {
    private var session: String? = null
    private var ready = false
    private var nextId = 1

    private fun headers(): Map<String, String> = buildMap {
        put("Content-Type", "application/json")
        put("Accept", "application/json, text/event-stream")
        put("User-Agent", "Aze")
        if (token.isNotEmpty()) put("Authorization", "Bearer $token")
        session?.let { put("Mcp-Session-Id", it) }
        if (ready) put("MCP-Protocol-Version", VERSION)
    }

    private fun rpc(method: String, params: JsonObject): JsonObject {
        val id = nextId++
        val request = buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        }
        val reply = http.post(url, headers(), request.toString())
        when {
            reply.code == 401 || reply.code == 403 -> throw McpException("The server refused the token.")
            reply.code !in 200..299 -> throw McpException("The server answered with error ${reply.code}.")
        }
        reply.headers["mcp-session-id"]?.let { session = it }
        val message = messages(reply.body).firstOrNull { (it["id"] as? JsonPrimitive)?.content == id.toString() }
            ?: throw McpException("The server's answer could not be read.")
        (message["error"] as? JsonObject)?.let {
            throw McpException((it["message"] as? JsonPrimitive)?.content?.take(200) ?: "The server reported an error.")
        }
        return message["result"] as? JsonObject ?: JsonObject(emptyMap())
    }

    private fun messages(body: String): List<JsonObject> {
        val text = body.trim()
        val parts = if (text.startsWith("{")) listOf(text) else
            text.lineSequence().filter { it.startsWith("data:") }.map { it.removePrefix("data:").trim() }.toList()
        return parts.mapNotNull { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }
    }

    private fun connect() {
        if (ready) return
        rpc(
            "initialize",
            buildJsonObject {
                put("protocolVersion", VERSION)
                putJsonObject("capabilities") {}
                putJsonObject("clientInfo") {
                    put("name", "Aze")
                    put("version", "1")
                }
            },
        )
        ready = true
        http.post(url, headers(), """{"jsonrpc":"2.0","method":"notifications/initialized"}""")
    }

    fun listTools(): List<McpTool> {
        connect()
        val tools = mutableListOf<McpTool>()
        var cursor: String? = null
        var pages = 0
        do {
            val result = rpc("tools/list", buildJsonObject { cursor?.let { put("cursor", it) } })
            (result["tools"] as? JsonArray).orEmpty().forEach { element ->
                val tool = element as? JsonObject ?: return@forEach
                val name = (tool["name"] as? JsonPrimitive)?.content ?: return@forEach
                tools.add(
                    McpTool(
                        name = name,
                        description = (tool["description"] as? JsonPrimitive)?.content.orEmpty().take(600),
                        schema = tool["inputSchema"] as? JsonObject ?: JsonObject(emptyMap()),
                        readOnly = ((tool["annotations"] as? JsonObject)?.get("readOnlyHint") as? JsonPrimitive)
                            ?.booleanOrNull == true,
                    ),
                )
            }
            cursor = (result["nextCursor"] as? JsonPrimitive)?.contentOrNull
        } while (cursor != null && ++pages < 10)
        return tools
    }

    fun callTool(name: String, arguments: JsonObject): String {
        connect()
        val result = rpc(
            "tools/call",
            buildJsonObject {
                put("name", name)
                put("arguments", arguments)
            },
        )
        val text = (result["content"] as? JsonArray).orEmpty().mapNotNull { element ->
            val part = element as? JsonObject ?: return@mapNotNull null
            (part["text"] as? JsonPrimitive)?.content
                ?: ((part["resource"] as? JsonObject)?.get("text") as? JsonPrimitive)?.content
        }.joinToString("\n").ifBlank { result["structuredContent"]?.toString().orEmpty() }
        val failed = (result["isError"] as? JsonPrimitive)?.booleanOrNull == true
        return if (failed) "The tool failed: $text" else text
    }

    private companion object {
        const val VERSION = "2025-06-18"
    }
}
