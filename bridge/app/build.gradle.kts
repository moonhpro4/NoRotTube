plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.norottube.bridge"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.norottube.bridge"
        minSdk = 21
        targetSdk = 28
        versionCode = 8
        versionName = "1.7"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
