plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val stable = System.getenv("WW_STABLE") == "true"
val buildCode = System.getenv("WW_VERSION_CODE")?.toIntOrNull() ?: 5
val buildName = System.getenv("WW_VERSION_NAME") ?: "0.5.0-preview"
android {
    namespace = "com.wearwise.app"
    compileSdk = 35
    defaultConfig {
        applicationId = if (stable) "com.wearwise.mobile" else "com.wearwise.app"
        minSdk = 30; targetSdk = 35; versionCode = buildCode; versionName = buildName
        // Supported: modern 64-bit Android phones and x86_64 CI emulator.
        ndk { abiFilters += setOf("arm64-v8a", "x86_64") }
        manifestPlaceholders["appLabel"] = if (stable) "WearWise" else "WearWise Preview"
    }
    if (stable) {
        signingConfigs {
            create("permanent") {
                storeFile = file(requireNotNull(System.getenv("WW_KEYSTORE")))
                storePassword = requireNotNull(System.getenv("WW_KEY_PASSWORD"))
                keyAlias = "wearwise"
                keyPassword = requireNotNull(System.getenv("WW_KEY_PASSWORD"))
            }
        }
        buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("permanent"); isMinifyEnabled = false } }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")
dependencies {
 implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
 implementation("com.google.firebase:firebase-auth")
 implementation("com.google.firebase:firebase-firestore")
 implementation("androidx.core:core:1.13.1")
 // Bundled, offline general-purpose image model; no paid inference API.
 implementation("com.google.mlkit:image-labeling:17.0.9")
 implementation("com.google.mlkit:pose-detection:18.0.0-beta5")
}

