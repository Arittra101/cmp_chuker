import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            // Swift side: `import SampleApp` (see iosApp/iosApp/ContentView.swift)
            baseName = "SampleApp"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.shared)

            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.ktor.client.core)
            // Serialized request bodies are the interesting case for the inspector.
            implementation(libs.ktor.client.contentNegotiation)
            implementation(libs.ktor.serialization.json)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
            implementation(libs.compose.uiToolingPreview)
            // Ktor engine — the SDK ships none, the host app picks one.
            implementation(libs.ktor.client.cio)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
    }
}

dependencies {
    debugImplementation(libs.compose.uiTooling)
}

android {
    namespace = "org.getscol.scol_chuker"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    sourceSets["main"].manifest.srcFile("src/androidMain/AndroidManifest.xml")
    sourceSets["main"].res.srcDirs("src/androidMain/res")

    defaultConfig {
        applicationId = "org.getscol.scol_chuker"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

/**
 * Release builds get :shared-no-op — the same public API with empty bodies — in place of the real
 * inspector, so Room, the Compose UI and the bundled SQLite binary never reach end users.
 *
 * The dependency stays declared once in commonMain: it is swapped at resolution time instead,
 * because commonMain has no notion of a build type while each Android variant resolves through its
 * own configuration. iOS has no such split — Kotlin/Native compiles one klib classpath for both
 * build types — so it keys off the CONFIGURATION variable Xcode sets when archiving.
 *
 * Match on "Release" anywhere rather than a prefix: a host app with product flavors names its
 * configurations qaReleaseCompileClasspath / prodReleaseCompileClasspath, and a prefix test would
 * silently match nothing and ship the inspector. Kotlin/Native's iosArm64ReleaseFrameworkExport is
 * excluded by hand, since substituting there would disagree with the single klib classpath the
 * compiler actually saw.
 */
val xcodeRelease = System.getenv("CONFIGURATION") == "Release"

configurations.matching { xcodeRelease || (it.name.contains("Release") && !it.name.startsWith("ios")) }.configureEach {
    resolutionStrategy.dependencySubstitution {
        substitute(project(":shared"))
            .using(project(":shared-no-op"))
            .because("the inspector is a debug tool and must not ship to end users")
    }
}
