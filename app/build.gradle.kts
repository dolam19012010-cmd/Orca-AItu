import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.csorca.orcaaitu"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.csorca.orcaaitu"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "2.5.0-beta.1"

        val proxyBaseUrl = localProps.getProperty("PROXY_BASE_URL")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "https://orca-api-proxy.do-lam-19-01-2010.workers.dev"
        val escapedProxyBaseUrl = proxyBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")
        buildConfigField("String", "PROXY_BASE_URL", "\"$escapedProxyBaseUrl\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    val releaseStorePath = localProps.getProperty("RELEASE_STORE_FILE")?.trim().orEmpty()
    val releaseStoreFile = if (releaseStorePath.isNotEmpty()) rootProject.file(releaseStorePath) else null
    val hasReleaseSigning = releaseStoreFile != null && releaseStoreFile.exists()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = localProps.getProperty("RELEASE_STORE_PASSWORD")?.trim().orEmpty()
                keyAlias = localProps.getProperty("RELEASE_KEY_ALIAS")?.trim().orEmpty()
                keyPassword = localProps.getProperty("RELEASE_KEY_PASSWORD")?.trim().orEmpty()
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                null
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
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
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/license*",
                "/META-INF/NOTICE*",
                "/META-INF/notice*",
                "/META-INF/ASL2.0"
            )
        }
    }
}

composeCompiler {
    enableStrongSkippingMode = true
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // AndroidX & Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    // Jetpack Compose BOM & UI
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.ui.tooling)

    // Room Database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // WorkManager
    implementation(libs.androidx.work.runtime.ktx)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // Networking & Serialization
    implementation(libs.okhttp)
    implementation(libs.gson)

    // Unit Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}

val hasConfiguredReleaseSigning = localProps.getProperty("RELEASE_STORE_FILE")
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?.let { rootProject.file(it).exists() } == true

tasks.configureEach {
    if (!hasConfiguredReleaseSigning && (name == "assembleRelease" || name == "bundleRelease" || name == "packageRelease")) {
        doFirst {
            throw org.gradle.api.GradleException(
                "Missing valid RELEASE_STORE_FILE in local.properties. Refusing to build Release APK without dedicated release keystore."
            )
        }
    }
}
