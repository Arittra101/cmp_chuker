import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    id("maven-publish")
}

group = "org.getscol"
version = findProperty("libraryVersion")?.toString() ?: "1.0.5"

val localProps = Properties().apply {
    load(rootProject.file("local.properties").inputStream())
}

android {
    namespace = "org.getscol.scol_chuker.chucker_sdk_noop"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
        publishLibraryVariants("release")
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ChuckerSdk"
            isStatic = true
        }
    }

    sourceSets {
        // Deliberately tiny: the whole point of this module is that a release build pulls in
        // none of Room, Koin, the Compose UI or the SQLite binary.
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.ktor.client.core)
        }
    }
}

publishing {
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/Arittra101/cmp_chuker")
            credentials {
                username = localProps["github.username"] as String
                password = localProps["github.token"] as String
            }
        }
    }
}

/** Android + KMP metadata only — use when iOS artifacts for this version are already on GitHub. */
tasks.register("publishAndroid") {
    group = "publishing"
    description = "Publish androidRelease + kotlinMultiplatform to GitHub Packages (skips iOS)"
    dependsOn(
        "publishKotlinMultiplatformPublicationToGitHubPackagesRepository",
        "publishAndroidReleasePublicationToGitHubPackagesRepository",
    )
}

tasks.register("publishIos") {
    group = "publishing"
    description = "Publish iOS artifacts to GitHub Packages (skips Android)"
    dependsOn(
        "publishKotlinMultiplatformPublicationToGitHubPackagesRepository",
        "publishIosArm64PublicationToGitHubPackagesRepository",
        "publishIosSimulatorArm64PublicationToGitHubPackagesRepository",
    )
}
