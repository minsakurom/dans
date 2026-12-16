plugins {
    id("nexo.android.library")
}

android {
    namespace = "com.nexo.core.storage"
}

dependencies {
    api(project(":core:contracts"))

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.okio)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
