@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

// Compiles the app's own screens and rules for the browser. build.py puts them in gen/ first.
plugins {
    kotlin("multiplatform") version "2.4.21"
    kotlin("plugin.compose") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
    id("org.jetbrains.compose") version "1.13.0"
}

kotlin {
    applyDefaultHierarchyTemplate()
    wasmJs {
        outputModuleName = "lessphone"
        browser { commonWebpackConfig { outputFileName = "lessphone.js" } }
        binaries.executable()
        compilerOptions { optIn.add("kotlin.js.ExperimentalWasmJsInterop") }
    }
    js {
        outputModuleName = "lessphone-js"
        browser { commonWebpackConfig { outputFileName = "lessphone-js.js" } }
        binaries.executable()
    }
    sourceSets {
        webMain {
            kotlin.srcDir("gen")
            dependencies {
                implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
                implementation("org.jetbrains.compose.ui:ui:1.13.0")
                implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
                implementation("org.jetbrains.kotlinx:kotlinx-browser:0.5.0")
            }
        }
    }
    compilerOptions { optIn.add("kotlin.js.ExperimentalJsExport") }
}
