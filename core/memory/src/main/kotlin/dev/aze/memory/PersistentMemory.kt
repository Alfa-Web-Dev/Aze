package dev.aze.memory

import dev.aze.types.Origin
import dev.aze.types.Sensitivity
import dev.aze.types.Statement
import dev.aze.types.Status
import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** One message in the conversation history. */
data class Episode(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val atMillis: Long,
    val chatId: String = "default",
)

/**
 * Facts, history and usage, saved to one AES-GCM encrypted file after every change.
 * A simple stand-in until the SQLite store arrives; it rewrites the whole file, so history is capped.
 */
class PersistentMemory(
    private val file: File,
    private val key: SecretKey,
    private val maxEpisodes: Int = 2000,
) {
    private var store = InMemoryStore()
    private val history = ArrayList<Episode>()
    private val uses = HashMap<String, List<Long>>()

    init {
        // A file that cannot be read must stop startup, never be silently replaced by an empty one.
        if (file.exists()) load(decrypt(file.readBytes()))
    }

    @Synchronized fun facts(): List<Statement> = store.all().filter { it.status == Status.ACTIVE }

    @Synchronized fun episodes(): List<Episode> = history.toList()

    @Synchronized fun useTimes(id: String): List<Long> = uses[id].orEmpty()

    @Synchronized fun add(statement: Statement): Statement = store.add(statement).also { save() }

    @Synchronized fun supersede(oldId: String, replacement: Statement): Statement =
        store.supersede(oldId, replacement).also { save() }

    @Synchronized fun record(episode: Episode) {
        history += episode
        while (history.size > maxEpisodes) history.removeAt(0)
        save()
    }

    @Synchronized fun markUsed(ids: Collection<String>, atMillis: Long) {
        ids.forEach { uses[it] = (uses[it].orEmpty() + atMillis).takeLast(20) }
        if (ids.isNotEmpty()) save()
    }

    /**
     * Erases a fact, its earlier values and anything derived from them,
     * plus every history message that mentions one of the erased values.
     */
    @Synchronized fun forget(id: String) {
        val target = store.get(id) ?: return
        val related =
            if (target.predicate in SINGLE_VALUED) {
                store.all().filter { it.subject == target.subject && it.predicate == target.predicate }
            } else {
                listOf(target)
            }
        val values = related.map { it.obj }
        val sources = related.flatMap { it.sourceIds }.toSet()
        related.flatMap { store.delete(it.id) }.forEach { uses.remove(it) }
        // Words in a knowledge link are ordinary words, so only its own source message goes.
        val personal = target.subject == "user"
        history.removeAll { e -> e.id in sources || (personal && values.any { mentions(e.text, it) }) }
        save()
    }

    /** Removes one chat's messages. Facts learned in it are kept. */
    @Synchronized fun deleteChat(chatId: String) {
        history.removeAll { it.chatId == chatId }
        save()
    }

    @Synchronized fun eraseAll() {
        store = InMemoryStore()
        history.clear()
        uses.clear()
        save()
    }

    /** Plain text copy of everything, for a backup the user keeps. */
    @Synchronized fun export(): String = buildString {
        appendLine(HEADER)
        store.all().forEach { s ->
            appendLine(
                line(
                    "S", s.id, s.subject, s.predicate, s.obj, s.origin.name, s.sensitivity.name,
                    s.confidence.toString(), s.validFrom.toString(), s.recordedAt.toString(),
                    s.validTo?.toString().orEmpty(), s.status.name, s.sourceIds.joinToString(","),
                ),
            )
        }
        history.forEach { appendLine(line("E", it.id, it.fromUser.toString(), it.text, it.atMillis.toString(), it.chatId)) }
        uses.forEach { (id, times) -> appendLine(line("U", id, times.joinToString(","))) }
    }

    /** Replaces everything with a backup. Nothing changes if the backup cannot be read. */
    @Synchronized fun import(backup: String) {
        load(backup)
        save()
    }

    private fun load(text: String) {
        val rows = text.lineSequence().filter { it.isNotEmpty() }.toList()
        require(rows.firstOrNull() == HEADER) { "not an Aze memory backup" }
        val newStore = InMemoryStore()
        val newHistory = ArrayList<Episode>()
        val newUses = HashMap<String, List<Long>>()
        for (row in rows.drop(1)) {
            val f = row.split('\t').map(::unescape)
            when (f[0]) {
                "S" -> newStore.restore(
                    Statement(
                        id = f[1], subject = f[2], predicate = f[3], obj = f[4],
                        origin = Origin.valueOf(f[5]), sensitivity = Sensitivity.valueOf(f[6]),
                        confidence = f[7].toDouble(), validFrom = f[8].toLong(), recordedAt = f[9].toLong(),
                        validTo = f[10].toLongOrNull(), status = Status.valueOf(f[11]),
                        sourceIds = f[12].split(',').filter { it.isNotEmpty() }.toSet(),
                    ),
                )
                "E" -> newHistory += Episode(f[1], f[2].toBoolean(), f[3], f[4].toLong(), f.getOrElse(5) { "default" })
                "U" -> newUses[f[1]] = f[2].split(',').filter { it.isNotEmpty() }.map { it.toLong() }
                else -> error("unknown record ${f[0]}")
            }
        }
        store = newStore
        history.clear(); history.addAll(newHistory)
        uses.clear(); uses.putAll(newUses)
    }

    private fun save() {
        file.parentFile?.mkdirs()
        val temp = File(file.path + ".tmp")
        temp.outputStream().use { out ->
            out.write(encrypt(export()))
            out.fd.sync()
        }
        check(temp.renameTo(file)) { "could not save memory" }
    }

    private fun encrypt(text: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORM)
        // The provider picks the IV; Android Keystore does not accept one from the caller.
        cipher.init(Cipher.ENCRYPT_MODE, key, SecureRandom())
        val iv = cipher.iv
        return byteArrayOf(iv.size.toByte()) + iv + cipher.doFinal(text.toByteArray(Charsets.UTF_8))
    }

    private fun decrypt(bytes: ByteArray): String {
        val ivSize = bytes[0].toInt()
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 1, ivSize))
        return String(cipher.doFinal(bytes, 1 + ivSize, bytes.size - 1 - ivSize), Charsets.UTF_8)
    }

    companion object {
        /** Predicates that hold one current value; a new value replaces the old one. */
        val SINGLE_VALUED = setOf("name", "city", "work")

        private const val HEADER = "AZE1"
        private const val TRANSFORM = "AES/GCM/NoPadding"

        private fun mentions(text: String, value: String): Boolean =
            Regex(
                "(?<![\\p{L}\\p{M}\\p{N}])" + Regex.escape(value) + "(?![\\p{L}\\p{M}\\p{N}])",
                RegexOption.IGNORE_CASE,
            ).containsMatchIn(text)

        private fun line(vararg fields: String) = fields.joinToString("\t", transform = ::escape)

        private fun escape(s: String) =
            s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")

        private fun unescape(s: String): String {
            val out = StringBuilder()
            var i = 0
            while (i < s.length) {
                if (s[i] == '\\' && i + 1 < s.length) {
                    out.append(when (s[i + 1]) { 't' -> '\t'; 'n' -> '\n'; 'r' -> '\r'; else -> s[i + 1] })
                    i += 2
                } else {
                    out.append(s[i])
                    i++
                }
            }
            return out.toString()
        }
    }
}
