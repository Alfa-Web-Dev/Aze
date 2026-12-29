pluginManagement {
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

rootProject.name = "aze"

include(
    ":core:types", ":core:model", ":core:memory", ":core:policy",
    ":core:tools", ":core:cognition", ":core:learning",
    ":eval",
    ":android:app",
)
