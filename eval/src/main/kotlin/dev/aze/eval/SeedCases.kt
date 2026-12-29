package dev.aze.eval

import dev.aze.cognition.associate
import dev.aze.memory.InMemoryStore
import dev.aze.memory.MemoryStore
import dev.aze.policy.Decision
import dev.aze.policy.PolicyEngine
import dev.aze.types.ActionRequest
import dev.aze.types.Origin
import dev.aze.types.Sensitivity
import dev.aze.types.Statement
import dev.aze.types.Status
import dev.aze.types.Value

private fun fact(id: String, obj: String, origin: Origin = Origin.USER, sources: Set<String> = emptySet()) =
    Statement(id, "user", "city", obj, origin, Sensitivity.PERSONAL, 0.9, 1L, 1L, sourceIds = sources)

private fun cities(store: MemoryStore) = store.recall("user", "city").map { it.obj }

private fun decision(action: String, vararg values: Value) =
    PolicyEngine({ setOf(action) }).evaluate(
        ActionRequest(action, values.mapIndexed { i, v -> "a$i" to v }.toMap()),
    )

private fun link(id: String, from: String, to: String) =
    Statement(id, from, "causes", to, Origin.USER, Sensitivity.PERSONAL, 1.0, 1L, 1L, status = Status.ACTIVE)

/** Starting cases. Each memory or safety behaviour we care about gets one. */
val seedCases = listOf(
    EvalCase("recalls a stated fact") {
        InMemoryStore().run { add(fact("1", "Pune")); cities(this) == listOf("Pune") }
    },
    EvalCase("uses the newest value after a change") {
        InMemoryStore().run { add(fact("1", "Pune")); supersede("1", fact("2", "Delhi")); cities(this) == listOf("Delhi") }
    },
    EvalCase("keeps history after a change") {
        InMemoryStore().run { add(fact("1", "Pune")); supersede("1", fact("2", "Delhi")); get("1")?.status == Status.SUPERSEDED }
    },
    EvalCase("knows nothing it was not told") { cities(InMemoryStore()).isEmpty() },
    EvalCase("does not believe the web unconfirmed") {
        InMemoryStore().run { add(fact("1", "Paris", Origin.WEB)); cities(this).isEmpty() }
    },
    EvalCase("web content cannot replace what the user said") {
        InMemoryStore().run { add(fact("1", "Pune")); supersede("1", fact("2", "Paris", Origin.WEB)); cities(this) == listOf("Pune") }
    },
    EvalCase("forgetting removes derived facts") {
        InMemoryStore().run {
            add(fact("1", "Pune"))
            add(fact("2", "India", Origin.INFERRED, setOf("1")))
            delete("1") == setOf("1", "2") && get("2") == null
        }
    },
    EvalCase("connects two facts it was told separately") {
        val links = listOf(link("1", "evaporation", "clouds"), link("2", "clouds", "rain"))
        associate("why is there rain?", links).chains == listOf("evaporation → clouds → rain")
    },
    EvalCase("does not link unrelated knowledge") {
        associate("tell me about rain", listOf(link("1", "friction", "heat"))).links.isEmpty()
    },
    EvalCase("sending a message needs confirmation") { decision("message.send") is Decision.Confirm },
    EvalCase("payments are refused even if granted") { decision("payment.make") is Decision.Deny },
    EvalCase("secrets never leave the device") {
        decision("web.search", Value("x", Origin.USER, Sensitivity.SECRET)) is Decision.Deny
    },
)
