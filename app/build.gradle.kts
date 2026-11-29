import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val stableDebugSigning = Properties().apply {
    val propertiesFile = file("debug-signing.properties")
    require(propertiesFile.isFile) {
        "Missing app/debug-signing.properties for stable APK signing"
    }
    propertiesFile.inputStream().use { load(it) }
}

android {
    namespace = "com.marketwidget.rates"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.marketwidget.rates"
        minSdk = 31
        targetSdk = 35
        versionCode = 19
        versionName = "2.0.0-alpha05"
    }

    signingConfigs {
        create("stableDebug") {
            storeFile = file(stableDebugSigning.getProperty("storeFile"))
            storePassword = stableDebugSigning.getProperty("storePassword")
            keyAlias = stableDebugSigning.getProperty("keyAlias")
            keyPassword = stableDebugSigning.getProperty("keyPassword")
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("stableDebug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.work:work-runtime:2.10.1")
    testImplementation("junit:junit:4.13.2")
}

kotlin { jvmToolchain(17) }
