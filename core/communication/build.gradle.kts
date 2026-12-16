plugins {
    id("nexo.jvm.library")
}

dependencies {
    // Communication define únicamente contratos de transporte/mensajería.
    // Las implementaciones (Data Layer, nube, servicios externos) llegarán en fases futuras.
    api(project(":core:contracts"))

    testImplementation(libs.junit4)
}
