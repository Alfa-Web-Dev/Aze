package dev.aze.learning

/** A change that self-improvement would like to make. */
data class Proposal(val summary: String, val changedPaths: List<String>)

/** Rejects proposals that touch the parts self-improvement must never change. */
object ProposalGuard {
    private val protectedPrefixes = listOf("core/policy/", "core/learning/", "eval/", ".github/", "gradle/")
    private val protectedFiles =
        setOf("build.gradle.kts", "settings.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat")

    fun violations(proposal: Proposal): List<String> = proposal.changedPaths.filter { path ->
        val parts = path.split('/')
        // Anything that is not a plain repository-relative path is rejected outright.
        path.startsWith("/") || '\\' in path || parts.any { it == ".." || it == "." || it.isEmpty() } ||
            protectedPrefixes.any { path.lowercase().startsWith(it) } ||
            parts.last().lowercase() in protectedFiles ||
            parts.last() == "AndroidManifest.xml"
    }
}
