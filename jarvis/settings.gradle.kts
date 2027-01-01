// Kotlin 2.4 metadata requires a newer shrinker than AGP 8.7 bundles.
pluginManagement {
    buildscript {
        repositories { google(); mavenCentral() }
        dependencies { classpath("com.android.tools:r8:9.2.41") }
    }

    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Deepx"
include(":app")

// Aze's own brain, shared with the root project so there is one copy of the code.
include(":core:types", ":core:model", ":core:memory", ":core:cognition")
// Each needs its own directory: a child does not follow its parent when the parent moves.
project(":core").projectDir = file("../core")
listOf("types", "model", "memory", "cognition").forEach { project(":core:$it").projectDir = file("../core/$it") }
