import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    // A shared test APK stores the speech library compressed, so the download stays small.
    if (project.hasProperty("phoneAbisOnly")) packaging { jniLibs { useLegacyPackaging = true } }
    // Working app ID: change here before any Play Store release (namespace can stay).
    namespace = "com.example.sitelog"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.hardhatdiary.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "0.6.0"
        // Speech library: phone processors, plus x86_64 for emulators. -PphoneAbisOnly leaves x86_64 out of a shared test APK.
        ndk { abiFilters += if (project.hasProperty("phoneAbisOnly")) listOf("arm64-v8a", "armeabi-v7a") else listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    // Release signing: put keystore.properties (storeFile, storePassword, keyAlias, keyPassword) in the
    // project root. It is git-ignored; never commit it or the .jks file.
    val ksFile = rootProject.file("keystore.properties")
    if (ksFile.exists()) {
        val ks = Properties().apply { ksFile.inputStream().use { load(it) } }
        signingConfigs.create("release") {
            storeFile = file(ks.getProperty("storeFile"))
            storePassword = ks.getProperty("storePassword")
            keyAlias = ks.getProperty("keyAlias")
            keyPassword = ks.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (ksFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
        // Sideload test build: optimised like the Play build (debug builds feel slow), but signed with the debug key so it
        // installs over earlier test APKs and keeps their data.
        create("phone") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    // Room MigrationTestHelper (instrumented tests) reads the exported schemas as assets.
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

// The speech library is not on Maven Central, so it is fetched from its GitHub release and checked before use. Not committed.
val sherpaAar = layout.projectDirectory.file("libs/sherpa-onnx-static-link-onnxruntime-1.13.8.aar").asFile
val fetchSherpa = tasks.register("fetchSherpa") {
    outputs.file(sherpaAar)
    doLast {
        fun sha() = MessageDigest.getInstance("SHA-256").digest(sherpaAar.readBytes()).joinToString("") { b -> "%02x".format(b) }
        val expected = "b22c3fc1b6a45666d28892bb2f7694beeb77a8362d7ebd77c1a5431ec9435471"
        if (!sherpaAar.exists() || sha() != expected) {
            sherpaAar.parentFile.mkdirs()
            val url = URL("https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.13.8/${sherpaAar.name}")
            for (attempt in 1..5) {
                try {
                    url.openStream().use { i -> sherpaAar.outputStream().use { i.copyTo(it) } }
                    break
                } catch (e: IOException) {
                    if (attempt == 5) throw e
                    logger.warn("Download failed (${e.message}), retrying")
                    Thread.sleep(5_000L * attempt)
                }
            }
            check(sha() == expected) { "Checksum mismatch for ${sherpaAar.name}" }
        }
    }
}
tasks.named("preBuild") { dependsOn(fetchSherpa) }

dependencies {
    implementation(files(sherpaAar).builtBy(fetchSherpa))
    implementation("org.apache.commons:commons-compress:1.27.1")
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.xerial:sqlite-jdbc:3.46.1.3")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.room:room-testing:2.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.json:json:20240303")
}
