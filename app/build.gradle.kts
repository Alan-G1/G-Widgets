plugins {
    id("com.android.application")
}

android {
    namespace = "com.marketwidget.rates"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.marketwidget.rates"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.work:work-runtime:2.10.1")
}
