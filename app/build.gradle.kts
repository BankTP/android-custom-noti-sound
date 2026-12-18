plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "th.in.banktp.ohnoti"
    compileSdk = 36

    defaultConfig {
        applicationId = "th.in.banktp.ohnoti"
        minSdk = 26
        targetSdk = 36
        // CI sets GITHUB_RUN_NUMBER, so every published build has a higher versionCode
        // and installs as an update over the previous one.
        val runNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
        versionCode = System.getenv("OHNOTI_VERSION_CODE")?.toIntOrNull() ?: (100 + (runNumber ?: 0))
        versionName = System.getenv("OHNOTI_VERSION_NAME") ?: ("0.8." + (runNumber ?: 0))
    }

    // Fixed debug key kept in the repo. Without it, every CI machine makes a new random
    // debug key, and Android refuses to update an app signed with a different key.
    // This is only a debug key, not for Play Store releases.
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // Play upload key. CI writes it from GitHub secrets (release.yml); it is never in the repo.
        System.getenv("OHNOTI_KEYSTORE")?.let { path ->
            create("release") {
                storeFile = file(path)
                storePassword = System.getenv("OHNOTI_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("OHNOTI_KEY_ALIAS")
                keyPassword = System.getenv("OHNOTI_KEY_PASSWORD")
            }
        }
    }

    // "prod" is the real app. "dev" (the test build) installs next to it as th.in.banktp.ohnoti.test,
    // with a TEST strip on the icon and a TEST badge in the title bar.
    flavorDimensions += "env"
    productFlavors {
        create("prod") {
            dimension = "env"
            buildConfigField("boolean", "IS_TEST", "false")
        }
        create("dev") {
            dimension = "env"
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            buildConfigField("boolean", "IS_TEST", "true")
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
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
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    // Drag-to-reorder for rules inside an app card.
    implementation("sh.calvin.reorderable:reorderable:3.1.0")
    // One-time "Pro" unlock.
    implementation("com.android.billingclient:billing-ktx:9.2.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    // Real org.json for unit tests (android.jar only has stubs that throw).
    testImplementation("org.json:json:20240303")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
