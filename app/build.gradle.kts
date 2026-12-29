plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.emill21.nesos"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.emill21.nesos"
        minSdk = 30
        targetSdk = 35
        // GitHub counts the builds, so the app can tell when a newer one is out.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 79
        versionName = "6.2.1"
    }

    signingConfigs {
        create("nesos") {
            storeFile = file("nesos.keystore")
            storePassword = "nesos-key"
            keyAlias = "nesos"
            keyPassword = "nesos-key"
        }
    }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("nesos") }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("nesos")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
}
