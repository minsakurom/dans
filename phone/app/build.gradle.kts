plugins {
    id("nexo.android.application")
}

android {
    namespace = "com.nexo.phone"
    defaultConfig {
        // Wear OS Data Layer requiere package name y certificado iguales en ambos dispositivos.
        applicationId = "com.nexo.wear"
        minSdk = 33
        versionCode = 1
        versionName = "1.0.0"
    }

    val releaseKeystore = providers.environmentVariable("NEXO_KEYSTORE_PATH").orNull
    if (!releaseKeystore.isNullOrBlank()) {
        signingConfigs {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("NEXO_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("NEXO_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("NEXO_KEY_PASSWORD").orNull
            }
        }
        buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("release") } }
    }
}

dependencies {
    implementation(project(":core:contracts"))
    implementation(project(":core:communication"))
    implementation(project(":core:sync"))
    implementation(project(":core:update"))
    implementation(project(":communication:wearable"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.health.connect.client)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.services.wearable)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit4)
}
