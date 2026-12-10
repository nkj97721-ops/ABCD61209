pluginManagement {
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
        maven(url = "https://artifactory.appodeal.com/appodeal-public/")
        maven(url = "https://verve.jfrog.io/artifactory/verve-gradle-release/")
        maven(url = "https://jitpack.io")
    }
}

rootProject.name = "ABCD61209"
include(":app")
