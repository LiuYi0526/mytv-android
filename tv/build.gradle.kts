import java.util.Properties
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sentry.android.gradle)
}

val releaseVersion = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val splitApks = providers.gradleProperty("splitApks").map(String::toBoolean).getOrElse(false)
val versionCodeOverride = providers.gradleProperty("versionCodeOverride").map(String::toInt).orNull
val versionNameOverride = providers.gradleProperty("versionNameOverride").orNull

android {
    namespace = "top.yogiczy.mytv.tv"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "io.github.liuyi0526.mytv"
        minSdk = 24
        targetSdk = libs.versions.targetSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = versionCodeOverride ?: releaseVersion.getProperty("versionCode").toInt()
        versionName = versionNameOverride ?: releaseVersion.getProperty("versionName")
        vectorDrawables {
            useSupportLibrary = true
        }

        buildConfigField("String", "SENTRY_DSN", "\"\"")
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("release")

            if (!splitApks) ndk {
                abiFilters.addAll(listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64"))
            }
        }
    }

    sourceSets {
        getByName("main") {
            jniLibs.directories.add("jniLibs")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs.excludes += "**/armeabi/**"
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    flavorDimensions += listOf("version")
    productFlavors {
        create("original") {
            dimension = "version"
        }
    }

    splits {
        abi {
            isEnable = splitApks
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }
}

abstract class BundleUpdateHistory @Inject constructor(
    private val fileSystemOperations: FileSystemOperations,
) : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val releaseNotes: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun bundle() {
        fileSystemOperations.sync {
            from(releaseNotes) { include("*.md") }
            into(outputDirectory.dir("release-notes"))
        }
    }
}

// Only the instrumentation APK needs an offline copy to exercise the component installer.
val ijkTestArchive = configurations.create("ijkTestArchive")
abstract class BundleIjkTestArchive : DefaultTask() {
    @get:InputFiles abstract val archive: ConfigurableFileCollection
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction fun bundle() {
        archive.singleFile.copyTo(output.file("ijk-test.aar").get().asFile, overwrite = true)
    }
}

androidComponents {
    onVariants { variant ->
        variant.androidTest?.sources?.assets?.let { assets ->
            val fixture = tasks.register<BundleIjkTestArchive>("bundle${variant.name.replaceFirstChar(Char::uppercaseChar)}IjkTestArchive") {
                archive.from(ijkTestArchive)
            }
            assets.addGeneratedSourceDirectory(fixture, BundleIjkTestArchive::output)
        }
        val bundleUpdateHistory = tasks.register<BundleUpdateHistory>(
            "bundle${variant.name.replaceFirstChar(Char::uppercaseChar)}UpdateHistory",
        ) {
            releaseNotes.set(rootProject.layout.projectDirectory.dir("docs/release-notes"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(bundleUpdateHistory, BundleUpdateHistory::outputDirectory)
    }
}

dependencies {
    ijkTestArchive("io.github.carguo:gsyvideoplayer-ex_so:12.0.0") { isTransitive = false }
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation.base)
    implementation(libs.androidx.tv.material)
    implementation(libs.miuix.ui)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.glass)
    implementation(libs.miuix.symbol)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.kotlinx.serialization)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.androidx.material.icons.extended)

    // 播放器
    val mediaSettingsFile = file("../../media/core_settings.gradle")
    if (mediaSettingsFile.exists()) {
        implementation(project(":media3:lib-exoplayer"))
        implementation(project(":media3:lib-muxer"))
        implementation(project(":media3:lib-exoplayer-hls"))
        implementation(project(":media3:lib-exoplayer-rtsp"))
        implementation(project(":media3:lib-exoplayer-dash"))
        implementation(project(":media3:lib-ui"))
        implementation(project(":media3:lib-datasource-okhttp"))
        implementation(project(":media3:lib-datasource-rtmp")) {
            exclude(group = "io.antmedia", module = "rtmp-client")
        }
    } else {
        check(libs.versions.media3.get() == "1.11.1") {
            "Rebuild scripts/media3 HLS and RTSP compatibility AARs before upgrading Media3"
        }
        implementation(libs.androidx.media3.exoplayer)
        implementation(libs.androidx.media3.muxer)
        // Local 1.11.1 HLS compatibility AAR keeps AAC + AV3A queues (scripts/media3).
        // RTSP MP2T/TS compatibility is built from the pinned official 1.11.1 AAR.
        implementation(libs.androidx.media3.exoplayer.dash)
        implementation(libs.androidx.media3.ui)
        implementation(libs.androidx.media3.datasource.okhttp)
        implementation(libs.androidx.media3.datasource.rtmp) {
            // Published client has 4 KB native alignment; use the rebuilt local AAR.
            exclude(group = "io.antmedia", module = "rtmp-client")
        }
    }

    implementation("com.github.CarGuo.GSYVideoPlayer:gsyvideoplayer-java:v10.0.0")

    // 二维码
    implementation(libs.qrose)
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.svg)

    implementation(libs.okhttp)
    implementation(libs.mlkit.translate)
    implementation(libs.opencc4j) {
        // The transitive API status annotations are only for Java tooling.
        exclude(group = "org.apiguardian", module = "apiguardian-api")
    }
    implementation(libs.androidasync)

    implementation(libs.tinypinyin)

    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:util"))
    // implementation(project(":tbsx5"))

    implementation(fileTree("libs") {
        include("*.aar", "*.jar")
        exclude("media3-exoplayer-hls-*.aar", "media3-exoplayer-rtsp-*.aar")
    })
    if (!mediaSettingsFile.exists()) {
        implementation(files("libs/media3-exoplayer-hls-1.11.1-multi-audio.aar"))
        implementation(files("libs/media3-exoplayer-rtsp-1.11.1-mp2t.aar"))
    }

    constraints {
        // Android tests share the debug app's runtime version of concurrent-futures.
        debugImplementation("androidx.concurrent:concurrent-futures:1.2.0")
    }
    androidTestImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.mockwebserver)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
}

sentry {
    // Keep the Gradle plugin while using the 16 KB compatible native SDK.
    autoInstallation.sentryVersion.set("7.22.6")
    ignoredBuildTypes.set(setOf("debug"))
    autoUploadProguardMapping = false
}
