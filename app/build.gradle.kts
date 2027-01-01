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
        versionCode = 12
        versionName = "1.2-agent-preview"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation("dev.ffmpegkit-maintained:llama-android:0.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
kotlin { jvmToolchain(17) }
