import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension
import com.google.firebase.perf.plugin.FirebasePerfExtension

plugins {
    alias(libs.plugins.quasporium.android.application)
    alias(libs.plugins.quasporium.android.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.gms.services)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.firebase.perf)
    alias(libs.plugins.androidx.baselineprofile)
}

android {
    androidResources {
        generateLocaleConfig = true
    }

    namespace = "com.pixnpunk.quasporium"

    defaultConfig {
        applicationId = "com.pixnpunk.quasporium"
        versionCode = 30150001
        versionName = "1.15.0-beta1"
    }

    buildTypes {
        release {
            ndk { debugSymbolLevel = "FULL" }

            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )

            manifestPlaceholders["crashlyticsCollectionEnabled"] = "true"
        }
        debug {
            configure<CrashlyticsExtension> {
                mappingFileUploadEnabled = false
                nativeSymbolUploadEnabled = false
            }

            configure<FirebasePerfExtension> {
                setInstrumentationEnabled(false)
            }

            manifestPlaceholders["crashlyticsCollectionEnabled"] = "false"
        }
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("foss") {
            dimension = "distribution"
            isDefault = true

            configure<CrashlyticsExtension> {
                mappingFileUploadEnabled = false
                nativeSymbolUploadEnabled = false
            }

            configure<FirebasePerfExtension> {
                setInstrumentationEnabled(false)
            }
        }
        create("play") {
            dimension = "distribution"

            val uploadCrashlyticsSymbols = providers
                .gradleProperty("quasporium.uploadCrashlyticsSymbols")
                .map(String::toBoolean)
                .getOrElse(false)

            configure<CrashlyticsExtension> {
                mappingFileUploadEnabled = uploadCrashlyticsSymbols
                nativeSymbolUploadEnabled = uploadCrashlyticsSymbols
            }
        }
    }

    sourceSets {
        named("play") {
            baselineProfiles.directories.add("src/fossRelease/generated/baselineProfiles")
        }
    }

    ndkVersion = "27.3.13750724"
    
    lint {
        checkDependencies = true
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    runtimeOnly(libs.androidx.profileinstaller)

    implementation(project(":core:storage"))
    implementation(project(":core:database"))
    implementation(project(":core:dto"))
    implementation(project(":core:network"))
    implementation(project(":core:logger"))
    implementation(project(":core:notification"))

    implementation(project(":features:stock:data"))
    implementation(project(":features:stock:domain"))
    implementation(project(":features:stock:presentation"))

    implementation(project(":features:settings:data"))
    implementation(project(":features:settings:domain"))
    implementation(project(":features:settings:presentation"))

    implementation(project(":features:details:data"))
    implementation(project(":features:details:domain"))
    implementation(project(":features:details:presentation"))

    implementation(project(":features:game:data"))
    implementation(project(":features:game:presentation"))

    implementation(project(":features:webview:data"))
    implementation(project(":features:webview:domain"))
    implementation(project(":features:webview:presentation"))

    implementation(project(":features:dialogs:presentation"))

    implementation(libs.androidx.compose.adaptive)
    implementation(libs.androidx.compose.adaptive.layout)
    implementation(libs.androidx.compose.adaptive.navigation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.material)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)

    "playImplementation"(platform(libs.firebase.bom))
    "playImplementation"(libs.firebase.crashlytics)
    "playImplementation"(libs.firebase.crashlytics.ndk)
    "playImplementation"(libs.firebase.analytics)
    "playImplementation"(libs.firebase.perf)

    implementation(libs.storage)

    implementation(libs.coil.android)

    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.koin.workmanager)

    implementation(libs.essenty.lifecycle)
    implementation(libs.essenty.coroutines)
    implementation(libs.decompose.core)
    implementation(libs.decompose.ext)
    implementation(libs.decompose.ext.exp)
    implementation(libs.mvikotlin.core)
    implementation(libs.mvikotlin.main)
    implementation(libs.mvikotlin.coro.ext)

    runtimeOnly(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.savedstate)
    implementation(libs.androidx.work)
    implementation(libs.kotlinx.serialization.core)
    testImplementation(libs.androidx.paging.common)
}

tasks.configureEach {
    if (name.startsWith("process") && name.contains("Foss") && name.endsWith("GoogleServices")) {
        enabled = false
    }
    if (name.startsWith("mergePlay") && (name.endsWith("ArtProfile") || name.endsWith("StartupProfile"))) {
        mustRunAfter("copyFossReleaseBaselineProfileIntoSrc")
    }
}

baselineProfile {
    mergeIntoMain = false
    saveInSrc = true
    automaticGenerationDuringBuild = false

    variants {
        create("foss") {
            from(project(":baselineprofile"))
        }
    }
}
