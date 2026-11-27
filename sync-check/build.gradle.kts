plugins {
    alias(libs.plugins.android.application)
}

kotlin {
    jvmToolchain(21)
}

val productionSources by tasks.registering(Sync::class) {
    from(rootProject.file("app/src/main/java")) {
        include("org/schabi/newpipe/player/vot/VotAudioPlayerControl.kt")
        include("org/schabi/newpipe/player/vot/VotAudioMediaSource.kt")
        include("org/schabi/newpipe/player/sponsorblock/SponsorBlockSegment*.kt")
    }
    into(layout.buildDirectory.dir("generated/productionSources"))
}

android {
    namespace = "org.schabi.newpipe.vot.synccheck"
    compileSdk { version = release(NEWPIPE_VERSION_SDK_COMPILE_MAJOR) }
    defaultConfig {
        applicationId = "org.schabi.newpipe.vot.synccheck"
        minSdk { version = release(NEWPIPE_VERSION_SDK_MIN) }
        targetSdk { version = release(NEWPIPE_VERSION_SDK_TARGET) }
        versionCode = 1
        versionName = "1"
        testInstrumentationRunner = "org.schabi.newpipe.player.vot.VotSyncInstrumentation"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    sourceSets.getByName("main").apply {
        val generated = layout.buildDirectory.dir("generated/productionSources").get().asFile
        java.srcDir(generated)
        kotlin.directories += generated.path
    }
}

tasks.named("preBuild") {
    dependsOn(productionSources)
}

dependencies {
    implementation(project(":vot-android"))
    implementation(libs.google.exoplayer.core)
    implementation(libs.kotlinx.serialization.json)
}
