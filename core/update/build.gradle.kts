plugins {
    id("nexo.jvm.library")
}

dependencies {
    // UpdateSystem solo depende de los contratos base (versiones, API de módulos).
    // No implementa descargas, firmas ni instalación en esta fase.
    api(project(":core:contracts"))

    testImplementation(libs.junit4)
}
