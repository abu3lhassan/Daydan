import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.abu3lhassan.daydan"

    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.abu3lhassan.daydan"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        manifestPlaceholders["appLabel"] = "@string/app_name"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Release signing. Each value comes from keystore.properties in the project root (never committed) or, failing
    // that, from an environment variable, so the password can live in the user's environment instead of a file:
    //   storeFile     / DAYDAN_KEYSTORE           path to the upload keystore, kept outside the repository
    //   storePassword / DAYDAN_KEYSTORE_PASSWORD
    //   keyAlias      / DAYDAN_KEY_ALIAS          default "upload"
    //   keyPassword   / DAYDAN_KEY_PASSWORD       default: the store password (PKCS12 keystores use one password)
    // Without a keystore the release build is unsigned: fine for checking, not for installing or Play.
    val signingProps = Properties().apply {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    fun signing(prop: String, env: String): String? = signingProps.getProperty(prop) ?: System.getenv(env)
    val keystorePath = signing("storeFile", "DAYDAN_KEYSTORE")
    if (keystorePath != null) {
        signingConfigs {
            create("release") {
                storeFile = rootProject.file(keystorePath)
                storePassword = signing("storePassword", "DAYDAN_KEYSTORE_PASSWORD")
                keyAlias = signing("keyAlias", "DAYDAN_KEY_ALIAS") ?: "upload"
                keyPassword = signing("keyPassword", "DAYDAN_KEY_PASSWORD") ?: storePassword
            }
        }
    }

    buildTypes {
        debug {
            versionNameSuffix = "-preview"
            if (providers.gradleProperty("daydanSideBySide").orNull == "true") {
                applicationIdSuffix = ".preview"
                manifestPlaceholders["appLabel"] = "Daydan Preview"
            }
        }
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")

    // offline QR code generation (Apache-2.0, pinned version, no runtime dependencies)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}