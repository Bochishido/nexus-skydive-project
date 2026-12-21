import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val skydiveEmulatorTest = providers.gradleProperty("skydiveEmulator").orNull == "true"
val sourceCommit = System.getenv("NEXUS_SOURCE_COMMIT")
    ?.takeIf { it.matches(Regex("^[a-fA-F0-9]{40}$")) }
    ?: System.getenv("GITHUB_SHA")
    ?.takeIf { it.matches(Regex("^[a-fA-F0-9]{40}$")) }
    ?: "unknown"
val sourceBranch = (
    System.getenv("GITHUB_HEAD_REF")?.takeIf { it.isNotBlank() }
        ?: System.getenv("GITHUB_REF_NAME")?.takeIf { it.isNotBlank() }
    )?.takeIf { it.matches(Regex("^[A-Za-z0-9_./-]{1,128}$")) } ?: "unknown"


android {
    namespace = "com.bochishido.nexus.skydive"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.bochishido.nexus.skydive"
        minSdk = 30
        targetSdk = 35

        ndk {
            abiFilters += if (skydiveEmulatorTest) {
                setOf("arm64-v8a", "x86_64")
            } else {
                setOf("arm64-v8a")
            }
        }
        versionCode = 33
        versionName = "0.1.0-alpha.33"
        buildConfigField("String", "SOURCE_COMMIT", "\"$sourceCommit\"")
        buildConfigField("String", "SOURCE_BRANCH", "\"$sourceBranch\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            isDebuggable = true
            // Keep the M1.4 CI/device-test APK alongside any previously installed
            // debug build. This avoids package replacement across ephemeral CI keys
            // and protects the user's existing app-private data.
            applicationIdSuffix = ".m14test"
        }
        release {
            isMinifyEnabled = false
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

    testOptions {
        unitTests.isReturnDefaultValues = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.fromTarget("17")
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("androidx.camera:camera-view:1.7.0")
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation("androidx.fragment:fragment:1.9.2")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.20.1")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.31.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    val composeBom = platform("androidx.compose:compose-bom:2026.06.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    // Instrumented UI tests run on a real Android 15 emulator in GitHub Actions.
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.4.1")
}
