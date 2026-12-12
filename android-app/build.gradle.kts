plugins {
    id("com.android.application")
    kotlin("android")
}

android {
    namespace = "com.ledger.android"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    signingConfigs {
        // 本机调试/发布统一用同一个 keystore；开源用户可以换成自己的
        create("shared") {
            storeFile = file("Y:/keys/yunx-lite.jks")
            storePassword = "yunx2026"
            keyAlias = "yunx"
            keyPassword = "yunx2026"
        }
    }

    defaultConfig {
        applicationId = "com.ledger.android"
        minSdk = 26 // java.time 从 26 开始可用，省掉 desugaring
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("shared") }
        release {
            signingConfig = signingConfigs.getByName("shared")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { viewBinding = true }
}

dependencies {
    implementation(project(":core"))

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
