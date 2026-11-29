rootProject.name = "scol_chuker"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

include(":sample-app")
// Library lives in chucker-sdk/ but is addressed as :shared (KMP convention / README).
include(":shared")
project(":shared").projectDir = file("chucker-sdk")
// Release stand-in with the same public API and no implementation — see README.
include(":shared-no-op")
project(":shared-no-op").projectDir = file("chucker-sdk-no-op")