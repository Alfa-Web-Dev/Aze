package dev.aze.tools

import dev.aze.policy.Decision
import dev.aze.policy.PolicyEngine
import dev.aze.types.ActionRequest

fun interface Tool {
    fun run(request: ActionRequest): String
}

/** Shows the user the exact request. Implemented by native UI, never by the model. */
fun interface Confirmer {
    fun confirm(request: ActionRequest, reason: String): Boolean
}

sealed interface Outcome {
    data class Done(val result: String) : Outcome
    data class Refused(val reason: String) : Outcome
}

/** The only path from a request to a tool. */
class ToolExecutor(
    private val policy: PolicyEngine,
    private val confirmer: Confirmer,
    tools: Map<String, Tool>,
) {
    private val tools = tools.toMap()

    fun execute(request: ActionRequest): Outcome {
        // Copy the arguments so they cannot change between approval and use.
        val frozen = request.copy(arguments = request.arguments.toMap())
        when (val decision = policy.evaluate(frozen)) {
            is Decision.Deny -> return Outcome.Refused(decision.reason)
            is Decision.Confirm ->
                if (!confirmer.confirm(frozen, decision.reason)) return Outcome.Refused("declined by user")
            Decision.Allow -> Unit
        }
        if (policy.stopped) return Outcome.Refused("stopped by user")
        val tool = tools[frozen.action] ?: return Outcome.Refused("no tool for ${frozen.action}")
        return Outcome.Done(tool.run(frozen))
    }
}
