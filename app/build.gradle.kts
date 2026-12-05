import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.oreodyssey.game"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.oreodyssey.game"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        // Baca kunci dari local.properties secara aman (file ini tidak ikut ke git)
        val propFile = rootProject.file("local.properties")
        val localProps = Properties()
        if (propFile.exists()) localProps.load(propFile.inputStream())
        val geminiKey = localProps.getProperty("GEMINI_API_KEY", "")
        buildConfigField("String", "GEMINI_API_KEY", "\"$geminiKey\"")
        // Web client ID (OAuth 2.0, tipe "Web application") dari Google Cloud Console untuk Sign in with Google
        val googleWebClientId = localProps.getProperty("GOOGLE_WEB_CLIENT_ID", "")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    // Unit test JVM: API Android (Looper, Handler, dll.) mengembalikan nilai default, bukan melempar error
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")   // org.json asli untuk tes JVM (CloudSaveTest)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    // Google Sign-In via Credential Manager
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // Kotlin Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.0")

    // Keamanan Kredensial
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // AI Companion SDK (Google Gemini)
    implementation("com.google.ai.client.generativeai:generativeai:0.9.0")

    // Animasi & Visual Loading (Community Libraries)
    implementation("com.facebook.shimmer:shimmer:0.5.0")
    implementation("com.airbnb.android:lottie:6.4.0")
    implementation("com.daimajia.androidanimations:library:2.4@aar")
}
