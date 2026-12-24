plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.diffplug.spotless")
}

spotless {
    kotlin {
        target("src/**/*.kt")
        ktlint("1.4.1")
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktlint("1.4.1")
    }
}

/*
 * The tag is the single source of truth for both numbers. versionCode has to move for a release
 * to install over the previous one, and it must never move backwards, so it is derived from the
 * version rather than typed by hand.
 */
fun tagVersion(): Pair<String, Int> {
    val fromEnv = System.getenv("TAG")
    val tag =
        fromEnv?.takeIf { it.startsWith("v") }
            ?: runCatching {
                ProcessBuilder("git", "describe", "--tags", "--abbrev=0")
                    .directory(rootDir)
                    .start()
                    .inputStream
                    .bufferedReader()
                    .readText()
                    .trim()
                    .takeIf { it.startsWith("v") }
            }.getOrNull()
    val name = tag?.removePrefix("v") ?: "0.1.0"
    val parts = name.split(".").mapNotNull { it.toIntOrNull() }
    val code =
        (parts.getOrNull(0) ?: 0) * 1_000_000 +
            (parts.getOrNull(1) ?: 0) * 1_000 +
            (parts.getOrNull(2) ?: 0)
    return name to code
}

val (appVersionName, appVersionCode) = tagVersion()
android {
    namespace = "dev.wikihub"
    compileSdk = 37
    compileSdkMinor = 2

    lint {
        // Dependency update suggestions are noise for a pinned, tested toolchain.
        disable += "GradleDependency"
    }

    defaultConfig {
        applicationId = "dev.wikihub"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        create("release") {
            // Supplied by the release workflow or a local build. Never committed.
            val store = System.getenv("WIKIHUB_KEYSTORE")
            if (store != null && file(store).isFile) {
                storeFile = file(store)
                storePassword = System.getenv("WIKIHUB_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("WIKIHUB_KEY_ALIAS")
                keyPassword = System.getenv("WIKIHUB_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            val signing = signingConfigs.getByName("release")
            if (signing.storeFile != null) signingConfig = signing
            isMinifyEnabled = false
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
