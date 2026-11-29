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
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}

// GitHub Packages credentials for karoo-ext: local.properties (gpr.user / gpr.key)
// when building locally, or the GPR_USER / GPR_KEY environment variables in CI.
fun getLocalProperty(key: String, file: String = "local.properties"): String? {
    val localProperties = File(file)
    if (!localProperties.isFile) return null
    val properties = java.util.Properties()
    java.io.InputStreamReader(java.io.FileInputStream(localProperties), Charsets.UTF_8).use { reader ->
        properties.load(reader)
    }
    return properties.getProperty(key)
}

val gprUser = getLocalProperty("gpr.user") ?: System.getenv("GPR_USER")
val gprKey = getLocalProperty("gpr.key") ?: System.getenv("GPR_KEY")
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenLocal()
        google()
        mavenCentral()
        // karoo-ext from Github Packages
        maven {
            url = uri("https://maven.pkg.github.com/hammerheadnav/karoo-ext")
            credentials {
                username = gprUser
                password = gprKey
            }
        }
    }
}

rootProject.name = "kntfy Extension"
include(":app")