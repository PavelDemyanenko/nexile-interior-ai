import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(projects.shared)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.uiToolingPreview)
    implementation(libs.compose.foundation)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.androidx.core.ktx)
    implementation(libs.koin.core)
}

android {
    namespace = "com.app"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.app.designgen"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 11
        versionName = "1.0.10"
    }
    buildFeatures {
        buildConfig = true
    }

    // Release signing comes from gradle properties (~/.gradle/gradle.properties or -P) or environment
    // variables, never from the repo: RELEASE_STORE_FILE, RELEASE_STORE_PASSWORD, RELEASE_KEY_ALIAS,
    // RELEASE_KEY_PASSWORD. Without them `assembleRelease` still builds, but the APK is unsigned.
    fun signingValue(name: String): String? =
        (project.findProperty(name) as String?) ?: System.getenv(name)
    val releaseStoreFile = signingValue("RELEASE_STORE_FILE")
    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = signingValue("RELEASE_STORE_PASSWORD")
                keyAlias = signingValue("RELEASE_KEY_ALIAS")
                keyPassword = signingValue("RELEASE_KEY_PASSWORD")
            }
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        getByName("debug") {
            // Local backend via `adb reverse tcp:8080 tcp:8080`.
            buildConfigField("String", "API_BASE_URL", "\"http://127.0.0.1:8080\"")
        }
        create("cloudDebug") {
            // Points at the Yandex Cloud test environment instead of the local Docker backend - for testing the
            // app itself against the deployed cloud stack (see blueprint/mobile/designgen/AGENTS.md, "Облачный
            // backend"). initWith(debug) keeps it debuggable; applicationIdSuffix installs it side by side with
            // the normal debug build rather than replacing it. HTTPS-only (src/main's network_security_config,
            // not src/debug's cleartext override - that overlay is keyed to the "debug" source set, not this one),
            // matching the cloud backend's real Let's Encrypt certificate. Override with -PAPI_BASE_URL=https://...
            // The default points at the host machine (Android emulator loopback); override with -PAPI_BASE_URL=... for a
            // <ip>.sslip.io host: when the VM had to be rebuilt in another zone (Yandex outage, 2026-10-11) the
            // sslip.io name of the dead VM could not be redirected, the DNS name only needs one record changed.
            initWith(getByName("debug"))
            matchingFallbacks += "debug"
            applicationIdSuffix = ".cloudtest"
            versionNameSuffix = "-cloudtest"
            signingConfig = signingConfigs.getByName("debug")
            val cloudBaseUrl = (project.findProperty("API_BASE_URL") as String?) ?: "http://10.0.2.2:8080"
            buildConfigField("String", "API_BASE_URL", "\"$cloudBaseUrl\"")
        }
        getByName("release") {
            // The backend's DNS name (see the cloudDebug comment above). Override with -PAPI_BASE_URL=https://... for staging builds.
            val apiBaseUrl = (project.findProperty("API_BASE_URL") as String?) ?: "http://10.0.2.2:8080"
            buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
            if (releaseStoreFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
