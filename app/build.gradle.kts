/*
 * SPDX-FileCopyrightText: 2025 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

import com.android.build.api.dsl.ApplicationExtension
import java.util.Locale
import java.util.Properties
import java.util.regex.Pattern

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.android.legacy.kapt)
    alias(libs.plugins.google.ksp)
    alias(libs.plugins.jetbrains.kotlin.parcelize)
    alias(libs.plugins.jetbrains.kotlinx.serialization)
    alias(libs.plugins.sonarqube)
    alias(libs.plugins.about.libraries)
    checkstyle
}

val defaultBranches = listOf("master", "dev")
val workingBranch = providers.gradleProperty("newpipeBuildBranch").orElse("dev").get()
val normalizedWorkingBranch = workingBranch
    .replaceFirst("^[^A-Za-z]+".toRegex(), "")
    .replace("[^0-9A-Za-z]+".toRegex(), "")

// Separate public clients keep the debug and release OAuth callbacks isolated.
fun androidYandexClientId(propertyName: String, fallback: String = ""): String {
    val clientId = providers.gradleProperty(propertyName).orElse(fallback).get().trim().lowercase(Locale.ROOT)
    require(clientId.isEmpty() || clientId.matches(Regex("[0-9a-f]{32}"))) {
        "$propertyName must be the public Android OAuth Client ID, not a token or client secret"
    }
    require(clientId != "b4dd2893e5ec40bf835cc0615b2992e3") {
        "The existing VOT API/debug client has a fixed web callback and cannot be used for Android LoginSDK"
    }
    return clientId
}
val votYandexClientId = androidYandexClientId("votYandexClientId")
val votYandexReleaseClientId = androidYandexClientId("votYandexReleaseClientId", votYandexClientId)
val votTestBuildType = providers.gradleProperty("votTestBuildType").orElse("debug").get().also {
    require(it in setOf("debug", "release")) { "votTestBuildType must be debug or release" }
}

// Credentials are supplied privately, never committed to gradle.properties.
val releaseSigningFile = rootProject.file(
    providers.gradleProperty("votSigningPropertiesFile")
        .orElse(providers.environmentVariable("VOT_SIGNING_PROPERTIES_FILE"))
        .orElse("signing.properties").get()
)
val releaseSigningProperties = Properties().apply {
    if (releaseSigningFile.isFile) releaseSigningFile.inputStream().use { load(it) }
}
fun releaseSigningValue(environmentName: String, propertyName: String): String? =
    providers.environmentVariable(environmentName).orNull?.takeIf { it.isNotBlank() }
        ?: releaseSigningProperties.getProperty(propertyName)?.takeIf { it.isNotBlank() }

val releaseStorePath = releaseSigningValue("VOT_RELEASE_STORE_FILE", "storeFile")
val releaseStorePassword = releaseSigningValue("VOT_RELEASE_STORE_PASSWORD", "storePassword")
val releaseKeyAlias = releaseSigningValue("VOT_RELEASE_KEY_ALIAS", "keyAlias")
val releaseKeyPassword = releaseSigningValue("VOT_RELEASE_KEY_PASSWORD", "keyPassword")
val releaseSigningValues = listOf(releaseStorePath, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
val releaseSigningConfigured = releaseSigningValues.all { it != null }
require(releaseSigningValues.all { it == null } || releaseSigningConfigured) {
    "Incomplete release signing: supply storeFile, storePassword, keyAlias and keyPassword privately"
}
val releaseStoreFile = releaseStorePath?.let { rootProject.file(it) }
require(releaseStoreFile == null || releaseStoreFile.isFile) { "Release keystore file was not found" }

kotlin {
    jvmToolchain(21)
}

configure<ApplicationExtension> {
    compileSdk {
        version = release(NEWPIPE_VERSION_SDK_COMPILE_MAJOR) {
            minorApiLevel = NEWPIPE_VERSION_SDK_COMPILE_MINOR
        }
    }
    namespace = NEWPIPE_APPLICATION_ID_OLD

    // Opt-in device tests must exercise the same minified release that users install.
    testBuildType = votTestBuildType

    defaultConfig {
        applicationId = NEWPIPE_APPLICATION_ID_OLD
        resValue("string", "app_name", VOT_APP_NAME)
        minSdk {
            version = release(NEWPIPE_VERSION_SDK_MIN)
        }
        targetSdk {
            version = release(NEWPIPE_VERSION_SDK_TARGET)
        }

        versionCode = System.getProperty("versionCodeOverride")?.toInt() ?: NEWPIPE_VERSION_CODE

        versionName = NEWPIPE_VERSION_NAME
        System.getProperty("versionNameSuffix")?.let { versionNameSuffix = it }

        testInstrumentationRunner = if (votTestBuildType == "release") {
            "org.schabi.newpipe.player.vot.VotAuthParcelInstrumentation"
        } else {
            "androidx.test.runner.AndroidJUnitRunner"
        }
        buildConfigField("String", "VOT_YANDEX_CLIENT_ID", "\"$votYandexClientId\"")
        buildConfigField("String", "VOT_PROJECT_URL", "\"$VOT_PROJECT_URL\"")
        resValue("bool", "vot_yandex_sdk_enabled", votYandexClientId.isNotEmpty().toString())
        manifestPlaceholders["YANDEX_CLIENT_ID"] = votYandexClientId.ifEmpty { "0000000000000000000000000000000a" }
    }

    if (releaseSigningConfigured) {
        signingConfigs.create("votRelease") {
            storeFile = releaseStoreFile
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        debug {
            isDebuggable = true

            // Keep the registered OAuth package stable across Git branches and source archives.
            applicationIdSuffix = ".debug.mycode"
            resValue("string", "app_name", VOT_APP_NAME)
        }

        release {
            testProguardFiles("proguard-auth-test.pro")
            applicationIdSuffix = ".vot"
            resValue("string", "app_name", VOT_APP_NAME)
            buildConfigField("String", "VOT_YANDEX_CLIENT_ID", "\"$votYandexReleaseClientId\"")
            resValue("bool", "vot_yandex_sdk_enabled", votYandexReleaseClientId.isNotEmpty().toString())
            manifestPlaceholders["YANDEX_CLIENT_ID"] = votYandexReleaseClientId.ifEmpty { "0000000000000000000000000000000a" }
            if (releaseSigningConfigured) signingConfig = signingConfigs.getByName("votRelease")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }

        register("continuous") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            isDefault = true
            buildConfigField("String", "VOT_YANDEX_CLIENT_ID", "\"$votYandexClientId\"")
            resValue("bool", "vot_yandex_sdk_enabled", votYandexClientId.isNotEmpty().toString())
            manifestPlaceholders["YANDEX_CLIENT_ID"] = votYandexClientId.ifEmpty { "0000000000000000000000000000000a" }

            // suffix the app id and the app name with git branch name
            if (normalizedWorkingBranch.isEmpty() || workingBranch in defaultBranches) {
                applicationIdSuffix = ".continuous"
                resValue("string", "app_name", "$VOT_APP_NAME Continuous")
            } else {
                applicationIdSuffix = ".continuous.$normalizedWorkingBranch"
                resValue("string", "app_name", "$VOT_APP_NAME $workingBranch")
            }
        }
    }

    lint {
        lintConfig = file("lint.xml")
        // Continue the debug build even when errors are found
        abortOnError = false
    }

    compileOptions {
        // Flag to enable support for the new language APIs
        isCoreLibraryDesugaringEnabled = true
        encoding = "utf-8"
    }

    sourceSets {
        getByName("androidTest") {
            if (testBuildType == "release") {
                // Never run database/migration fixtures against a user's release data.
                java.directories.clear()
                java.directories += "$projectDir/src/releaseAuthTest/java"
                kotlin.directories.clear()
                kotlin.directories += "$projectDir/src/releaseAuthTest/java"
            }
            assets.directories += "$projectDir/schemas"
        }
    }

    androidResources {
        generateLocaleConfig = true
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        resValues = true
    }

    packaging {
        resources {
            // remove two files which belong to jsoup
            // no idea how they ended up in the META-INF dir...
            excludes += setOf(
                "META-INF/README.md",
                "META-INF/CHANGES",
                "META-INF/COPYRIGHT" // "COPYRIGHT" belongs to RxJava...
            )
        }
    }
}

val validateVotReleaseSigning = tasks.register("validateVotReleaseSigning") {
    doLast {
        check(releaseSigningConfigured) {
            "No release key configured. Use scripts/New-ReleaseKey.ps1 and scripts/Build-Release.ps1, or private VOT_RELEASE_* environment variables."
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { mustRunAfter(validateVotReleaseSigning) }
tasks.register("assembleSignedRelease") {
    group = "build"
    description = "Builds the signed VOTandTube release APK; fails when signing is not configured."
    dependsOn(validateVotReleaseSigning, "assembleRelease")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Custom dependency configuration for ktlint
val ktlint by configurations.creating

checkstyle {
    configDirectory = rootProject.file("checkstyle")
    isIgnoreFailures = false
    isShowViolations = true
    toolVersion = libs.versions.checkstyle.get()
}

tasks.register<Checkstyle>("runCheckstyle") {
    source("src")
    include("**/*.java")
    exclude("**/gen/**")
    exclude("**/R.java")
    exclude("**/BuildConfig.java")
    exclude("main/java/us/shandian/giga/**")

    classpath = configurations.getByName("checkstyle")

    isShowViolations = true

    reports {
        xml.required = true
        html.required = true
    }
}

val outputDir = project.layout.buildDirectory.dir("reports/ktlint/")
val inputFiles = fileTree("src") { include("**/*.kt") }

tasks.register<JavaExec>("runKtlint") {
    inputs.files(inputFiles)
    outputs.dir(outputDir)
    mainClass.set("com.pinterest.ktlint.Main")
    classpath = configurations.getByName("ktlint")
    args = listOf("--editorconfig=../.editorconfig", "src/**/*.kt")
    jvmArgs = listOf("--add-opens", "java.base/java.lang=ALL-UNNAMED")
}

tasks.register<JavaExec>("formatKtlint") {
    inputs.files(inputFiles)
    outputs.dir(outputDir)
    mainClass.set("com.pinterest.ktlint.Main")
    classpath = configurations.getByName("ktlint")
    args = listOf("--editorconfig=../.editorconfig", "-F", "src/**/*.kt")
    jvmArgs = listOf("--add-opens", "java.base/java.lang=ALL-UNNAMED")
}

tasks.register<CheckDependenciesOrder>("checkDependenciesOrder") {
    tomlFile = layout.projectDirectory.file("../gradle/libs.versions.toml")
}

afterEvaluate {
    tasks.named("preDebugBuild").configure {
        if (!System.getProperties().containsKey("skipFormatKtlint")) {
            dependsOn("formatKtlint")
        }
        dependsOn("runCheckstyle", "runKtlint", "checkDependenciesOrder")
    }
}

sonar {
    properties {
        property("sonar.projectKey", "TeamNewPipe_NewPipe")
        property("sonar.organization", "teamnewpipe")
        property("sonar.host.url", "https://sonarcloud.io")
    }
}

dependencies {
    // Desugaring
    coreLibraryDesugaring(libs.android.desugar)

    // NewPipe libraries
    implementation(projects.shared)
    implementation(projects.votAndroid)
    implementation(libs.newpipe.nanojson)
    implementation(libs.newpipe.extractor)
    implementation(libs.newpipe.filepicker)

    // Checkstyle
    checkstyle(libs.puppycrawl.checkstyle)
    ktlint(libs.pinterest.ktlint)

    // AndroidX
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.cardview)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle.livedata)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.localbroadcastmanager)
    implementation(libs.androidx.media)
    implementation(libs.androidx.preference)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.rxjava3)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.androidx.viewpager2)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.work.rxjava3)
    implementation(libs.google.android.material)
    implementation(libs.androidx.webkit)

    // Coroutines interop
    implementation(libs.kotlinx.coroutines.rx3)

    // Kotlinx Serialization
    implementation(libs.kotlinx.serialization.json)

    // Third-party libraries
    implementation(libs.livefront.bridge)
    implementation(libs.evernote.statesaver.core)
    kapt(libs.evernote.statesaver.compiler)

    // Yandex account broker, with native sign-in preferred over a browser.
    implementation(libs.yandex.auth)

    // HTML parser
    implementation(libs.jsoup)

    // HTTP client
    implementation(libs.squareup.okhttp)
    implementation(libs.squareup.okhttp.brotli)

    // Media player
    implementation(libs.google.exoplayer.core)
    implementation(libs.google.exoplayer.dash)
    implementation(libs.google.exoplayer.database)
    implementation(libs.google.exoplayer.datasource)
    implementation(libs.google.exoplayer.hls)
    implementation(libs.google.exoplayer.mediasession)
    implementation(libs.google.exoplayer.smoothstreaming)
    implementation(libs.google.exoplayer.ui)

    // Manager for complex RecyclerView layouts
    implementation(libs.lisawray.groupie.core)
    implementation(libs.lisawray.groupie.viewbinding)

    // Image loading
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Markdown library for Android
    implementation(libs.noties.markwon.core)
    implementation(libs.noties.markwon.linkify)

    // Crash reporting
    implementation(libs.acra.core)
    compileOnly(libs.google.autoservice.annotations)
    ksp(libs.zacsweers.autoservice.compiler)

    // Properly restarting
    implementation(libs.jakewharton.phoenix)

    // Reactive extensions for Java VM
    implementation(libs.reactivex.rxjava)
    implementation(libs.reactivex.rxandroid)
    // RxJava binding APIs for Android UI widgets
    implementation(libs.jakewharton.rxbinding)

    // Date and time formatting
    implementation(libs.ocpsoft.prettytime)

    // Debugging and memory leak detection
    debugImplementation(libs.squareup.leakcanary.watcher)
    debugImplementation(libs.squareup.leakcanary.plumber)
    debugImplementation(libs.squareup.leakcanary.core)
    // Debug bridge for Android
    debugImplementation(libs.facebook.stetho.core)
    debugImplementation(libs.facebook.stetho.okhttp3)

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.mockito.core)

    if (votTestBuildType != "release") {
        androidTestImplementation(libs.androidx.junit)
        androidTestImplementation(libs.androidx.runner)
        androidTestImplementation(libs.androidx.room.testing)
        androidTestImplementation(libs.assertj.core)
    }
}

aboutLibraries {
    collect {
        configPath = file("../config/aboutlibraries")
    }
    export {
        outputFile = file("../shared/src/androidMain/assets/aboutlibraries.json")
        prettyPrint = true
        excludeFields.addAll("organization", "scm", "funding")
    }
    library {
        exclusionPatterns = listOf(
            Pattern.compile("^com\\.github\\.TeamNewPipe:NewPipeExtractor$"),
            Pattern.compile("^com\\.evernote:android-state$")
        )
    }
}
