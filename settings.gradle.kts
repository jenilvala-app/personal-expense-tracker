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
    }
}

rootProject.name = "ExpenseTracker"

// Bundled ColorOS 17 Iris UI Kit modules
include(":iris-core")
include(":iris-effects")
include(":iris-navigation")
include(":iris-buttons")
include(":iris-inputs")
include(":iris-content")
include(":iris-popups")
include(":iris-ui")

// Personal Expense Tracker app
include(":app")
