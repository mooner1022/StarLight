import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.mooner.configdsl"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_1_8
    }
    // The public API, dumped to api/ConfigDSL.api: checkKotlinAbi fails when the code no longer matches it, and
    // updateKotlinAbi rewrites it. A plugin is built against this library as it is against PluginCore, so what is
    // taken from here, or changed, breaks the plugins that were built with it.
    @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
    abiValidation {
        // Android has no main compilation; every variant's classes are dumped together.
        binariesSource.set(org.jetbrains.kotlin.gradle.dsl.abi.BinariesSource.NON_TEST_COMPILATIONS)
    }
}

dependencies {
    api(libs.bundles.androidx)
    api(libs.bundles.kotlin)
    compileOnly(libs.coil)
    compileOnly(libs.bundles.material.dialogs)

    compileOnly(files("libs/bottomsheets-debug.aar"))
}
