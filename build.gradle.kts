plugins {
    id("com.android.application") version "9.4.0" apply false
    id("org.jetbrains.kotlin.jvm") version "2.4.21" apply false
}

// Module boundaries from docs/ARCHITECTURE.md. A new dependency must be added here on purpose.
val allowedDependencies = mapOf(
    ":core:types" to emptySet(),
    ":core:model" to setOf(":core:types"),
    ":core:memory" to setOf(":core:types"),
    ":core:policy" to setOf(":core:types"),
    ":core:tools" to setOf(":core:types", ":core:policy"),
    ":core:cognition" to setOf(":core:types", ":core:model", ":core:memory"),
    ":core:learning" to setOf(":core:types", ":core:model", ":core:memory", ":eval"),
    ":eval" to setOf(":core:types", ":core:memory", ":core:policy", ":core:cognition"),
    ":android:app" to setOf(
        ":core:types", ":core:model", ":core:memory", ":core:cognition",
        ":core:tools", ":core:learning", ":core:policy",
    ),
)

val checkModuleRules = tasks.register("checkModuleRules") {
    group = "verification"
    val files = allowedDependencies.keys.associateWith {
        file(it.removePrefix(":").replace(':', '/') + "/build.gradle.kts")
    }
    doLast {
        val pattern = Regex("""project\("([^"]+)"\)""")
        val violations = files.flatMap { (module, buildFile) ->
            pattern.findAll(buildFile.readText())
                .map { it.groupValues[1] }
                .filterNot { it in allowedDependencies.getValue(module) }
                .map { "$module must not depend on $it" }
                .toList()
        }
        check(violations.isEmpty()) { violations.joinToString("\n") }
    }
}

tasks.register("verify") {
    group = "verification"
    dependsOn(checkModuleRules)
}
