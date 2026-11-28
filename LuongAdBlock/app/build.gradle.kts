plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "vn.luong.adblock"
    compileSdk = 35
    defaultConfig {
        applicationId = "vn.luong.adblock"
        minSdk = 23
        targetSdk = 32
        versionCode = 1
        versionName = "1.0.0"
    }
}
