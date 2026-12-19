plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.bunker.clipboard"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.bunker.clipboard"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"
    }

    val signingStorePath = System.getenv("BUNKER_CLIPBOARD_KEYSTORE_PATH")
    val signingStorePassword = System.getenv("BUNKER_CLIPBOARD_STORE_PASSWORD")
    val signingKeyAlias = System.getenv("BUNKER_CLIPBOARD_KEY_ALIAS")
    val signingKeyPassword = System.getenv("BUNKER_CLIPBOARD_KEY_PASSWORD")
    val signingReady = !signingStorePath.isNullOrBlank() &&
        !signingStorePassword.isNullOrBlank() &&
        !signingKeyAlias.isNullOrBlank() &&
        !signingKeyPassword.isNullOrBlank() &&
        file(signingStorePath).exists()

    signingConfigs {
        create("release") {
            if (signingReady) {
                storeFile = file(signingStorePath!!)
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (signingReady) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
}
