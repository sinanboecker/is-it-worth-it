pluginManagement {
    repositories {
        google()
        // Google's mirror of Maven Central, asked first: Central itself often refuses GitHub's runners (429 Too Many
        // Requests), and release builds start with an empty cache.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") // see above
        mavenCentral()
    }
}

rootProject.name = "IsItWorthIt"
include(":app")
