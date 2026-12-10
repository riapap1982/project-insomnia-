plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.projectinsomnia"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.projectinsomnia"
        minSdk = 24
        targetSdk = 34
        versionCode = 3
        versionName = "0.2.1"
    }

    // Fixed test key, so each new test version installs as an update
    // (no need to uninstall). Debug keys are not secret and cannot be
    // used for Google Play; the Play key is kept separately.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

// No third-party libraries: nothing in this app talks to the internet.
dependencies {}
