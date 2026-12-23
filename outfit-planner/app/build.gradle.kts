plugins {
    id("com.android.application") version "8.13.0"
    kotlin("android") version "2.2.0"
    kotlin("plugin.compose") version "2.2.0"
}

android {
    namespace = "com.outfitplanner"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.outfitplanner"
        minSdk = 28
        targetSdk = 36
        // Rises with every GitHub build, so a new download installs over the old one.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 1
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionName = "0.1.$versionCode"
    }
    signingConfigs.getByName("debug") {
        // Shared test key: builds from different machines must match, or updating would erase the wardrobe.
        storeFile = file("debug.keystore")
        storePassword = "android"
        keyAlias = "androiddebugkey"
        keyPassword = "android"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 } }

dependencies {
    implementation(project(":core"))
    val compose = platform("androidx.compose:compose-bom:2025.08.00")
    implementation(compose)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.2")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")

    androidTestImplementation(compose)
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
