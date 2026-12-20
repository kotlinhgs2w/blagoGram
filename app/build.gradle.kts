plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val signing = System.getenv("KEYSTORE_FILE")

android {
    namespace = "dev.blagogram"
    compileSdk = 35
    defaultConfig {
        applicationId = "dev.blagogram.beta"
        minSdk = 26
        targetSdk = 35
        versionCode = 27
        versionName = "0.3.0-beta8.2"
        for (k in
            listOf(
                "SUPABASE_URL",
                "SUPABASE_PUBLISHABLE_KEY",
                "FCM_APP_ID",
                "FCM_PROJECT",
                "FCM_API_KEY",
                "FCM_SENDER",
            )) {
            val value = providers.gradleProperty(k).orNull ?: System.getenv(k).orEmpty()
            require(value.matches(Regex("[a-zA-Z0-9._:/-]*")) && !value.startsWith("sb_secret_"))
            if (k == "SUPABASE_PUBLISHABLE_KEY")
                require(value.isEmpty() || value.startsWith("sb_publishable_"))
            buildConfigField("String", k, "\"$value\"")
        }
    }
    signingConfigs {
        if (!signing.isNullOrBlank())
            create("production") {
                storeFile = file(signing)
                storePassword = System.getenv("STORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
    }
    buildTypes { release { signingConfig = signingConfigs.findByName("production") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation("com.airbnb.android:lottie-compose:6.6.2")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.github.webrtc-sdk:android:137.7151.04")
    implementation("com.google.firebase:firebase-messaging:24.1.0")
    testImplementation("junit:junit:4.13.2")
}

val motionAssets = layout.buildDirectory.dir("generated/giftAssets")
val prepareGiftMotion by tasks.registering(Exec::class) {
    workingDir(projectDir)
    commandLine("python3", "prepare_motion.py")
    inputs.dir("motions")
    inputs.files("prepare_motion.py", "motion-index.json", "src/main/java/dev/blagogram/Gallery.kt")
    outputs.dir(motionAssets)
}
android.sourceSets.getByName("main").assets.srcDir(motionAssets)
tasks.matching { it.name == "preBuild" || (it.name.startsWith("merge") && it.name.endsWith("Assets")) }
    .configureEach { dependsOn(prepareGiftMotion) }
