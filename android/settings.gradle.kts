pluginManagement {
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "org.jetbrains.kotlin.plugin.compose") {
                // Resolve the published implementation directly from Maven Central.
                // This avoids an unnecessary Gradle Plugin Portal marker lookup while
                // keeping the implementation version exactly aligned with Kotlin.
                val version = requested.version
                    ?: error("The Kotlin Compose compiler plugin version must be pinned.")
                useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:$version")
            }
        }
    }
    repositories {
        google()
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

rootProject.name = "NEXUS-Skydive-Android"
include(":app")
