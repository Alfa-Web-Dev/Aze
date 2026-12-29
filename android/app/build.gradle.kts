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
        versionCode = 1
        versionName = "0.0.1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core:types"))
    implementation(project(":core:cognition"))
    implementation(project(":core:tools"))
    implementation(project(":core:policy"))
    implementation(project(":core:learning"))
}
