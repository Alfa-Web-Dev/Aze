package ai.skydive.agent.brain

/** Answers that need no model at all, so they are immediate on any phone. */
object InstantReplies {
    private val HELLO = Regex("""(?i)^(hi+|hey+|hello+|namaste|namaskar|नमस्ते)( aze)?[.!]*$""")
    private val SUM = Regex("""(?i)^(?:what is |what's |calculate )?\s*(-?\d{1,12}(?:\.\d{1,6})?)\s*([+\-*/x×÷])\s*(-?\d{1,12}(?:\.\d{1,6})?)\s*(?:kitna (?:hai|hota hai))?\s*[=?]*$""")

    fun reply(message: String): String? {
        val text = message.trim()
        if (HELLO.matches(text)) return if (text.startsWith("नम") || text.startsWith("nam", true)) "Namaste! Kya madad karun?" else "Hi! How can I help?"
        val (a, op, b) = SUM.find(text)?.destructured ?: return null
        val x = a.toBigDecimal()
        val y = b.toBigDecimal()
        val result = when (op) {
            "+" -> x + y
            "-" -> x - y
            "*", "x", "X", "×" -> x * y
            else -> if (y.signum() == 0) return "Can't divide by zero." else x.divide(y, java.math.MathContext(12))
        }
        return result.stripTrailingZeros().toPlainString()
    }
}
