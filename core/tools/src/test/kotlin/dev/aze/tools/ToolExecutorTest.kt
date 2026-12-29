package dev.aze.tools

import dev.aze.policy.PolicyEngine
import dev.aze.types.ActionRequest
import dev.aze.types.Origin
import dev.aze.types.Sensitivity
import dev.aze.types.Value
import org.junit.Assert.assertEquals
import org.junit.Test

class ToolExecutorTest {
    private var runs = 0
    private val all = setOf("message.send", "reminder.create", "ui.tap", "payment.make")
    private val policy = PolicyEngine({ all }, blockedPackages = setOf("com.example.bank"))

    private fun executor(approve: Boolean) = ToolExecutor(
        policy,
        { _, _ -> approve },
        all.associateWith { Tool { runs++; "ok" } },
    )

    private fun refused(reason: String) = Outcome.Refused(reason)

    @Test fun declinedSensitiveActionDoesNotRun() {
        assertEquals(refused("declined by user"), executor(false).execute(ActionRequest("message.send")))
        assertEquals(0, runs)
    }

    @Test fun approvedSensitiveActionRunsOnce() {
        assertEquals(Outcome.Done("ok"), executor(true).execute(ActionRequest("message.send")))
        assertEquals(1, runs)
    }

    @Test fun forbiddenAndUnknownActionsNeverRun() {
        assertEquals(refused("forbidden action"), executor(true).execute(ActionRequest("payment.make")))
        assertEquals(refused("unknown action"), executor(true).execute(ActionRequest("shell.run")))
        assertEquals(0, runs)
    }

    @Test fun blockedAppCannotBeTouched() {
        val tap = ActionRequest("ui.tap", targetPackage = "com.example.bank")
        assertEquals(refused("app is blocked"), executor(true).execute(tap))
    }

    @Test fun stopButtonHaltsEverything() {
        policy.stop()
        assertEquals(refused("stopped by user"), executor(true).execute(ActionRequest("reminder.create")))
    }

    @Test fun stopPressedDuringConfirmationWins() {
        val executor = ToolExecutor(
            policy,
            { _, _ -> policy.stop(); true },
            mapOf("message.send" to Tool { runs++; "ok" }),
        )
        assertEquals(refused("stopped by user"), executor.execute(ActionRequest("message.send")))
        assertEquals(0, runs)
    }

    @Test fun webTextInAReminderNeedsApproval() {
        val request = ActionRequest(
            "reminder.create",
            mapOf("title" to Value("from a page", Origin.WEB, Sensitivity.PUBLIC)),
        )
        assertEquals(refused("declined by user"), executor(false).execute(request))
    }

    @Test fun ungrantedActionIsRefused() {
        val none = ToolExecutor(PolicyEngine({ emptySet() }), { _, _ -> true }, emptyMap())
        assertEquals(refused("permission not granted"), none.execute(ActionRequest("message.send")))
    }
}
