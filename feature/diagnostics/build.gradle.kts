plugins {
    id("nexo.android.library.compose")
}

android {
    namespace = "com.nexo.wear.feature.diagnostics"
}

dependencies {
    api(project(":core:contracts"))
    api(project(":core:designsystem"))

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
