package dev.aze.tools

import dev.aze.policy.ScreenGuard
import dev.aze.types.Screen
import dev.aze.types.Step

/** The phone as the task loop sees it. */
interface ScreenDevice {
    /** What is on screen now, or null if it cannot be read. */
    fun read(): Screen?
    fun perform(step: Step): Boolean
    /** Waits for the screen to react. */
    fun settle()
}

/** Look, decide, check, act, repeat. Every step passes [ScreenGuard] before it reaches the device. */
class ScreenTask(
    private val device: ScreenDevice,
    private val ask: (String) -> Boolean,
    private val stopped: () -> Boolean,
    private val report: (String) -> Unit = {},
    private val maxSteps: Int = 15,
) {
    fun run(planner: (Screen, List<String>) -> Step?): String {
        val history = mutableListOf<String>()
        var confused = 0
        repeat(maxSteps) {
            if (stopped()) return "Rok diya."
            val screen = device.read() ?: return "Screen padh nahi paya."
            val step = planner(screen, history)
            if (stopped()) return "Rok diya."
            if (step == null) {
                if (++confused == 3) return "Samajh nahi aaya aage kya karun, isliye ruk gaya."
                history += "(the reply was not one of the allowed commands)"
                return@repeat
            }
            if (step is Step.Done) return step.message.ifBlank { "Ho gaya." }
            val line = describe(screen, step)
            if (history.takeLast(2) == listOf(line, line)) return "Ek hi step baar-baar aa raha tha, isliye ruk gaya."
            // The screen may have changed while the model was thinking.
            val now = device.read() ?: return "Screen padh nahi paya."
            // Only the target has to be unchanged; clocks and videos change all the time.
            if (now.app != screen.app || target(now, step) != target(screen, step)) return@repeat
            when (val verdict = ScreenGuard.check(now, step)) {
                is ScreenGuard.Verdict.Deny -> return "Ruk gaya: ${verdict.reason}."
                is ScreenGuard.Verdict.Ask -> if (!ask(verdict.question)) return "Aapne mana kiya, ruk gaya."
                ScreenGuard.Verdict.Allow -> Unit
            }
            if (stopped()) return "Rok diya."
            report(line)
            history += if (device.perform(step)) line else "$line (failed)"
            device.settle()
        }
        return "$maxSteps steps ho gaye, kaam poora nahi hua."
    }

    private fun target(screen: Screen, step: Step): String? {
        val index = when (step) {
            is Step.Tap -> step.index
            is Step.Type -> step.index
            else -> return null
        }
        return screen.elements.firstOrNull { it.index == index }?.label
    }

    private fun describe(screen: Screen, step: Step): String {
        fun label(index: Int) = screen.elements.firstOrNull { it.index == index }?.label?.take(40).orEmpty()
        return when (step) {
            is Step.Tap -> "Tap: ${label(step.index)}"
            is Step.Type -> "Likha: ${step.text.take(60)}"
            is Step.Scroll -> if (step.down) "Neeche scroll" else "Upar scroll"
            Step.Back -> "Peeche"
            Step.Home -> "Home"
            is Step.Open -> "Khola: ${step.app}"
            is Step.Done -> step.message
        }
    }
}
