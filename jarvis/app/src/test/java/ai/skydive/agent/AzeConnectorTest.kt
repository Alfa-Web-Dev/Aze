package ai.skydive.agent

import ai.skydive.agent.connectors.*
import ai.skydive.agent.core.AgentPrefs
import ai.skydive.agent.core.BrainProviderType
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import javax.crypto.KeyGenerator
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AzeConnectorTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val called = mutableListOf<String>()

    /** Pretends to be both the MCP server and the AI service. */
    private fun fake(toolToCall: String) = HttpPost { url, headers, body ->
        val sent = Json.parseToJsonElement(body).jsonObject
        if (url.endsWith("chat/completions")) {
            val messages = sent.getValue("messages").jsonArray
            val done = messages.last().jsonObject.getValue("role").jsonPrimitive.content == "tool"
            val message = if (done) {
                """{"role":"assistant","content":"Result: ${messages.last().jsonObject.getValue("content").jsonPrimitive.content}"}"""
            } else {
                """{"role":"assistant","tool_calls":[{"id":"1","type":"function","function":{"name":"$toolToCall","arguments":"{}"}}]}"""
            }
            HttpReply(200, emptyMap(), """{"choices":[{"message":$message}]}""")
        } else {
            assertEquals("Bearer secret", headers["Authorization"])
            val id = sent["id"]?.jsonPrimitive?.content
            val result = when (sent.getValue("method").jsonPrimitive.content) {
                "tools/list" -> """{"tools":[{"name":"list_issues","annotations":{"readOnlyHint":true},"inputSchema":{"type":"object"}},{"name":"create_issue","inputSchema":{"type":"object"}}]}"""
                "tools/call" -> {
                    called.add(sent.getValue("params").jsonObject.getValue("name").jsonPrimitive.content)
                    """{"content":[{"type":"text","text":"ok"}]}"""
                }
                else -> "{}"
            }
            // Answer as an event stream, as real servers may.
            HttpReply(200, mapOf("mcp-session-id" to "s"), "event: message\ndata: {\"jsonrpc\":\"2.0\",\"id\":${id ?: 0},\"result\":$result}\n")
        }
    }

    @Before fun setUp() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        Connectors.keyProvider = { key }
        Connectors.resetForTest(context)
        AgentPrefs.setBrainProvider(context, BrainProviderType.GROQ_FREE)
        AgentPrefs.setBrainApiKey(context, "gsk_test_key_0123456789012345")
        Connectors.connect(context, "GitHub", Connectors.GITHUB_URL, "secret", fake("x")).getOrThrow()
    }

    @Test fun savedEncryptedAndOnlyUsedWhenAsked() {
        Connectors.forgetCache()
        assertEquals(2, Connectors.all(context).single().tools.size)
        val raw = java.io.File(context.filesDir, "aze_connectors.bin").readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(raw.contains("secret"))
        assertTrue(ConnectorAgent.wants(context, "list my github issues"))
        assertFalse(ConnectorAgent.wants(context, "open github"))
        assertFalse(ConnectorAgent.wants(context, "what is the time"))
        assertTrue(Connectors.connect(context, "Bad", "http://x.example", "", fake("x")).isFailure)
    }

    @Test fun readOnlyToolsRunWithoutAsking() = runBlocking {
        assertEquals("Result: ok", ConnectorAgent.run(context, "list github issues", fake("list_issues")))
        assertEquals(listOf("list_issues"), called)
    }

    @Test fun changesWaitForApproval() = runBlocking {
        for (approved in listOf(false, true)) {
            val turn = async { ConnectorAgent.run(context, "create a github issue", fake("create_issue")) }
            while (ConnectorAgent.approval.value == null) delay(10)
            assertTrue(called.isEmpty())
            ConnectorAgent.answer(ConnectorAgent.approval.value!!.id, approved)
            val reply = turn.await()
            assertEquals(approved, called.contains("create_issue"))
            if (!approved) assertTrue(reply, reply.contains("did not approve"))
        }
    }
}

class AzeInstantRepliesTest {
    @Test fun sumsAndGreetingsNeedNoModel() {
        val reply = ai.skydive.agent.brain.InstantReplies::reply
        assertEquals("540", reply("12 x 45"))
        assertEquals("2.5", reply("what is 5/2?"))
        assertEquals("Hi! How can I help?", reply("Hello"))
        assertNull(reply("call 98765"))
        assertNull(reply("hello, open youtube"))
    }
}
