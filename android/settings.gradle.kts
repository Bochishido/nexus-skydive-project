pluginManagement {
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "org.jetbrains.kotlin.plugin.compose") {
                // Resolve the published implementation directly from Maven Central.
                // This avoids an unnecessary Gradle Plugin Portal marker lookup while
                // keeping the implementation version exactly aligned with Kotlin.
                // Gradle does not propagate the root apply-false plugin version to this
                // subproject request. Keep this value aligned with android/build.gradle.kts.
                val version = requested.version ?: "2.4.21"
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
