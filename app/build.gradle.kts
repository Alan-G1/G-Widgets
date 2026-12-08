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

android {
    namespace = "com.marketwidget.rates"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.marketwidget.rates"
        minSdk = 31
        targetSdk = 35
        versionCode = 104
        versionName = "2.3.7"
    }

    signingConfigs {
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
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (compatibleSigning) {
                signingConfig = signingConfigs.getByName("stableDebug")
            }
        }
    }

    testOptions.unitTests.isIncludeAndroidResources = true
    // Robolectric's large Android runtime artifacts are rate-limited on Maven Central.
    // Use Google's Maven Central mirror for the runtime downloader.
    testOptions.unitTests.all {
        it.systemProperty("robolectric.dependency.repo.id", "google-maven-central")
        it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
        it.testLogging {
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.work:work-runtime:2.10.1")
    implementation("com.google.android.material:material:1.13.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation("net.sf.kxml:kxml2:2.3.0")
    testImplementation("org.json:json:20240303")
}

kotlin { jvmToolchain(17) }
