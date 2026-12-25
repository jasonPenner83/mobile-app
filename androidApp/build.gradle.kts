import com.android.build.api.variant.HostTestBuilder
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

// The app version name of both platforms. iosApp/Configuration/Config.xcconfig includes the same file.
val appVersionName: String = providers
    .fileContents(rootProject.layout.projectDirectory.file("version.properties"))
    .asText.get()
    .let { text -> Properties().apply { load(text.reader()) } }
    .getProperty("APP_VERSION_NAME")
    ?: error("APP_VERSION_NAME is missing in version.properties")

android {
    namespace = "io.music_assistant.client"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "io.music_assistant.client"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 22
        versionName = appVersionName
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    signingConfigs {
        create("selfSigned") {
            storeFile = file(System.getProperty("user.home") + "/.android/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }

        // Committed on purpose: every build must have the same key, or updates do not install.
        create("fullScreen") {
            storeFile = rootProject.file("ci/fullscreen.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }

        create("release") {
            val props = Properties().apply {
                val file = project.file("keystore.properties")
                if (file.exists()) load(file.inputStream())
            }
            storeFile = props["storeFile"]?.let { file(it as String) }
            storePassword = props["storePassword"] as? String
            keyAlias = props["keyAlias"] as? String
            keyPassword = props["keyPassword"] as? String
        }
    }

    buildTypes {
        // Preview build only: installs next to the store app instead of replacing it.
        debug {
            applicationIdSuffix = ".carpreview"
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }

        create("selfSignedRelease") {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("selfSigned")
        }

        // Music Assistant Full Screen: the phone app as an Android Auto parked app, installed next
        // to the normal app. See src/fullScreen and docs/FULL-SCREEN-CAR.md.
        create("fullScreen") {
            initWith(getByName("selfSignedRelease"))
            applicationIdSuffix = ".fullscreen"
            signingConfig = signingConfigs.getByName("fullScreen")
        }

        // Music Assistant TV: the phone app for Android TV, with the play screen of the car build.
        // See src/tv and docs/ANDROID-TV.md.
        create("tv") {
            initWith(getByName("selfSignedRelease"))
            applicationIdSuffix = ".tv"
            signingConfig = signingConfigs.getByName("fullScreen")
        }
    }

    // ABI splits for the GitHub-distributed APK only. Harmless to the Play AAB:
    // `splits` is ignored when building an app bundle, so a combined
    // `bundleRelease assembleRelease` invocation still yields an all-ABI bundle.
    splits {
        abi {
            isEnable = gradle.startParameter.taskNames.any {
                it.contains("assembleRelease", ignoreCase = true) ||
                    it.contains("SelfSignedRelease", ignoreCase = true) ||
                    it.contains("FullScreen", ignoreCase = true)
            }
            reset()
            include("arm64-v8a")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildToolsVersion = "36.0.0"

    lint {
        baseline = file("lint-baseline.xml")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

android {
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    implementation(projects.composeApp)
    implementation(libs.compose.components.resources)
    implementation(libs.androidx.activity.compose)
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)
    implementation(libs.androidx.media)
    implementation(libs.androidx.car.app)
    implementation(libs.coil)
    implementation(libs.kermit)
    "fullScreenImplementation"(libs.shizuku.api)
    "fullScreenImplementation"(libs.shizuku.provider)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(project(":nav"))
    testImplementation(project(":ui-utils"))
    testImplementation(project(":sendspin-kmp"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.coil.compose)
    testImplementation(libs.robolectric)
    testImplementation(libs.settings.multiplatform)
    testImplementation(libs.ktor.client.json)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.koin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.compose.components.resources)
}

@CacheableTask
abstract class GenerateLocalesConfig : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val resourcesDir: DirectoryProperty

    @get:Input
    abstract val baseLanguage: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val qualifier = Regex("""^values-([a-z]{2,3})(?:-r([A-Z]{2}))?$""")
        val locales = resourcesDir.get().asFile.listFiles().orEmpty()
            .filter { it.isDirectory && it.name.startsWith("values") }
            .map { dir ->
                if (dir.name == "values") baseLanguage.get()
                else qualifier.matchEntire(dir.name)
                    ?.groupValues?.drop(1)?.filter(String::isNotEmpty)?.joinToString("-")
                    ?: error("Unsupported locale directory '${dir.name}'. Teach GenerateLocalesConfig its BCP-47 form.")
            }
            .sorted()

        outputDir.get().asFile.resolve("xml/locales_config.xml").apply { parentFile.mkdirs() }
            .writeText(
                buildString {
                    appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
                    appendLine("""<locale-config xmlns:android="http://schemas.android.com/apk/res/android">""")
                    locales.forEach { appendLine("""    <locale android:name="$it" />""") }
                    append("</locale-config>")
                }
            )
    }
}

// Android needs an explicit locale list for the per-app language picker. The shipped
// languages are the Lokalise-synced `values-*` directories, so the list is derived from
// them; a hand-written copy drifts on the next translation pull without any build error.
val generateLocalesConfig = tasks.register<GenerateLocalesConfig>("generateLocalesConfig") {
    resourcesDir.set(rootProject.layout.projectDirectory.dir("composeApp/src/commonMain/composeResources"))
    baseLanguage.set("en")
    outputDir.set(layout.buildDirectory.dir("generated/res/localesConfig"))
    // That task writes its icon font into the same directory.
    dependsOn(":composeApp:generateMdiResources")
}

androidComponents {
    // Unit tests run for the debug build only by default. src/testFullScreen and src/testTv need their own.
    listOf("fullScreen", "tv").forEach { type ->
        beforeVariants(selector().withBuildType(type)) { variant ->
            variant.hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.enable = true
        }
    }
    onVariants(selector().withBuildType("tv")) { variant ->
        // Both ARM kinds, because the small SHIELD runs 32-bit apps only. No abiFilters here: they
        // fail the configuration of every build that has the ABI splits on.
        variant.packaging.jniLibs.excludes.addAll("lib/x86/**", "lib/x86_64/**")
        val build = providers.gradleProperty("tvBuild").map(String::toInt).orElse(1)
        variant.outputs.forEach { output ->
            output.versionCode.set(build)
            output.versionName.set(build.map { "$appVersionName-tv.$it" })
        }
    }
    // The in-app updater compares this number with version.txt of the release.
    onVariants(selector().withBuildType("fullScreen")) { variant ->
        val build = providers.gradleProperty("fullScreenBuild").map(String::toInt).orElse(1)
        variant.outputs.forEach { output ->
            output.versionCode.set(build)
            output.versionName.set(build.map { "$appVersionName-fullscreen.$it" })
        }
    }
    onVariants { variant ->
        variant.sources.res?.addGeneratedSourceDirectory(
            generateLocalesConfig,
            GenerateLocalesConfig::outputDir
        )
    }
}

