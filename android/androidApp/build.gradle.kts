plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

// The version comes from the release tag: CI passes -Pclockwall.version=1.2.3 for the tag android-v1.2.3.
// versionCode is worked out from it (1.2.3 -> 10203), so every release installs over the one before.
val appVersion: String = providers.gradleProperty("clockwall.version").orNull ?: "0.1.0"
val appVersionCode: Int = run {
    val parts = Regex("""(\d+)\.(\d+)\.(\d+)""").matchEntire(appVersion)?.groupValues
        ?: error("clockwall.version must look like 1.2.3, not \"$appVersion\"")
    val (major, minor, patch) = parts.drop(1).map { it.toInt() }
    require(minor < 100 && patch < 100) { "clockwall.version: minor and patch must be below 100" }
    major * 10000 + minor * 100 + patch
}

// Release signing comes only from the environment, which CI fills from GitHub Actions secrets.
// The key is never kept in the repo. Without these variables the release APK is built unsigned.
val signingEnv = listOf("CLOCKWALL_KEYSTORE", "CLOCKWALL_KEYSTORE_PASSWORD", "CLOCKWALL_KEY_ALIAS", "CLOCKWALL_KEY_PASSWORD")
    .associateWith { providers.environmentVariable(it).orNull }
val canSign = signingEnv.values.all { !it.isNullOrEmpty() }

android {
    namespace = "com.madroid.clockwall"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.madroid.clockwall"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = appVersion
    }

    signingConfigs {
        if (canSign) {
            create("release") {
                storeFile = file(signingEnv.getValue("CLOCKWALL_KEYSTORE")!!)
                storePassword = signingEnv.getValue("CLOCKWALL_KEYSTORE_PASSWORD")
                keyAlias = signingEnv.getValue("CLOCKWALL_KEY_ALIAS")
                keyPassword = signingEnv.getValue("CLOCKWALL_KEY_PASSWORD")
            }
        }
    }

    // GitHub Releases now; a "play" flavour can be added later without touching the code.
    flavorDimensions += "store"
    productFlavors {
        create("github") { dimension = "store" }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (canSign) signingConfig = signingConfigs.getByName("release")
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

    // Leave out the dependency list AGP adds for Google Play: it is encrypted so that only Google can read it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperty("robolectric.pixelCopyRenderMode", "hardware") }
        }
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.exifinterface)
    // QR setup: CameraX for the preview, ZXing's core decoder (plain Java, no Play Services, no network)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.zxing.core)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
