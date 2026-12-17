pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google(); mavenCentral()
        // Xposed API, compile-only (the LSPosed/Vector module): never packed into the APK.
        maven("https://api.xposed.info/") { content { includeGroup("de.robv.android.xposed") } }
    }
}
rootProject.name = "Layby"
include(":app")
