pluginManagement {
    includeBuild("build-logic")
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

rootProject.name = "NEXO"

include(":app")

// Núcleo (core): contratos, implementación del kernel, almacenamiento, diagnóstico,
// diseño, navegación y contratos de sistemas futuros.
include(":core:contracts")
include(":core:kernel")
include(":core:storage")
include(":core:diagnostics")
include(":core:designsystem")
include(":core:navigation")
include(":core:update")
include(":core:communication")

// Funcionalidades (features) de la aplicación base.
include(":feature:modules")
include(":feature:options")
include(":feature:settings")
include(":feature:diagnostics")

// Módulos funcionales de NEXO.
include(":modules:health")

// Aplicación complementaria Android y contratos compartidos de sincronización.
include(":phone:app")
include(":core:sync")
include(":communication:wearable")
