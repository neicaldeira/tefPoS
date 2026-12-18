pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.google\\..*")
                excludeGroupByRegex("com\\.google\\.devtools\\.ksp.*") // KSP vem do Maven Central
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("androidx.*")
                includeGroupByRegex("com\\.google\\..*")
                excludeGroupByRegex("com\\.google\\.devtools\\.ksp.*") // KSP vem do Maven Central
            }
        }
        mavenCentral()
    }
}

rootProject.name = "tefPoS"

// Módulos Kotlin puros: compilam e testam sem o Android SDK (./gradlew test).
include(":core:api", ":core:domain", ":acquirer:api", ":acquirer:simulator")

// O app Android só entra quando há SDK (Android Studio, CI). Sem SDK: -PsemAndroid ou nenhum ANDROID_HOME.
val sdk = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
    ?: file("local.properties").takeIf { it.exists() }?.readLines()?.firstOrNull { it.startsWith("sdk.dir=") }?.substringAfter("=")
if (sdk != null && !providers.gradleProperty("semAndroid").isPresent) {
    include(":app")
}
