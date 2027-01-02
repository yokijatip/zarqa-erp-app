import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("com.google.gms.google-services")
    alias(libs.plugins.google.firebase.firebase.perf)
}

val sampleAdmobAppId = "ca-app-pub-3940256099942544~3347511713"
val sampleWorkerBannerAdUnitId = "ca-app-pub-3940256099942544/6300978111"
val localProperties = Properties().apply {
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) {
        localFile.inputStream().use(::load)
    }
}
val releaseAdmobAppId = localProperties.getProperty("ADMOB_APP_ID")
val releaseWorkerBannerAdUnitId = localProperties.getProperty("ADMOB_BANNER_WORKER_ID")
val releaseStoreFile = localProperties.getProperty("RELEASE_STORE_FILE")
val releaseStorePassword = localProperties.getProperty("RELEASE_STORE_PASSWORD")
val releaseKeyAlias = localProperties.getProperty("RELEASE_KEY_ALIAS")
val releaseKeyPassword = localProperties.getProperty("RELEASE_KEY_PASSWORD")
val debugUseRealAds = localProperties.getProperty("ADMOB_USE_REAL_ADS_IN_DEBUG")
    ?.toBooleanStrictOrNull() ?: false
val debugAdmobAppId = if (debugUseRealAds) {
    releaseAdmobAppId ?: sampleAdmobAppId
} else {
    sampleAdmobAppId
}
val debugWorkerBannerAdUnitId = if (debugUseRealAds) {
    releaseWorkerBannerAdUnitId ?: sampleWorkerBannerAdUnitId
} else {
    sampleWorkerBannerAdUnitId
}

android {
    namespace = "com.yoki.zarqaproduction"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.yoki.zarqaproduction"
        minSdk = 28
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        create("release") {
            val missing = buildList {
                if (releaseStoreFile.isNullOrBlank()) add("RELEASE_STORE_FILE")
                if (releaseStorePassword.isNullOrBlank()) add("RELEASE_STORE_PASSWORD")
                if (releaseKeyAlias.isNullOrBlank()) add("RELEASE_KEY_ALIAS")
                if (releaseKeyPassword.isNullOrBlank()) add("RELEASE_KEY_PASSWORD")
            }
            if (missing.isNotEmpty()) {
                error("Release signing belum lengkap di local.properties: ${missing.joinToString()}")
            }

            storeFile = file(releaseStoreFile!!)
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
    }

    buildTypes {
        debug {
            // Versi uji: database development (app/src/debug/google-services.json), bisa dipasang berdampingan.
            applicationIdSuffix = ".uji"
            manifestPlaceholders["admobAppId"] = debugAdmobAppId
            buildConfigField(
                "String",
                "ADMOB_WORKER_BANNER_UNIT_ID",
                "\"$debugWorkerBannerAdUnitId\""
            )
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            manifestPlaceholders["admobAppId"] = releaseAdmobAppId
                ?: error("ADMOB_APP_ID belum di-set di local.properties")
            buildConfigField(
                "String",
                "ADMOB_WORKER_BANNER_UNIT_ID",
                "\"${releaseWorkerBannerAdUnitId ?: error("ADMOB_BANNER_WORKER_ID belum di-set di local.properties")}\""
            )
            isMinifyEnabled = true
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
        buildConfig = true
    }
}

dependencies {

    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-messaging:25.0.1")

    // Coroutines & Flow
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Lifecycle
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Splash Screen
    implementation(libs.androidx.core.splashscreen)

    // Lottie
    implementation(libs.lottie)

    // Timber
    implementation(libs.timber)

    // AndroidX Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    // Compose BOM
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.firebase.perf)

//    Google AdMob
    implementation("com.google.android.gms:play-services-ads:25.0.0")

//    Amazon App Store
    implementation("com.amazon.device:amazon-appstore-sdk:3.+")

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
