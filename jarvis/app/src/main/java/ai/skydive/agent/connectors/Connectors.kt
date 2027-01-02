package ai.skydive.agent.connectors

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.net.URI
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.json.*

data class Connector(val name: String, val url: String, val token: String, val tools: List<McpTool>)

/** Connected services. The file, which holds access tokens, is encrypted with a key kept by Android. */
object Connectors {
    const val GITHUB_NAME = "GitHub"
    const val GITHUB_URL = "https://api.githubcopilot.com/mcp/"
    private const val FILE = "aze_connectors.bin"
    private const val ALIAS = "aze-connectors"

    /** Replaced in unit tests, which have no Android Keystore. */
    @Volatile internal var keyProvider: () -> SecretKey = ::keystoreKey
    private var cache: List<Connector>? = null

    internal fun resetForTest(context: Context) = synchronized(this) {
        File(context.filesDir, FILE).delete()
        cache = null
    }

    internal fun forgetCache() = synchronized(this) { cache = null }

    fun all(context: Context): List<Connector> = synchronized(this) {
        cache ?: runCatching { read(File(context.filesDir, FILE)) }.getOrDefault(emptyList()).also { cache = it }
    }

    /** Talks to the server first, so only a working connection is saved. Call from a background thread. */
    fun connect(context: Context, name: String, url: String, token: String, http: HttpPost = Https): Result<Connector> =
        runCatching {
            val label = name.trim().take(40)
            val address = url.trim()
            require(label.length >= 2) { "Give the connection a name." }
            val uri = runCatching { URI(address) }.getOrNull()
            require(uri?.scheme == "https" && !uri.host.isNullOrEmpty()) { "The address must start with https://" }
            val key = token.trim()
            require(key.none { it.isWhitespace() }) { "The token must not contain spaces." }
            val tools = McpClient(address, key, http).listTools()
            require(tools.isNotEmpty()) { "Connected, but the server offers no tools." }
            val connector = Connector(label, address, key, tools)
            synchronized(this) {
                save(context, all(context).filterNot { it.name.equals(label, true) } + connector)
            }
            connector
        }

    fun remove(context: Context, name: String) = synchronized(this) {
        save(context, all(context).filterNot { it.name.equals(name, true) })
    }

    private fun save(context: Context, list: List<Connector>) {
        val json = JsonArray(
            list.map { c ->
                buildJsonObject {
                    put("name", c.name)
                    put("url", c.url)
                    put("token", c.token)
                    putJsonArray("tools") {
                        c.tools.forEach { t ->
                            addJsonObject {
                                put("name", t.name)
                                put("description", t.description)
                                put("schema", t.schema)
                                put("readOnly", t.readOnly)
                            }
                        }
                    }
                }
            },
        ).toString()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider())
        val iv = cipher.iv
        val target = File(context.filesDir, FILE)
        val temporary = File(context.filesDir, "$FILE.tmp")
        temporary.writeBytes(byteArrayOf(iv.size.toByte()) + iv + cipher.doFinal(json.toByteArray()))
        check(temporary.renameTo(target)) { "Could not save the connection." }
        cache = list
    }

    private fun read(file: File): List<Connector> {
        if (!file.exists()) return emptyList()
        val bytes = file.readBytes()
        val size = bytes[0].toInt()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keyProvider(), GCMParameterSpec(128, bytes, 1, size))
        val json = String(cipher.doFinal(bytes, 1 + size, bytes.size - 1 - size))
        return Json.parseToJsonElement(json).jsonArray.map { element ->
            val c = element.jsonObject
            Connector(
                c.getValue("name").jsonPrimitive.content,
                c.getValue("url").jsonPrimitive.content,
                c.getValue("token").jsonPrimitive.content,
                c.getValue("tools").jsonArray.map { toolElement ->
                    val t = toolElement.jsonObject
                    McpTool(
                        t.getValue("name").jsonPrimitive.content,
                        t.getValue("description").jsonPrimitive.content,
                        t.getValue("schema").jsonObject,
                        t.getValue("readOnly").jsonPrimitive.boolean,
                    )
                },
            )
        }
    }

    private fun keystoreKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }
            .generateKey()
    }
}
