plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val defaultProxyUrl: String = (project.findProperty("GECKOTAP_PROXY_URL") as String?)
    ?: System.getenv("GECKOTAP_PROXY_URL")
    ?: "https://geckotap-proxy.vercel.app"

android {
    namespace = "com.geckotap.seeker"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.geckotap.seeker"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // CoinGecko API keys are NEVER bundled in the APK — all Pro/Analyst calls go through your proxy!
        buildConfigField("String", "DEFAULT_PROXY_URL", "\"$defaultProxyUrl\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.work.runtime.ktx)

    // CameraX + ML Kit Barcode Scanning (phone-native Solana Pay & Token QR Scanner)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode.scanning)

    // QR generation for Receive / Merchant Solana Pay mode
    implementation(libs.zxing.core)

    // Networking & Coroutines
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)

    // Solana Mobile Seeker Connect + Base58 encoding
    implementation(libs.multimult)
    implementation(libs.seeker.connect)
    implementation(libs.seeker.connect.compose)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
