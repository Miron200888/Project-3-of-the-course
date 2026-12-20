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

rootProject.name = "PassNote"

include(":app")

include(":core:model")
include(":core:ui")
include(":core:common")
include(":core:crypto")
include(":core:database")
include(":core:network")
include(":core:testing")

include(":feature:auth")
include(":feature:home")
include(":feature:vault")
include(":feature:generator")
include(":feature:settings")
include(":feature:transfer")
include(":feature:autofill")

include(":sync")
