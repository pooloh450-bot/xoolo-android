plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}
// One project, two apps: Xoolo🔥 (Sariya's site) and Appkena (Deeqo's site). Same features and design; only identity and content differ.
// Notifications: read from your own google-services.json in app/ (a GitHub secret, never committed). Each app needs its own
// registration in Firebase (package name + ".debug"); an app that isn't registered simply builds without notifications.
val fbFile = file("google-services.json")
@Suppress("UNCHECKED_CAST")
fun firebaseFor(pkg: String): Map<String, String>? {
    if (!fbFile.exists()) return null
    val j = groovy.json.JsonSlurper().parse(fbFile) as Map<String, Any?>
    val info = j["project_info"] as Map<String, Any?>
    val clients = j["client"] as List<Map<String, Any?>>
    for (want in listOf("$pkg.debug", pkg)) {
        val c = clients.firstOrNull { ((it["client_info"] as Map<String, Any?>)["android_client_info"] as Map<String, Any?>)["package_name"] == want } ?: continue
        val key = ((c["api_key"] as List<Map<String, Any?>>).firstOrNull() ?: emptyMap())["current_key"] as String? ?: continue
        return mapOf(
            "appId" to ((c["client_info"] as Map<String, Any?>)["mobilesdk_app_id"] as String),
            "apiKey" to key,
            "project" to (info["project_id"] as String),
            "sender" to (info["project_number"] as String),
        )
    }
    return null
}

android {
    namespace = "app.xoolo.arcade"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.xoolo.arcade"
        minSdk = 26
        targetSdk = 35
        // GitHub gives every build a bigger number, so the app always knows which version is newer
        versionCode = (project.findProperty("XOOLO_VERSION_CODE") as String?)?.toIntOrNull() ?: 7
        versionName = "2.22.0"
    }

    flavorDimensions += "couple"
    productFlavors {
        // (id, name, word on screen, website)
        for ((flavor, cfg) in listOf(
            "xoolo" to listOf("app.xoolo.arcade", "Xoolo🔥", "Xoolo", (project.findProperty("XOOLO_BASE_URL") as String?) ?: "https://xoolo-arcade.vercel.app"),
            "appkena" to listOf("app.xoolo.appkena", "Appkena", "Appkena", (project.findProperty("APPKENA_BASE_URL") as String?) ?: "https://yaxye-deeqo.vercel.app"),
        )) create(flavor) {
            dimension = "couple"
            applicationId = cfg[0]
            buildConfigField("String", "BASE_URL", "\"${cfg[3]}\"")
            buildConfigField("String", "APP_NAME", "\"${cfg[1]}\"")
            buildConfigField("String", "APP_WORD", "\"${cfg[2]}\"")
            val fb = firebaseFor(cfg[0])
            buildConfigField("boolean", "HAS_FIREBASE", (fb != null).toString())
            for (k in listOf("appId", "apiKey", "project", "sender")) buildConfigField("String", "FB_" + k.uppercase(), "\"${fb?.get(k) ?: ""}\"")
        }
    }

    // Release signing: your own key, kept on your phone. Set these 4 values in ~/.gradle/gradle.properties or as CI secrets.
    val ks = project.findProperty("XOOLO_KEYSTORE") as String?
    signingConfigs {
        if (ks != null) create("release") {
            storeFile = file(ks)
            storePassword = project.findProperty("XOOLO_KEYSTORE_PASSWORD") as String?
            keyAlias = project.findProperty("XOOLO_KEY_ALIAS") as String?
            keyPassword = project.findProperty("XOOLO_KEY_PASSWORD") as String?
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (ks != null) signingConfig = signingConfigs.getByName("release")
        }
        debug {
            // one permanent key (a GitHub secret), so every new version installs over the old one
            if (ks != null) signingConfig = signingConfigs.getByName("release")
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.04.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.webkit:webkit:1.12.1") // a script and messages in every frame of a website (Watch)
    val camerax = "1.4.2"
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
    implementation("androidx.navigation:navigation-compose:2.8.9")
    implementation("androidx.exifinterface:exifinterface:1.4.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Music: uploaded songs play in the background with a notification + lock-screen player
    implementation("androidx.media3:media3-exoplayer:1.6.1")
    implementation("androidx.media3:media3-session:1.6.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.6.1")
    implementation("androidx.media3:media3-ui:1.6.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.6.1")
    // YouTube: the official IFrame player inside the app (YouTube's rules: visible, foreground only)
    implementation("com.pierfrancescosoffritti.androidyoutubeplayer:core:13.0.0")

    // Calls: phone-to-phone voice & video (WebRTC), the same protocol as the website
    implementation("io.getstream:stream-webrtc-android:1.3.8")

    // Notifications (Firebase Cloud Messaging); inactive until google-services.json is added
    implementation(platform("com.google.firebase:firebase-bom:33.12.0"))
    implementation("com.google.firebase:firebase-messaging")

    testImplementation("junit:junit:4.13.2")
}
