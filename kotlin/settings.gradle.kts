fun RepositoryHandler.googleOnly() = google {
    content {
        includeGroupByRegex("androidx.*")
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
    }
}

pluginManagement {
    repositories { mavenCentral(); gradlePluginPortal(); google() }
}
dependencyResolutionManagement {
    repositories { googleOnly(); mavenCentral() }
}
rootProject.name = "prumo"
include(":core")
