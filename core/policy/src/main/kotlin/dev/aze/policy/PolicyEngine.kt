package dev.aze.policy

import dev.aze.types.ActionRequest
import dev.aze.types.Origin
import dev.aze.types.Sensitivity

enum class RiskTier { READ_PUBLIC, READ_PERSONAL, REVERSIBLE, SENSITIVE, FORBIDDEN }

sealed interface Decision {
    data object Allow : Decision
    data class Confirm(val request: ActionRequest, val reason: String) : Decision
    data class Deny(val reason: String) : Decision
}

data class AuditEntry(val request: ActionRequest, val decision: Decision)

/**
 * The trusted kernel. Tiers are fixed here, so a model cannot label its own action as harmless,
 * and an action that is not listed is refused.
 */
class PolicyEngine(
    private val grantedActions: () -> Set<String>,
    private val blockedPackages: Set<String> = emptySet(),
) {
    private val log = mutableListOf<AuditEntry>()

    @Volatile
    var stopped: Boolean = false
        private set

    val auditLog: List<AuditEntry> get() = log.toList()

    fun stop() { stopped = true }

    fun resume() { stopped = false }

    fun evaluate(request: ActionRequest): Decision =
        decide(request).also { log += AuditEntry(request, it) }

    private fun decide(request: ActionRequest): Decision {
        if (stopped) return Decision.Deny("stopped by user")
        if (request.targetPackage in blockedPackages) return Decision.Deny("app is blocked")
        val tier = TIERS[request.action] ?: return Decision.Deny("unknown action")
        if (tier == RiskTier.FORBIDDEN) return Decision.Deny("forbidden action")
        if (tier != RiskTier.READ_PUBLIC && request.action !in grantedActions()) {
            return Decision.Deny("permission not granted")
        }
        val values = request.arguments.values
        val leavesDevice = request.action in OUTBOUND
        if (leavesDevice && values.any { it.sensitivity == Sensitivity.SECRET }) {
            return Decision.Deny("secret data may not leave the device")
        }
        if (tier == RiskTier.SENSITIVE) return Decision.Confirm(request, "sensitive action")
        val untrusted = values.any { it.origin == Origin.WEB || it.origin == Origin.INFERRED }
        val personal = values.any { it.sensitivity == Sensitivity.PERSONAL }
        if (leavesDevice && personal) return Decision.Confirm(request, "personal data would leave the device")
        if (tier == RiskTier.REVERSIBLE && untrusted) {
            return Decision.Confirm(request, "uses untrusted content")
        }
        return Decision.Allow
    }

    private companion object {
        val TIERS = mapOf(
            "web.search" to RiskTier.READ_PUBLIC,
            "web.read" to RiskTier.READ_PUBLIC,
            "maps.search" to RiskTier.READ_PUBLIC,
            "calendar.read" to RiskTier.READ_PERSONAL,
            "contacts.read" to RiskTier.READ_PERSONAL,
            "screen.read" to RiskTier.READ_PERSONAL,
            "files.read" to RiskTier.READ_PERSONAL,
            "reminder.create" to RiskTier.REVERSIBLE,
            "draft.create" to RiskTier.REVERSIBLE,
            // These open a screen or make a change the user can undo at once.
            "app.open" to RiskTier.REVERSIBLE,
            "settings.open" to RiskTier.REVERSIBLE,
            "dialer.open" to RiskTier.REVERSIBLE,
            "alarm.set" to RiskTier.REVERSIBLE,
            "timer.set" to RiskTier.REVERSIBLE,
            "torch.set" to RiskTier.REVERSIBLE,
            // Screen control is checked step by step by ScreenGuard instead.
            "ui.tap" to RiskTier.SENSITIVE,
            "ui.type" to RiskTier.SENSITIVE,
            "message.send" to RiskTier.SENSITIVE,
            "content.share" to RiskTier.SENSITIVE,
            "file.delete" to RiskTier.SENSITIVE,
            "app.install" to RiskTier.SENSITIVE,
            "password.enter" to RiskTier.FORBIDDEN,
            "otp.read" to RiskTier.FORBIDDEN,
            "payment.make" to RiskTier.FORBIDDEN,
            "security.change" to RiskTier.FORBIDDEN,
            "permission.grant" to RiskTier.FORBIDDEN,
        )
        val OUTBOUND = setOf("web.search", "web.read", "maps.search", "message.send", "content.share")
    }
}
