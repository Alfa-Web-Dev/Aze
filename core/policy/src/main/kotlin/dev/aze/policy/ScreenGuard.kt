package dev.aze.policy

import dev.aze.types.Element
import dev.aze.types.Screen
import dev.aze.types.Step

/**
 * Trusted rules for acting on other apps. The user approves a task once; these rules still stop
 * it at money and secrets, and ask again before anything that reaches another person or
 * cannot be undone. The model cannot change them.
 */
object ScreenGuard {
    sealed interface Verdict {
        data object Allow : Verdict
        data class Ask(val question: String) : Verdict
        data class Deny(val reason: String) : Verdict
    }

    private val MONEY_AND_KEYS = listOf(
        "bank", "pay", "upi", "wallet", "paisa", "bhim", "sbi", "hdfc", "icici", "axis", "kotak", "zerodha",
        "groww", "upstox", "dreamplug", "authenticator", "password", "lastpass", "bitwarden", "keepass",
    )
    // Where permissions, security and installs are decided.
    private val SYSTEM = listOf("com.android.settings", "permissioncontroller", "packageinstaller", "securitycenter")

    private fun words(pattern: String) = Regex("""(?<![\p{L}])(?:$pattern)(?![\p{L}])""", RegexOption.IGNORE_CASE)
    private val FORBIDDEN = words("pay|pay now|payment|buy|buy now|purchase|otp|password|passcode|pin|cvv|भुगतान")
    private val RISKY = words(
        "send|delete|remove|erase|clear|post|publish|share|upload|install|uninstall|update|call|submit|confirm|" +
            "order|place order|book|ok|okay|yes|allow|accept|agree|block|report|log ?out|sign out|follow|unfollow|" +
            "subscribe|bhejo|भेजें|हटाएं",
    )

    fun check(screen: Screen, step: Step): Verdict {
        // Leaving is always safe.
        if (step is Step.Back || step is Step.Home || step is Step.Open || step is Step.Done) return Verdict.Allow
        val app = screen.app.lowercase()
        if (app == "dev.aze.app") return Verdict.Deny("Aze khud ko control nahi karta")
        if (MONEY_AND_KEYS.any { it in app }) return Verdict.Deny("payment, bank aur password apps ko nahi chhoota")
        if (SYSTEM.any { it in app }) return Verdict.Deny("system settings aur permission screens ko nahi chhoota")
        if (screen.elements.any { it.password }) return Verdict.Deny("password wali screen hai")
        return when (step) {
            is Step.Scroll -> Verdict.Allow
            is Step.Tap -> element(screen, step.index) { tapped(it) }
            is Step.Type -> element(screen, step.index) {
                if (!it.editable) Verdict.Deny("wahan likha nahi ja sakta")
                else if (FORBIDDEN.containsMatchIn(it.label)) Verdict.Deny("secret wala box hai")
                else Verdict.Allow
            }
            else -> Verdict.Allow
        }
    }

    private fun element(screen: Screen, index: Int, rule: (Element) -> Verdict) =
        screen.elements.firstOrNull { it.index == index }?.let(rule) ?: Verdict.Deny("screen par woh cheez nahi hai")

    private fun tapped(element: Element): Verdict = when {
        // Tapping into a text box only places the cursor, whatever its hint says.
        element.editable -> Verdict.Allow
        FORBIDDEN.containsMatchIn(element.label) -> Verdict.Deny("\"${element.label.take(40)}\" aap khud dabaiye")
        element.label.isBlank() -> Verdict.Ask("Bina naam wala button dabaun?")
        RISKY.containsMatchIn(element.label) -> Verdict.Ask("\"${element.label.take(60)}\" dabaun?")
        else -> Verdict.Allow
    }
}
