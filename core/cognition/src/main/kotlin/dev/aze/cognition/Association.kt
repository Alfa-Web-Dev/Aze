package dev.aze.cognition

import dev.aze.types.Statement

/** The form of a concept used to join links: no articles, simple English plurals folded. */
fun concept(text: String): String =
    Regex("""[\p{L}\p{M}\p{N}]+""").findAll(text.lowercase())
        .map { it.value }
        .filterNot { it in setOf("a", "an", "the") }
        .map { if (it.length > 3 && it.endsWith("s") && !it.endsWith("ss")) it.dropLast(1) else it }
        .joinToString(" ")

data class Association(
    /** Taught links reached from the message, strongest first. */
    val links: List<Statement>,
    /** Cause and requirement paths ending at something the message mentions. */
    val chains: List<String>,
)

private val CAUSAL = setOf("causes", "requires", "precedes")

/**
 * Spreading activation over the taught knowledge graph: concepts named in the message start
 * at full strength, and each step along a link passes on a fraction of it.
 */
fun associate(
    message: String,
    knowledge: List<Statement>,
    maxSteps: Int = 4,
    decay: Double = 0.6,
    budget: Int = 12,
): Association {
    val said = " " + concept(message) + " "
    val ends = knowledge.associateWith { concept(it.subject) to concept(it.obj) }
    val nodes = ends.values.flatMap { listOf(it.first, it.second) }.toSet()
    val seeds = nodes.filter { it.isNotEmpty() && " $it " in said }

    val strength = HashMap<String, Double>()
    seeds.forEach { strength[it] = 1.0 }
    var frontier: Set<String> = seeds.toSet()
    repeat(maxSteps) {
        val next = HashSet<String>()
        for ((from, to) in ends.values) {
            for ((here, there) in listOf(from to to, to to from)) {
                if (here !in frontier) continue
                val passed = strength.getValue(here) * decay
                if (passed > (strength[there] ?: 0.0)) {
                    strength[there] = passed
                    next += there
                }
            }
        }
        frontier = next
    }

    val links = knowledge
        .map { statement ->
            val (from, to) = ends.getValue(statement)
            statement to maxOf(strength[from] ?: 0.0, strength[to] ?: 0.0)
        }
        .filter { it.second > 0.0 }
        .sortedByDescending { it.second }
        .take(budget)
        .map { it.first }

    return Association(links, seeds.flatMap { chainsTo(it, links, maxSteps) }.distinct().take(5))
}

/** Walks causal links backwards from [target]. Never revisits a concept, so loops end. */
private fun chainsTo(target: String, links: List<Statement>, maxSteps: Int): List<String> {
    val causal = links.filter { it.predicate in CAUSAL }

    /** "a requires b" runs from b to a; the others run from subject to object. */
    fun cause(s: Statement) = if (s.predicate == "requires") s.obj else s.subject
    fun effect(s: Statement) = if (s.predicate == "requires") s.subject else s.obj

    val found = ArrayList<String>()
    fun walk(node: String, path: List<String>, seen: Set<String>) {
        if (found.size >= 5) return
        val before = causal.filter { concept(effect(it)) == node && concept(cause(it)) !in seen }
        if (before.isEmpty() || path.size > maxSteps) {
            if (path.size > 2) found += path.joinToString(" → ")
            return
        }
        before.forEach { walk(concept(cause(it)), listOf(cause(it)) + path, seen + concept(cause(it))) }
    }
    val name = causal.firstOrNull { concept(effect(it)) == target }?.let(::effect) ?: return emptyList()
    walk(target, listOf(name), setOf(target))
    return found
}
