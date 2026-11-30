plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Signing material is supplied locally or by a trusted CI job, never by Git.
val signingNames = listOf("GW_SIGNING_STORE_FILE", "GW_SIGNING_STORE_PASSWORD",
    "GW_SIGNING_KEY_ALIAS", "GW_SIGNING_KEY_PASSWORD")
val signingValues = signingNames.associateWith { System.getenv(it)?.takeIf { value -> value.isNotBlank() } }
val compatibleSigning = signingValues.values.all { it != null }
require(compatibleSigning || signingValues.values.all { it == null }) {
    "Incomplete compatible signing configuration"
}
require(System.getenv("GW_REQUIRE_COMPATIBLE_SIGNING") != "true" || compatibleSigning) {
    "Compatible signing credentials are required for distribution builds"
}

val devSigningNames = listOf("GW_DEV_SIGNING_STORE_FILE", "GW_DEV_SIGNING_STORE_PASSWORD",
    "GW_DEV_SIGNING_KEY_ALIAS", "GW_DEV_SIGNING_KEY_PASSWORD")
val devSigningValues = devSigningNames.associateWith { System.getenv(it)?.takeIf { value -> value.isNotBlank() } }
val persistentDevSigning = devSigningValues.values.all { it != null }
require(persistentDevSigning || devSigningValues.values.all { it == null }) {
    "Incomplete DEV signing configuration"
}
require(System.getenv("GW_REQUIRE_DEV_SIGNING") != "true" || persistentDevSigning) {
    "Persistent DEV signing credentials are required"
}

android {
    namespace = "com.marketwidget.rates"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.marketwidget.rates"
        minSdk = 31
        targetSdk = 35
        versionCode = 22
        versionName = "2.1.0-alpha02"
    }

    signingConfigs {
        if (persistentDevSigning) {
            create("persistentDev") {
                storeFile = file(devSigningValues.getValue("GW_DEV_SIGNING_STORE_FILE")!!)
                storePassword = devSigningValues.getValue("GW_DEV_SIGNING_STORE_PASSWORD")!!
                keyAlias = devSigningValues.getValue("GW_DEV_SIGNING_KEY_ALIAS")!!
                keyPassword = devSigningValues.getValue("GW_DEV_SIGNING_KEY_PASSWORD")!!
            }
        }
        if (compatibleSigning) {
            create("stableDebug") {
                storeFile = file(signingValues.getValue("GW_SIGNING_STORE_FILE")!!)
                storePassword = signingValues.getValue("GW_SIGNING_STORE_PASSWORD")!!
                keyAlias = signingValues.getValue("GW_SIGNING_KEY_ALIAS")!!
                keyPassword = signingValues.getValue("GW_SIGNING_KEY_PASSWORD")!!
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (compatibleSigning) {
                signingConfig = signingConfigs.getByName("stableDebug")
            }
        }
        create("dev") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            matchingFallbacks += listOf("debug")
            // Never inherit the production key, even when both sets are configured.
            signingConfig = signingConfigs.getByName(if (persistentDevSigning) "persistentDev" else "debug")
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
