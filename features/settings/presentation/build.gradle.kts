import javax.inject.Inject

plugins {
    alias(libs.plugins.quasporium.android.feature)
}

android {
    namespace = "com.pixnpunk.settings.presentation"
}

dependencies {
    api(libs.androidx.compose.material3)
    api(libs.koin.core)
    api(libs.decompose.core)

    api(project(":core:dto"))
    implementation(project(":core:logger"))

    api(project(":features:settings:domain"))

    implementation(libs.androidx.compose.adaptive)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)

    implementation(libs.essenty.coroutines)
    implementation(libs.decompose.ext.exp)

    api(libs.preference)
    implementation(libs.androidx.window.core)
    api(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.serialization.core)
}

abstract class CopyLicenses @Inject constructor(private val files: FileSystemOperations) : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val licenses: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        files.sync {
            from(licenses)
            into(outputDir)
        }
    }
}

val copyLicenses = tasks.register<CopyLicenses>("copyLicenses") {
    licenses.from(rootProject.file("LICENSE"), rootProject.file("LICENSE-EXCEPTION.md"))
}

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(copyLicenses, CopyLicenses::outputDir)
}
