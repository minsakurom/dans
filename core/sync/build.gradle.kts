plugins {
    id("nexo.jvm.library")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":core:communication"))
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit4)
}
