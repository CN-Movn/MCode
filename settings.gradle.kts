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

rootProject.name = "AndCode"
include(":app")
include(":agentdisplay")
include(":benchmark")
include(":core:model")
include(":core:common")
include(":core:designsystem")
include(":runtime:api")
include(":runtime:orca")
include(":feature:shell")
