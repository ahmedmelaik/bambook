plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.bambook.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.bambook.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 35
        versionName = "0.27.0"
        // Phones; the emulator used for tests needs -PemulatorAbi.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") + if (project.hasProperty("emulatorAbi")) listOf("x86_64") else emptyList() }
    }

    signingConfigs {
        // Shared debug key so every CI build installs over the previous one.
        getByName("debug") {
            storeFile = rootProject.file("keystore/bambook-debug.jks")
            storePassword = "bambook"
            keyAlias = "bambook"
            keyPassword = "bambook"
        }
        // The key for Google Play. It must stay secret, so it is never in the repository: the build takes it from the
        // UPLOAD_* secrets (see docs/play/PUBLISHING.md). Without them there is no bundle for the store.
        System.getenv("UPLOAD_KEYSTORE")?.takeIf { it.isNotEmpty() }?.let { path ->
            create("upload") {
                storeFile = file(path)
                storePassword = System.getenv("UPLOAD_PASSWORD")
                keyAlias = System.getenv("UPLOAD_ALIAS") ?: "upload"
                keyPassword = System.getenv("UPLOAD_PASSWORD")
            }
        }
    }

    // "full" is the owner's own app. "store" may carry ads, so it has no natural voices and nothing under the GPL (see src/full and src/store).
    flavorDimensions += "edition"
    productFlavors {
        create("full") { dimension = "edition" }
        create("store") {
            dimension = "edition"
            // Both can be on one phone.
            applicationIdSuffix = ".store"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            // R8 + resource shrinking: a debug build of a Compose app is several times slower.
            isMinifyEnabled = true
            isShrinkResources = true
            // The bundle for Google Play is signed with the upload key; the APK files keep the shared key.
            signingConfig = signingConfigs.findByName("upload")?.takeIf { gradle.startParameter.taskNames.any { t -> "bundle" in t } } ?: signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions { unitTests.isReturnDefaultValues = true }
    packaging {
        jniLibs {
            // Compressed libraries: a much smaller download.
            useLegacyPackaging = true
            pickFirsts += "**/libonnxruntime.so"
            excludes += setOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
        }
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/versions/9/module-info.class",
                "module-info.class",
            )
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Both editions write the same Room schema file, so never at the same time.
listOf("Debug", "Release").forEach { type ->
    tasks.matching { it.name == "kspStore${type}Kotlin" }.configureEach { mustRunAfter(tasks.matching { it.name == "kspFull${type}Kotlin" }) }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.documentfile)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)

    implementation(libs.coil.compose)
    implementation("androidx.biometric:biometric:1.1.0")
    // On-device translation (the language file is downloaded once, then it works offline).
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mlkit:language-id:17.0.6")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:${libs.versions.coroutines.get()}")
    implementation(libs.junrar)
    implementation(libs.commons.compress)
    implementation(libs.xz)

    // Natural voices. Both use libonnxruntime.so, so their onnxruntime versions must stay the same (1.17.1).
    // Only in the owner's edition: sherpa-onnx contains espeak-ng (GPL-3).
    "fullImplementation"("k2fsa:sherpa-onnx:1.12.26@aar")
    "fullImplementation"("com.microsoft.onnxruntime:onnxruntime-android:1.17.1")

    // Text of PDF files before Android 15 (Apache-2.0).
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
}
