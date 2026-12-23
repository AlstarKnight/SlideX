plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Release signing comes from CI secrets (see .github/workflows/android.yml); without them
// only the debug build is installable.
val signingStoreFile: String? = System.getenv("ANDROID_KEYSTORE_FILE")

// Build number and commit, shown on the About page and used by the update check (roadmap 16, 17).
// GitHub Actions sets both variables in every run, so the workflow itself needs no change; the run
// number only grows, so each CI build can be installed over the one before. A local build is build 1
// from commit "local" and never asks for updates.
val buildNumber: Int = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
val buildCommit: String = System.getenv("GITHUB_SHA")?.take(7) ?: "local"

android {
    namespace = "io.github.alstarknight.slidex"
    // 37.1, not 37: Compose UI 1.13 needs Android 17's first minor SDK to compile against.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "io.github.alstarknight.slidex"
        minSdk = 26
        targetSdk = 36
        versionCode = buildNumber
        versionName = "0.1.0 ($buildNumber)"
        buildConfigField("int", "BUILD_NUMBER", "$buildNumber")
        buildConfigField("String", "COMMIT", "\"$buildCommit\"")
    }

    signingConfigs {
        signingStoreFile?.let { path ->
            create("release") {
                storeFile = file(path)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
        unitTests {
            // The UI tests run the app itself on Robolectric, with its resources and manifest.
            isIncludeAndroidResources = true
            all {
                // Robolectric downloads Android from Maven Central, which often refuses cloud machines (HTTP 429);
                // this is Google's mirror of it.
                it.systemProperty(
                    "robolectric.dependency.repo.url",
                    "https://maven-central.storage-download.googleapis.com/maven2",
                )
                it.maxHeapSize = "2g"
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.savedstate)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.espresso.idling.resource)
}
