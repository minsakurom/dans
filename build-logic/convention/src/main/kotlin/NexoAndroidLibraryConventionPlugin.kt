import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

/**
 * Convención común para módulos de librería Android de NEXO.
 *
 * - compileSdk 36 (Wear OS 6 / Android 16)
 * - minSdk 33 (Wear OS 4; Galaxy Watch 6 Classic es compatible)
 * - Java/Kotlin 17
 */
class NexoAndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.library")
            pluginManager.apply("org.jetbrains.kotlin.android")

            extensions.configure<LibraryExtension> {
                compileSdk = NEXO_COMPILE_SDK

                defaultConfig {
                    minSdk = NEXO_MIN_SDK
                }

                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }

                buildFeatures {
                    buildConfig = false
                }

                lint {
                    abortOnError = true
                    checkDependencies = false
                }

                testOptions {
                    unitTests.isReturnDefaultValues = true
                }
            }

            extensions.configure<KotlinAndroidProjectExtension> {
                compilerOptions {
                    jvmTarget.set(JvmTarget.JVM_17)
                    freeCompilerArgs.add("-Xjsr305=strict")
                }
            }
        }
    }
}

internal const val NEXO_COMPILE_SDK = 36
internal const val NEXO_MIN_SDK = 33
internal const val NEXO_TARGET_SDK = 36
