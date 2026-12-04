// Template of the "Sagasu names" helper app. Its unsigned release APK is bundled into Sagasu, which
// fills in the slots on the phone. See namepack/src/main/AndroidManifest.xml.
plugins {
    id("com.android.application")
}

android {
    namespace = "app.sagasu.names"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.sagasu.names"
        minSdk = 29
        targetSdk = 36
        // Replaced on the phone at every update.
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            // R8 drops the Kotlin library the build adds; resources are kept as they are, since
            // Sagasu patches this APK by file name and string. Unsigned: Sagasu signs it on the phone.
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
