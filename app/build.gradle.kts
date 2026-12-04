plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.sagasu"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.sagasu"
        // android.icu.text.Transliterator (kana -> romaji) needs Android 10.
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Personal sideloaded app: sign the fast release build with the local debug key.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.1")
    // Signs the "Sagasu names" helper app on the phone.
    implementation("com.android.tools.build:apksig:9.5.3")

    testImplementation("junit:junit:4.13.2")
    // Same transliteration rules as android.icu, so the search tests run on the JVM.
    testImplementation("com.ibm.icu:icu4j:79.1")
    // A throwaway signing certificate for the helper-app tests.
    testImplementation("org.bouncycastle:bcpkix-jdk18on:1.87")
}

// The "Sagasu names" template (namepack module) is shipped inside Sagasu as an asset.
val namePackTemplate = project(":namepack").layout.buildDirectory
    .file("outputs/apk/release/namepack-release-unsigned.apk")

abstract class BundleNamePackTemplate : DefaultTask() {
    @get:InputFile
    abstract val template: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val dir = outputDir.get().asFile
        dir.deleteRecursively()
        dir.mkdirs()
        template.get().asFile.copyTo(dir.resolve("namepack-template.apk"))
    }
}

val bundleNamePackTemplate = tasks.register<BundleNamePackTemplate>("bundleNamePackTemplate") {
    dependsOn(":namepack:assembleRelease")
    template.set(namePackTemplate)
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(bundleNamePackTemplate, BundleNamePackTemplate::outputDir)
    }
}

tasks.withType<Test>().configureEach {
    dependsOn(":namepack:assembleRelease")
    systemProperty("namepack.template", namePackTemplate.get().asFile.absolutePath)
    systemProperty("namepack.testOutput", layout.buildDirectory.dir("namepack-test").get().asFile.absolutePath)
}
