plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Each GitHub build gets a higher number; the app compares it with the latest release
// to know when to update itself.
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.uhammers.voicetimer"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.uhammers.voicetimer"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.$buildNumber"
    }

    // A fixed signing key: every build must be signed with the same key,
    // otherwise Android refuses to install it as an update.
    signingConfigs {
        create("fixed") {
            storeFile = rootProject.file("keystore/voice-timer.jks")
            storePassword = "voicetimer"
            keyAlias = "voicetimer"
            keyPassword = "voicetimer"
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
        }
        getByName("debug") {
            signingConfig = signingConfigs.getByName("fixed")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}
