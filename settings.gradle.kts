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
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // kotlin-csv-jvm 在 JitPack
        maven { url = uri("https://jitpack.io") }
        // Chaquopy is on mavenCentral
    }
}

rootProject.name = "PaleoAST_Android"
include(":app")
include(":macrobenchmark")
