package dev.aze.app

import dev.aze.cognition.Direct
import dev.aze.cognition.ScreenPlanner
import dev.aze.model.ModelGateway
import dev.aze.tools.ScreenDevice
import dev.aze.tools.Outcome
import dev.aze.tools.ScreenTask
import dev.aze.tools.ToolExecutor
import dev.aze.types.ActionRequest
import dev.aze.types.Origin
import dev.aze.types.Screen
import dev.aze.types.Sensitivity
import dev.aze.types.Step
import dev.aze.types.Value
import kotlinx.coroutines.runBlocking

/** Runs one screen command or task. Everything here blocks, so call it off the main thread. */
class ScreenControl(
    private val service: AzeAccessService,
    private val actions: ToolExecutor,
    private val stopped: () -> Boolean,
    private val report: (String) -> Unit,
) {
    private val device = object : ScreenDevice {
        override fun read(): Screen? = service.read()

        override fun perform(step: Step): Boolean {
            if (step !is Step.Open) return service.perform(step)
            val request = ActionRequest("app.open", mapOf("name" to Value(step.app, Origin.USER, Sensitivity.PUBLIC)))
            val outcome = actions.execute(request)
            return outcome is Outcome.Done && outcome.result.endsWith("khol raha hoon.")
        }

        override fun settle() = Thread.sleep(1200)
    }

    private val task = ScreenTask(device, service::ask, stopped, report)

    fun direct(command: Direct): String = task.run { screen, history ->
        if (history.isNotEmpty()) return@run Step.Done("Ho gaya.")
        when (command) {
            is Direct.Move -> command.step
            is Direct.Tap -> ScreenPlanner.find(screen, command.target)?.let { Step.Tap(it.index) }
                ?: Step.Done("\"${command.target}\" screen par nahi mila.")
            is Direct.Type -> screen.elements.firstOrNull { it.editable }?.let { Step.Type(it.index, command.text) }
                ?: Step.Done("Likhne wala box nahi mila.")
        }
    }

    /** A task with several steps, planned by the model. The user approves it once before it starts. */
    fun goal(goal: String, model: ModelGateway): String {
        if (!service.ask("Yeh kaam karun?\n\n\"$goal\"\n\nRokne ke liye ■ dabayein.")) return "Theek hai, nahi kiya."
        return task.run { screen, history ->
            ScreenPlanner.parse(runBlocking { model.generate(ScreenPlanner.prompt(goal, screen, history)) })
        }
    }
}
