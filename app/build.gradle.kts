plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "eu.alessandroylongo.lettore"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "eu.alessandroylongo.lettore"
        minSdk = 24
        targetSdk = 35
        // Ogni build della CI ha un numero crescente: gli aggiornamenti si installano sopra.
        versionCode = providers.environmentVariable("GITHUB_RUN_NUMBER").orNull?.toIntOrNull() ?: 1
        versionName = "0.2.0"
    }

    // Una sola chiave per debug e release: gli aggiornamenti si installano
    // sopra la versione precedente senza perdere playlist e stato.
    // App personale installata a mano, quindi la chiave sta nel repository.
    signingConfigs {
        create("lettore") {
            storeFile = rootProject.file("keystore/lettore.jks")
            storePassword = "lettore"
            keyAlias = "lettore"
            keyPassword = "lettore"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("lettore")
        }
        release {
            // R8: APK più piccolo e avvio più rapido sul telefono vecchio.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("lettore")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        // Le classi Android nei test JVM restituiscono valori vuoti invece di fallire.
        unitTests.isReturnDefaultValues = true
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkDependencies = false
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
}
