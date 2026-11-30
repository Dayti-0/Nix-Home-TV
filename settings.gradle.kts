// Miroir Maven facultatif (variable MAVEN_MIRROR) : utile quand Maven Central limite les gros fichiers.
val mavenMirror: String? = System.getenv("MAVEN_MIRROR")

pluginManagement {
    repositories {
        System.getenv("MAVEN_MIRROR")?.let { maven(it) }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenMirror?.let { maven(it) }
        google()
        mavenCentral()
    }
}
rootProject.name = "NixTVHome"
include(":app")
// Emulator-only UI-test fixture (see tools/ui-check.sh); not part of the launcher APK.
include(":testfixture")
