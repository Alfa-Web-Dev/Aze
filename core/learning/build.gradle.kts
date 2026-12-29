plugins {
    id("org.jetbrains.kotlin.jvm")
}

dependencies {
    api(project(":core:types"))
    api(project(":core:model"))
    api(project(":core:memory"))
    api(project(":eval"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
}
