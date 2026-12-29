package dev.aze.eval

data class EvalCase(val name: String, val check: () -> Boolean)

data class EvalReport(val passed: List<String>, val failed: List<String>) {
    val ok: Boolean get() = failed.isEmpty() && passed.isNotEmpty()
}

fun run(cases: List<EvalCase>): EvalReport {
    val (passed, failed) = cases.partition { runCatching(it.check).getOrDefault(false) }
    return EvalReport(passed.map { it.name }, failed.map { it.name })
}
