plugins {
    id("com.android.application") // brings its own Kotlin support since AGP 9
}

// The real signing key lives outside the project and comes in through the
// environment. Without it everything still builds, just signed as a test version.
val keystore = providers.environmentVariable("RAUSCHEN_KEYSTORE").orNull
val keystorePassword = providers.environmentVariable("RAUSCHEN_KEYSTORE_PASSWORD").orNull
val official = keystore != null && keystorePassword != null

android {
    namespace = "de.headphonebear.rauschen"
    compileSdk { version = release(37) { minorApiLevel = 0 } }

    defaultConfig {
        applicationId = "de.headphonebear.rauschen"
        minSdk = 26 // Android 8.0, so that old phones can join in
        targetSdk = 37
        versionCode = 6
        versionName = "0.5.0"
    }
    // Lets people pick the app's language in Android's settings (Android 13 and later).
    androidResources { generateLocaleConfig = true }

    signingConfigs {
        if (official) create("official") {
            storeFile = file(keystore!!)
            storePassword = keystorePassword
            keyAlias = "rauschen"
            keyPassword = keystorePassword
        }
    }
    buildTypes {
        release {
            // Not debuggable, so Android compiles it properly on slow phones.
            signingConfig = signingConfigs.getByName(if (official) "official" else "debug")
            if (!official) versionNameSuffix = "-test"
            isMinifyEnabled = false
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
