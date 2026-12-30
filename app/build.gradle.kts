import java.net.URI
import java.security.MessageDigest
import java.security.DigestInputStream
import java.util.Base64
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.aitronics.assistant"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.aitronics.assistant"
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        targetSdk = 35
        versionCode = 15
        versionName = "0.15"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
}
val wakeAssets = layout.buildDirectory.dir("generated/wakeAssets")
val joyrideResources = layout.buildDirectory.dir("generated/joyrideResources")
val prepareJoyrideResources by tasks.registering {
    val cursor = joyrideResources.map { it.file("drawable-nodpi/cursor.png") }
    val guide = joyrideResources.map { it.file("raw/allow_restricted_settings.mp4") }
    inputs.file("src/main/joyride-binary/cursor.b64")
    inputs.file("src/main/joyride-binary/allow_restricted_settings.b64")
    outputs.files(cursor, guide)
    doLast {
        val cursorOut = cursor.get().asFile
        val guideOut = guide.get().asFile
        cursorOut.parentFile.mkdirs()
        guideOut.parentFile.mkdirs()
        cursorOut.writeBytes(Base64.getMimeDecoder().decode(file("src/main/joyride-binary/cursor.b64").readText()))
        guideOut.writeBytes(Base64.getMimeDecoder().decode(file("src/main/joyride-binary/allow_restricted_settings.b64").readText()))
    }
}
android.sourceSets["main"].res.srcDir(joyrideResources)
tasks.named("preBuild") { dependsOn(prepareJoyrideResources) }
val prepareWakeModel by tasks.registering {
    val archive = wakeAssets.map { it.file("wake-en-015.zip") }
    outputs.file(archive)
    doLast {
        val file = archive.get().asFile
        file.parentFile.mkdirs()
        val temp = file.resolveSibling("wake-download.tmp")
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            URI("https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip").toURL().openStream().use { raw ->
                DigestInputStream(raw, digest).use { input -> temp.outputStream().use { input.copyTo(it) } }
            }
            check(digest.digest().joinToString("") { "%02x".format(it) } == "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498")
            temp.copyTo(file, overwrite = true)
        } finally { temp.delete() }
    }
}
android.sourceSets["main"].assets.srcDir(wakeAssets)
tasks.named("preBuild") { dependsOn(prepareWakeModel) }

dependencies {
    // Joyride's original Android screen-control and WebRTC runtime.
    implementation("androidx.activity:activity:1.10.0")
    implementation("androidx.browser:browser:1.10.0")
    implementation("io.github.dokar3:quickjs-kt-android:1.0.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("io.github.webrtc-sdk:android:150.7871.10")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("com.alphacephei:vosk-android:0.3.75@aar")
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    implementation("com.google.mediapipe:tasks-genai:0.10.27")
    implementation("androidx.work:work-runtime:2.10.0")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.01.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation("androidx.room:room-runtime:2.8.5")
    kapt("androidx.room:room-compiler:2.8.5")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation(platform("androidx.compose:compose-bom:2025.01.00"))
    implementation("androidx.compose.material3:material3")
}

