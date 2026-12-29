plugins {
    alias(libs.plugins.android)
    alias(libs.plugins.kotlin.compose)
}

val keystore: String? = System.getenv("PRUMO_KEYSTORE")

android {
    namespace = "app.pessoal.rotina"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "app.pessoal.prumo"
        minSdk = 26
        targetSdk = 36
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0.$versionCode"
    }
    sourceSets["main"].apply {
        kotlin.directories.add("../ui/src")
        res.directories.add("../ui/res")
    }
    sourceSets["test"].kotlin.directories.add("../ui/demo")
    signingConfigs {
        if (keystore != null) create("prumo") {
            storeFile = file(keystore)
            storePassword = System.getenv("PRUMO_KEYSTORE_PASSWORD")
            keyAlias = "prumo"
            keyPassword = System.getenv("PRUMO_KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("prumo") ?: signingConfigs["debug"]
        }
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.compose.material3)
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
    implementation(libs.androidx.core)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test)
    testImplementation(libs.compose.ui.test)
}
