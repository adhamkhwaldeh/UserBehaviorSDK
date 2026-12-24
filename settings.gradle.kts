pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "Sample"
include(":app")
include(":appTrackingSdk")

include(":UserBehaviorSDK")
include(":UserBehaviorSDK-ktx")
include(":UserBehaviorSDK-Compose")
include(":AndroidPermissions")
include(":AndroidPermissions-lint")
include(":AndroidContact")
include(":AndroidApplications")
include(":AndroidFiles")
include(":liveTrackingSdk")

