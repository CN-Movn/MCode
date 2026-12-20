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
    }
}

rootProject.name = "MCode"
include(":app")
include(":agentdisplay")
include(":benchmark")
include(":core:model")
include(":core:common")
include(":core:designsystem")
include(":feature:shell")
