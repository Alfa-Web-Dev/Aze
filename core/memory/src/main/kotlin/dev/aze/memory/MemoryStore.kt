package dev.aze.memory

import dev.aze.types.Origin
import dev.aze.types.Statement
import dev.aze.types.Status

interface MemoryStore {
    /** Saves a new statement. Its status is decided by the store, not by the caller. */
    fun add(statement: Statement): Statement
    fun get(id: String): Statement?

    /** Active statements about [subject] and [predicate]. Empty means "I don't know". */
    fun recall(subject: String, predicate: String): List<Statement>

    /** Activates a candidate after the user or independent sources confirm it. */
    fun confirm(id: String): Statement

    /** Closes [oldId] and records its replacement, keeping the history. */
    fun supersede(oldId: String, replacement: Statement): Statement

    /** Erases a statement and everything derived from it. Returns the erased ids. */
    fun delete(id: String): Set<String>
}

/** Reference implementation. The encrypted SQLite store (Phase 2) must pass the same tests. */
class InMemoryStore : MemoryStore {
    private val items = LinkedHashMap<String, Statement>()

    override fun add(statement: Statement): Statement {
        require(statement.id !in items) { "duplicate id ${statement.id}" }
        // Only what the user said or the device observed is trusted on arrival.
        val trusted = statement.origin == Origin.USER || statement.origin == Origin.OBSERVED
        val stored = statement.copy(status = if (trusted) Status.ACTIVE else Status.CANDIDATE)
        items[stored.id] = stored
        return stored
    }

    override fun get(id: String): Statement? = items[id]

    fun all(): List<Statement> = items.values.toList()

    /** Reloads a previously saved statement exactly, status included. Only for persistence. */
    fun restore(statement: Statement) { items[statement.id] = statement }

    override fun recall(subject: String, predicate: String): List<Statement> =
        items.values.filter {
            it.subject == subject && it.predicate == predicate && it.status == Status.ACTIVE
        }

    override fun confirm(id: String): Statement {
        val current = items.getValue(id)
        check(current.status == Status.CANDIDATE) { "only a candidate can be confirmed" }
        return current.copy(status = Status.ACTIVE).also { items[id] = it }
    }

    override fun supersede(oldId: String, replacement: Statement): Statement {
        val old = items.getValue(oldId)
        check(old.status == Status.ACTIVE) { "only an active statement can be superseded" }
        val stored = add(replacement)
        // An unconfirmed replacement must not hide a fact we currently trust.
        if (stored.status == Status.ACTIVE) {
            items[oldId] = old.copy(status = Status.SUPERSEDED, validTo = stored.validFrom)
        }
        return stored
    }

    override fun delete(id: String): Set<String> {
        if (id !in items) return emptySet()
        val doomed = mutableSetOf(id)
        do {
            val more = items.values
                .filter { it.id !in doomed && it.sourceIds.any(doomed::contains) }
                .map { it.id }
            doomed += more
        } while (more.isNotEmpty())
        doomed.forEach { items.remove(it) }
        return doomed
    }
}
