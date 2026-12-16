plugins {
    id("nexo.android.library.compose")
}

android {
    namespace = "com.nexo.core.designsystem"
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))

    // Se exponen como `api` para que las features construyan pantallas con los mismos componentes
    // y tipos sin duplicar versiones.
    api(libs.androidx.wear.compose.material3)
    api(libs.androidx.wear.compose.foundation)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.material.icons.core)
    api(libs.androidx.compose.ui.tooling.preview)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
