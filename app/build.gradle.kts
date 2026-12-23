plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.volkangercek.asistan"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.volkangercek.asistan"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        // "Cevabı bildir" raporlarının POST edildiği https adresi
        buildConfigField("String", "REPORT_URL", "\"${System.getenv("REPORT_URL").orEmpty()}\"")
    }
    buildFeatures { buildConfig = true }
    val keystore = System.getenv("KEYSTORE_FILE")
    if (keystore != null) {
        signingConfigs {
            create("release") {
                storeFile = file(keystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
        buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("release") } }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
