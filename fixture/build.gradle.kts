// Test-only app: launcher entries with Japanese-only names, to try Sagasu on an emulator.
plugins {
    id("com.android.application")
}

android {
    namespace = "jp.example.fixture"
    compileSdk = 36

    defaultConfig {
        applicationId = "jp.example.fixture"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
