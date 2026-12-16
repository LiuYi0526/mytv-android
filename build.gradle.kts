import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import com.android.build.api.variant.FilterConfiguration
import com.android.build.gradle.tasks.PackageAndroidArtifact
import java.io.FileInputStream
import java.util.Properties

// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

val localSigningProperties = rootProject.file("key.properties")
val keystorePropertiesFile = file(
    System.getenv("LIUGUANG_SIGNING_PROPERTIES")
        ?: localSigningProperties.takeIf { it.exists() }?.path
        ?: "${System.getProperty("user.home")}/.android/keystores/liuguang-tv/key.properties"
)
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

allprojects {
    pluginManager.withPlugin("com.android.application") {
        extensions.configure<ApplicationExtension> {
            signingConfigs {
                val userKeystore = System.getenv("KEYSTORE")?.let { file(it) }
                    ?: keystoreProperties.getProperty("storeFile")?.let {
                        java.io.File(keystorePropertiesFile.parentFile, it)
                    }
                    ?: rootProject.file("keystore.jks")

                create("release") {
                    storeFile = userKeystore
                    storePassword = System.getenv("KEYSTORE_PASSWORD")
                        ?: keystoreProperties.getProperty("storePassword")
                    keyAlias = System.getenv("KEY_ALIAS") ?: keystoreProperties.getProperty("keyAlias")
                    keyPassword =
                        System.getenv("KEY_PASSWORD") ?: keystoreProperties.getProperty("keyPassword")
                }
            }
        }
        extensions.configure<ApplicationAndroidComponentsExtension> {
            onVariants { variant ->
                variant.outputs.forEach { output ->
                    val abi = output.filters.find {
                        it.filterType == FilterConfiguration.FilterType.ABI
                    }?.identifier
                    output.outputFileName.set(output.versionName.map { version ->
                        if (project.name == "tv") {
                            val suffix = if (variant.buildType == "debug") "-debug" else ""
                            "liuguang-tv-$version-${abi ?: "universal"}$suffix.apk"
                        } else {
                            val flavor = variant.productFlavors.joinToString("-") { it.second }
                            "mytv-android-${project.name}-$version-${abi ?: "all"}-sdk${variant.minSdk.apiLevel}-$flavor.apk"
                        }
                    })
                }
            }
        }
    }

    tasks.withType<PackageAndroidArtifact>().configureEach {
        doLast {
            val outputDir = outputDirectory.get().asFile
            val targetDir = file("$outputDir/../../release")

            if (!targetDir.exists()) targetDir.mkdirs()

            outputDir.listFiles { file -> file.extension == "apk" }?.forEach { apkFile ->
                apkFile.copyTo(file("${targetDir}/${apkFile.name}"), overwrite = true)
            }
        }
    }
}
