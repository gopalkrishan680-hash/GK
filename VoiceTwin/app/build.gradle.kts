plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.gk.voicetwin"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gk.voicetwin"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.2.0"
    }

    splits {
        // One smaller APK per phone type: arm64-v8a = almost all phones from 2017+, armeabi-v7a = older 32-bit phones.
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }

    packaging {
        // Compress native libraries inside the APK (smaller download; extracted once at install).
        jniLibs { useLegacyPackaging = true }
    }

    androidResources {
        // The AI model is copied out of the APK once; keep it uncompressed so that is fast.
        noCompress += "onnx"
    }

    signingConfigs {
        // Updates must be signed with the SAME key as the version already installed on the phone.
        // Put that keystore at keystore/voicetwin.keystore (or set VT_KEYSTORE); falls back to the debug key.
        create("voicetwin") {
            val ks = System.getenv("VT_KEYSTORE")?.let(::file) ?: rootProject.file("keystore/voicetwin.keystore")
            if (ks.exists()) {
                storeFile = ks
                storePassword = System.getenv("VT_KEYSTORE_PASSWORD") ?: "android"
                keyAlias = System.getenv("VT_KEY_ALIAS") ?: "androiddebugkey"
                keyPassword = System.getenv("VT_KEY_PASSWORD") ?: "android"
            } else {
                initWith(getByName("debug"))
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("voicetwin")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests.all { test ->
            // Optional: native sherpa-onnx libs for running the TTS pipeline test on a desktop JVM.
            System.getenv("VT_SHERPA_JNI")?.let { test.systemProperty("java.library.path", it) }
            System.getenv("VT_FIXTURES")?.let { test.environment("VT_FIXTURES", it) }
            test.maxHeapSize = "3g"
        }
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
    // sherpa-onnx (offline TTS runtime) with its own renamed ONNX Runtime, prepared by model-export/prepare_tts.sh
    implementation(files("libs/sherpa-onnx.aar"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.20.0")
}
