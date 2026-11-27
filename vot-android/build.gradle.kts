plugins {
    alias(libs.plugins.android.native.library)
}

kotlin {
    jvmToolchain(21)
}

android {
    namespace = "org.schabi.newpipe.vot"
    compileSdk {
        version = release(NEWPIPE_VERSION_SDK_COMPILE_MAJOR)
    }
    defaultConfig {
        minSdk { version = release(NEWPIPE_VERSION_SDK_MIN) }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    sourceSets {
        getByName("test").resources.srcDir("src/main/assets")
    }
}

configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
    resolutionStrategy.dependencySubstitution {
        substitute(module("io.github.dokar3:quickjs-kt-android"))
            .using(module("io.github.dokar3:quickjs-kt-jvm:1.0.15"))
    }
}

dependencies {
    implementation("io.github.dokar3:quickjs-kt:1.0.15")
    implementation(libs.kotlinx.coroutines.rx3)
    implementation(libs.squareup.okhttp)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.runner)
}
