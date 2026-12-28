pluginManagement {
    repositories {
        google()
        // espelho do Maven Central mantido pelo Google (o Maven Central limita downloads em rede compartilhada)
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // espelho do Maven Central mantido pelo Google (o Maven Central limita downloads em rede compartilhada)
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}
rootProject.name = "RevisaTRT"
include(":app")
