plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.roomtimer.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.custom.roomtimer"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.ui.tooling)
}

tasks.configureEach {
    if (name == "packageDebug") {
        doLast {
            val apkFile = layout.buildDirectory.file("outputs/apk/debug/app-debug.apk").get().asFile
            val keystoreFile = file("debug.keystore")
            val isWindows = System.getProperty("os.name").lowercase().contains("win")
            val apksignerName = if (isWindows) "apksigner.bat" else "apksigner"
            val apksignerFile = File(android.sdkDirectory, "build-tools/${android.buildToolsVersion}/$apksignerName")

            if (apkFile.exists() && keystoreFile.exists() && apksignerFile.exists()) {
                exec {
                    commandLine(
                        apksignerFile.absolutePath,
                        "sign",
                        "--ks", keystoreFile.absolutePath,
                        "--ks-pass", "pass:android",
                        "--ks-key-alias", "androiddebugkey",
                        "--key-pass", "pass:android",
                        "--v1-signing-enabled", "true",
                        "--v2-signing-enabled", "true",
                        "--v3-signing-enabled", "true",
                        apkFile.absolutePath
                    )
                }
            }
        }
    }
}
