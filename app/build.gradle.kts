import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Release signing is configured outside version control through keystore.properties.
// When the file is absent (for example on a fresh clone) the release build stays
// unsigned instead of embedding credentials in the repository.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.isFile) {
        keystorePropertiesFile.inputStream().use(::load)
    }
}

// Version metadata lives in one tracked file so the app and release tags cannot
// drift apart. The tag workflow asserts the git tag matches versionName.
val versionPropertiesFile = rootProject.file("version.properties")
val appVersion = Properties().apply {
    if (versionPropertiesFile.isFile) {
        versionPropertiesFile.inputStream().use(::load)
    }
}
val appVersionCode = appVersion.getProperty("versionCode")?.toIntOrNull() ?: 1
val appVersionName = appVersion.getProperty("versionName") ?: "0.0.0"

android {
    namespace = "com.fritzzz.videodownloader"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.fritzzz.videodownloader"
        minSdk = 24
        targetSdk = 36
        // Keep this higher than the legacy "New folder" checkout, which uses
        // the same applicationId and can otherwise overwrite the current UI.
        versionCode = appVersionCode
        versionName = appVersionName
        ndk {
            // 32-bit x86 is not needed for current emulators or devices and only
            // inflates the package with another copy of the Python/FFmpeg payload.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    signingConfigs {
        if (keystorePropertiesFile.isFile) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePropertiesFile.isFile) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs {
            // youtubedl-android executes the packaged Python/FFmpeg payload from
            // nativeLibraryDir, so the libraries must be extracted on install.
            useLegacyPackaging = true
        }
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
        lintConfig = file("lint.xml")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)
    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
