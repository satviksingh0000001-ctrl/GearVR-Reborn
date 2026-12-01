plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.gearvrreborn.home"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gearvrreborn.home"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0-phase1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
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

// Deliberately no dependencies: the whole app uses framework APIs only, which
// keeps the APK small and lets build.sh assemble it without Gradle.
dependencies {
}
