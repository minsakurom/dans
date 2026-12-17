plugins {
    id("nexo.android.application")
}

android {
    namespace = "com.nexo.wear"

    defaultConfig {
        applicationId = "com.nexo.wear"
    }

    // Firma de release opcional mediante variables de entorno. Nunca se guardan credenciales en el
    // repositorio ni en el APK: si no hay keystore configurado, `assembleRelease` genera un APK sin
    // firmar y el APK instalable de esta entrega es el de debug.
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
        buildTypes {
            getByName("release") {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
}

dependencies {
    implementation(project(":core:contracts"))
    implementation(project(":core:kernel"))
    implementation(project(":core:storage"))
    implementation(project(":core:diagnostics"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:navigation"))
    implementation(project(":core:update"))
    implementation(project(":core:communication"))
    implementation(project(":core:sync"))
    implementation(project(":communication:wearable"))

    implementation(project(":feature:modules"))
    implementation(project(":feature:options"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:diagnostics"))

    implementation(project(":modules:health"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.wear.compose.material3)
    implementation(libs.androidx.wear.compose.foundation)
    implementation(libs.androidx.wear.compose.navigation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.animation)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
