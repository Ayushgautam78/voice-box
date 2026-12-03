plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.voicelab.nanotest"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.ayush.voicebox"
        minSdk = 26
        targetSdk = 35
        versionCode = 8
        versionName = "1.3.0"
    }
    // Models, tokenizer and the built-in voice ship inside the APK (written by export_android.py / export_default_voice.py).
    sourceSets["main"].assets.srcDirs("../assets")
    packaging { jniLibs.useLegacyPackaging = true } // compressed in the APK: a smaller download
    buildTypes {
        debug { ndk { abiFilters += "x86_64" }; manifestPlaceholders["clear"] = "true" } // emulator only
        release { ndk { abiFilters += "arm64-v8a" }; manifestPlaceholders["clear"] = "false"; isMinifyEnabled = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "rules.pro"); signingConfig = signingConfigs.getByName("debug") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.23.2")
    implementation("androidx.core:core:1.13.1") // FileProvider, to share generated audio
    testImplementation("junit:junit:4.13.2")
}
