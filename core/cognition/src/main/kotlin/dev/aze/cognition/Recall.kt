package dev.aze.cognition

import dev.aze.memory.activation
import dev.aze.types.Statement
import kotlin.math.exp

/** Splits text into comparable words, keeping Devanagari vowel signs attached. */
fun words(text: String): Set<String> =
    Regex("""[\p{L}\p{M}\p{N}]+""").findAll(text.lowercase()).map { it.value }.toSet()

/** Other words that point at the same kind of fact. */
internal val CUES = mapOf(
    "name" to setOf("name", "naam", "नाम", "who"),
    "city" to setOf("city", "live", "home", "rehta", "rehti", "shehar", "शहर", "weather"),
    "work" to setOf("work", "job", "office", "company", "kaam"),
    "likes" to setOf("like", "likes", "love", "favourite", "favorite", "pasand", "पसंद", "suggest", "recommend"),
    "dislikes" to setOf("dislike", "dislikes", "hate", "nahi", "suggest", "recommend"),
    "note" to setOf("remember", "yaad"),
)

/** Ranks facts by match with the message first, then by how recently and often they were used. */
fun focus(
    message: String,
    facts: List<Statement>,
    useTimes: (String) -> List<Long>,
    now: Long,
    budget: Int = 8,
): List<Statement> {
    val asked = words(message)
    return facts.sortedByDescending { fact ->
        val direct = words(fact.obj).count { it in asked }
        val cued = if (CUES[fact.predicate].orEmpty().any { it in asked }) 1 else 0
        val base = activation(useTimes(fact.id) + fact.recordedAt, now)
        val recency = 1.0 / (1.0 + exp(-base))
        2.0 * direct + cued + recency + if (fact.predicate == "name") 0.5 else 0.0
    }.take(budget)
}
