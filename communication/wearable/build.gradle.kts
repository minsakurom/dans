plugins {
    id("nexo.android.library")
}

android {
    namespace = "com.nexo.wearable"
}

dependencies {
    // Contratos de comunicación (WearDataLayerPort, RpcTransport, MessageEnvelope, ...).
    api(project(":core:communication"))

    // Transporte real: Wear OS Data Layer (NodeClient/MessageClient).
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
