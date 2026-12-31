plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.babapps.netlane"
    compileSdk { version = release(37) }

    defaultConfig {
        applicationId = "com.babapps.netlane"
        // 30 = Android 11. Android 10 has getConnectionOwnerUid too, but its resolver sends most lookups as its own uid
        // (1051), so per-app servers can't work there (seen 2026-12-28).
        minSdk { version = release(30) }
        targetSdk { version = release(36) }
        versionCode = 21
        versionName = "1.0.1"
    }

    // Netlane's permanent key (made 2026-12-29). The file lives outside the repo; its password is in the macOS Keychain item
    // "netlane-signing" (account "netlane"), or in NETLANE_SIGNING_PASSWORD. Neither may ever be committed.
    val signingKeystore = file("${System.getProperty("user.home")}/.config/babapps/signing/netlane-release.keystore")
    val signingPassword: String? = System.getenv("NETLANE_SIGNING_PASSWORD")?.takeIf { it.isNotEmpty() }
        ?: runCatching {
            providers.exec {
                commandLine("security", "find-generic-password", "-s", "netlane-signing", "-a", "netlane", "-w")
                isIgnoreExitValue = true
            }.standardOutput.asText.get().trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
    val signingReady = signingKeystore.exists() && signingPassword != null

    signingConfigs {
        if (signingReady) {
            create("release") {
                storeFile = signingKeystore
                storePassword = signingPassword
                keyAlias = "netlane"
                keyPassword = signingPassword
                enableV1Signing = true // some file managers and installers only look for the old kind
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        release {
            // R8: shrinks, optimises and obfuscates the release build.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // No commit number inside the APK: the work repo and the public one differ there, and F-Droid's build must match ours.
            vcsInfo { include = false }
            // Without the key the APK stays unsigned. Never fall back to the debug key: such a build can't update a real one.
            if (signingReady) {
                signingConfig = signingConfigs.getByName("release")
            } else {
                logger.warn("Netlane signing key or its Keychain password not found: the release build will be unsigned.")
            }
        }
    }

    // The same app twice: from GitHub it updates itself (src/github), from F-Droid the F-Droid app does that (src/fdroid).
    flavorDimensions += "store"
    productFlavors {
        create("github") {
            dimension = "store"
            isDefault = true
            val releases = (project.findProperty("netlaneTestReleases") as String?) // for testing an update against a local server
            buildConfigField("String", "UPDATE_API", "\"${releases?.plus("/latest") ?: "https://api.github.com/repos/madkongo/netlane/releases/latest"}\"")
            buildConfigField("String", "UPDATE_DOWNLOADS", "\"${releases?.plus("/") ?: "https://github.com/madkongo/netlane/releases/download/"}\"")
        }
        create("fdroid") { dimension = "store" }
    }

    dependenciesInfo {
        // The dependency list is encrypted so only Google can read it; F-Droid rejects APKs that carry it.
        includeInApk = false
        includeInBundle = false
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        // Lists every values-<locale> folder in a generated locale config, so Android's own
        // Settings > Apps > Netlane > Language offers the app, and the in-app picker knows what ships.
        generateLocaleConfig = true
    }

    lint {
        // A shipped locale that misses a string, or keeps one the default no longer has, fails the build.
        error += setOf("MissingTranslation", "ExtraTranslation")
        // Issues that predate the 0.8.0 lint gate and need a decision, not a quick edit.
        baseline = file("lint-baseline.xml")
    }

    bundle {
        // The language is chosen inside the app; Play must ship every language in one install.
        language { enableSplit = false }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.core)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.coroutines.android)
}

// Fails the build when a translation's format placeholders differ from the English ones (a crash in that language).
apply(from = rootProject.file("gradle/translation-check.gradle.kts"))
