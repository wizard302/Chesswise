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
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Chesswise"
include(":app")
include(":core:analysis")
include(":core:chess")
include(":core:engine")
include(":core:openings")
include(":core:puzzles")
include(":core:ui")
include(":engines:cuckoo")
include(":engines:maia")
include(":engines:stockfish")
include(":tools:opening-builder")
project(":tools:opening-builder").projectDir = file("tools/openings")
