plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keyFile: String? = System.getenv("ORSAKO_KEY_FILE")

android {
    namespace = "com.orsako.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "com.orsako.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }
    // Google Play does not allow a cloud service to be paid outside its own billing, so that version does not mention GPU rent or $ORS.
    flavorDimensions += "store"
    productFlavors {
        create("play") { dimension = "store"; buildConfigField("boolean", "FULL", "false") }
        create("solana") { dimension = "store"; buildConfigField("boolean", "FULL", "true") }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    signingConfigs {
        if (keyFile != null) create("release") {
            storeFile = file(keyFile)
            storeType = "pkcs12"
            storePassword = System.getenv("ORSAKO_KEY_PASSWORD")
            keyAlias = "orsako"
            keyPassword = System.getenv("ORSAKO_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName(if (keyFile != null) "release" else "debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperty("roborazzi.test.record", "true") }
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.work:work-runtime:2.12.0")

    testImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.83.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.83.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
