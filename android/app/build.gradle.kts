plugins {
    id("com.android.application")
}

android {
    namespace = "dev.aze.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.aze.app"
        minSdk = 31
        targetSdk = 37
        versionCode = 8
        versionName = "0.7.0"
        ndk { abiFilters += "arm64-v8a" }
    }

    // A fixed key lets a new build install over the old one without losing memory.
    // CI provides it from repository secrets; without them the normal debug key is used.
    System.getenv("AZE_KEYSTORE")?.let { path ->
        signingConfigs.getByName("debug") {
            storeFile = file(path)
            storePassword = System.getenv("AZE_KEYSTORE_PASSWORD")
            keyAlias = "aze"
            keyPassword = System.getenv("AZE_KEYSTORE_PASSWORD")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core:types"))
    implementation(project(":core:model"))
    implementation(project(":core:memory"))
    implementation(project(":core:cognition"))
    implementation(project(":core:tools"))
    implementation(project(":core:policy"))
    implementation(project(":core:learning"))
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}
