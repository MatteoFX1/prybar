// Prybar: one app for Android and iPhone, written with Kotlin Multiplatform.
// :core    the rating rules and the known-risks list format. No screens, fully tested.
// :shared  every screen, plus the small part that reads each kind of phone.
// :app     the Android app. The iPhone app is in iosApp/.
pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
    plugins {
        id("org.jetbrains.compose") version "1.12.2"
        id("org.jetbrains.kotlin.multiplatform") version "2.4.20"
        id("org.jetbrains.kotlin.plugin.compose") version "2.4.20"
        id("org.jetbrains.kotlin.plugin.serialization") version "2.4.20"
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "Prybar"
include(":core", ":shared", ":app")
