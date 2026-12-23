import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val sherpa = "2.0.4"
val abi = (project.findProperty("abi") as String?) ?: "arm64-v8a"

android {
    namespace = "com.ab0x.localmlsound"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.ab0x.localmlsound"
        minSdk = 28
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += abi.split(",") }
        buildConfigField("String", "SHERPA", "\"$sherpa\"")
    }
    signingConfigs {
        create("release") {
            storeFile = rootProject.file("signing/release.p12")
            storePassword = "localmlsound"
            keyAlias = "localmlsound"
            keyPassword = "localmlsound"
            storeType = "PKCS12"
        }
    }
    buildTypes {
        // Same key for debug and release so test builds and releases update each other.
        debug { signingConfig = signingConfigs.getByName("release") }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17"; freeCompilerArgs += "-Xlambdas=class" } // JNI callbacks need real lambda classes
    buildFeatures { compose = true; buildConfig = true }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES")
        jniLibs.useLegacyPackaging = false
        jniLibs.excludes += setOf("lib/x86/**", "lib/armeabi-v7a/**")
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
    testOptions { animationsDisabled = true; unitTests.isReturnDefaultValues = true }
}

/** Big binaries stay out of git: the build fetches them once. */
val fetchBinaries by tasks.registering {
    val gh = "https://github.com/k2-fsa/sherpa-onnx/releases/download"
    val files = mapOf(
        "libs/sherpa-onnx-static-$sherpa.aar" to "$gh/v$sherpa/sherpa-onnx-static-link-onnxruntime-$sherpa.aar",
        "src/main/assets/silero_vad.onnx" to "$gh/asr-models/silero_vad.int8.onnx",
        "src/main/assets/gtcrn.onnx" to "$gh/speech-enhancement-models/gtcrn_simple.onnx",
    )
    val dir = projectDir
    outputs.files(files.keys.map { File(dir, it) })
    doLast {
        files.forEach { (path, url) ->
            val f = File(dir, path)
            if (!f.exists() || f.length() == 0L) {
                f.parentFile.mkdirs()
                URI(url).toURL().openStream().use { i -> f.outputStream().use { i.copyTo(it) } }
            }
        }
    }
}
tasks.named("preBuild") { dependsOn(fetchBinaries) }

dependencies {
    implementation(files("libs/sherpa-onnx-static-$sherpa.aar"))
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.31.1")
    implementation("com.google.mediapipe:tasks-audio:1.5.0")
    implementation("com.github.csukuangfj.piper-phonemize:piper-phonemize:v1.6.1")
    implementation("org.apache.commons:commons-compress:1.27.1")

    implementation(platform("androidx.compose:compose-bom:2025.08.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.08.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
