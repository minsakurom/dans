plugins {
    id("nexo.android.library")
}

android {
    namespace = "com.nexo.core.kernel"
}

dependencies {
    api(project(":core:contracts"))

    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
