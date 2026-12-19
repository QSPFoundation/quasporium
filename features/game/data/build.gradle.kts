plugins {
    alias(libs.plugins.quasporium.android.library)
}

android {
    namespace = "com.pixnpunk.game.data"

    defaultConfig {
        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            debugSymbolLevel = "FULL"
        }

        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DBUILD_JAVA=1",
                    "-DBUILD_JVM=1",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=1"
                )
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    ndkVersion = "27.3.13750724"
    lint {
        abortOnError = false
    }
}

dependencies {
    implementation(project(":core:dto"))
    implementation(project(":core:common"))
    implementation(project(":core:logger"))
    implementation(project(":core:database"))
    implementation(project(":core:storage"))

    implementation(project(":features:game:domain"))

    implementation(libs.androidx.core.ktx)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.atomicfu)

    implementation(platform(libs.koin.bom))
    api(libs.koin.core)

    implementation(libs.storage)

    implementation(libs.androidx.documentfile)
    api(libs.kotlinx.serialization.core)
}