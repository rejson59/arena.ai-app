plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "pl.arenapilot.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "pl.arenapilot.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "0.2.1"
        vectorDrawables { useSupportLibrary = true }
        buildConfigField("String", "UPDATE_REPO", "\"rejson59/arena.ai-app\"")
        /*
         * Supabase project URL and PUBLISHABLE (anon) key. These are public
         * client credentials by design — the table is insert-only via RLS,
         * so embedding them in an APK grants no read access. Reporting stays
         * OFF until the user explicitly enables it in Settings.
         */
        buildConfigField(
            "String",
            "TELEMETRY_ENDPOINT",
            "\"https://hzbqzfimtroixnldzjeq.supabase.co\""
        )
        buildConfigField(
            "String",
            "TELEMETRY_KEY",
            "\"sb_publishable_PeNxhJkouoKnAyFFmqXDdg_XbS_XtcX\""
        )
    }

    /*
     * A stable signing identity is REQUIRED for in-app updates: Android only
     * accepts an update signed with the same certificate as the installed app.
     * The CI-generated debug key changes on every runner, so both debug and
     * release builds use this dedicated update key instead.
     *
     * This key signs ONLY this sideloaded app's APKs. It grants no access to any
     * service. The updater only ever downloads from this repository's releases.
     */
    signingConfigs {
        create("update") {
            storeFile = file("signing/arena-pilot-update.p12")
            storeType = "pkcs12"
            storePassword = "arenapilot-update-2026"
            keyAlias = "arenapilot"
            keyPassword = "arenapilot-update-2026"
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("update")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("update")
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

    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
