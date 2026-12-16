plugins {
    id("nexo.android.library")
}

android {
    namespace = "com.nexo.core.diagnostics"
}

dependencies {
    api(project(":core:contracts"))

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
