plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.brian.agent"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.brian.agent"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "0.5-alpha"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin {
    jvmToolchain(17)
}
