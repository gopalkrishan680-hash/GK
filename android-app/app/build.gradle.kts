plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.gk.drawai"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gk.drawai"
        minSdk = 26
        targetSdk = 35
        versionCode = 27
        versionName = "27"
    }

    signingConfigs {
        // One fixed key for every build (from any computer or GitHub), so a new APK installs over the old one
        // and keeps your projects.
        create("fixed") {
            storeFile = rootProject.file("keystore/gk-debug.keystore")
            storePassword = "android"
            keyAlias = "gkdebug"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("fixed")
        }
        release {
            isMinifyEnabled = false
            // Debug key se sign, taaki release APK bhi seedha install ho jaye.
            signingConfig = signingConfigs.getByName("fixed")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { t ->
            listOf("testImage", "testOut", "testDir", "testStory", "testVoice", "testTheme", "testGrid", "testGridLayout").forEach { k -> System.getProperty(k)?.let { t.systemProperty(k, it) } }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
