plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.flousy.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.flousy.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 13
        versionName = "0.5.8"
        val tok = System.getenv("FLOUSY_TOKEN") ?: ""
        buildConfigField("String", "SYNC_TOKEN", "\"" + tok.reversed() + "\"")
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

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.12.2")
}
