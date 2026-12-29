package dev.aze.cognition

import dev.aze.types.ActionRequest
import dev.aze.types.Observation
import dev.aze.types.Statement

/*
 * Contracts for the cognitive components. Implementations arrive in Phase 3.
 * Note that cognition can only produce ActionRequests; it has no access to tools.
 */

interface Perception {
    suspend fun understand(input: Observation): List<Statement>
}

interface Attention {
    /** The most relevant candidates for the goal that fit within [budget] items. */
    fun focus(goal: String, candidates: List<Statement>, budget: Int): List<Statement>
}

data class Draft(
    val answer: String,
    val evidence: List<Statement>,
    val actions: List<ActionRequest> = emptyList(),
)

interface Reasoner {
    suspend fun reason(goal: String, context: List<Statement>): Draft
}

sealed interface Verdict {
    data class Accept(val confidence: Double) : Verdict
    data class Revise(val problem: String) : Verdict
    data class Abstain(val reason: String) : Verdict
}

interface Metacognition {
    suspend fun review(goal: String, draft: Draft): Verdict
}
