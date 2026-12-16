import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "com.nexo.buildlogic"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.android.gradlePlugin)
    implementation(libs.kotlin.gradlePlugin)
    implementation(libs.compose.compiler.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("nexoJvmLibrary") {
            id = "nexo.jvm.library"
            implementationClass = "NexoJvmLibraryConventionPlugin"
        }
        register("nexoAndroidLibrary") {
            id = "nexo.android.library"
            implementationClass = "NexoAndroidLibraryConventionPlugin"
        }
        register("nexoAndroidComposeLibrary") {
            id = "nexo.android.library.compose"
            implementationClass = "NexoAndroidComposeLibraryConventionPlugin"
        }
        register("nexoAndroidApplication") {
            id = "nexo.android.application"
            implementationClass = "NexoAndroidApplicationConventionPlugin"
        }
    }
}
