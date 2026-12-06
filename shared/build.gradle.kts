import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidxRoom)
}

// BuildInfo.VERSION is generated from linq.version in gradle.properties, the only place the version is written.
val generateBuildInfo by tasks.registering {
    val version = providers.gradleProperty("linq.version")
    val outputDir = layout.buildDirectory.dir("generated/linq/commonMain/kotlin")
    inputs.property("version", version)
    outputs.dir(outputDir)
    doLast {
        val file = outputDir.get().asFile.resolve("com/vishruth/linq/core/BuildInfo.kt")
        file.parentFile.mkdirs()
        file.writeText(
            """
            |package com.vishruth.linq.core
            |
            |/** Generated from `linq.version` in gradle.properties by `generateBuildInfo`. Do not edit. */
            |object BuildInfo {
            |    const val VERSION = "${version.get()}"
            |}
            |
            """.trimMargin(),
        )
    }
}

kotlin {
    compilerOptions {
        // Room's generated actual for LinqDatabaseConstructor triggers the Beta warning for expect/actual classes.
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }
    jvm()
    android {
       namespace = "com.vishruth.linq.shared"
       compileSdk = libs.versions.android.compileSdk.get().toInt()
       minSdk = libs.versions.android.minSdk.get().toInt()
       compilerOptions {
           jvmTarget = JvmTarget.JVM_11
       }
       androidResources {
           enable = true
       }
       withHostTest {
           isIncludeAndroidResources = true
       }
       withDeviceTestBuilder {
           sourceSetTreeName = "test"
       }.configure {
           instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
       }
    }
    sourceSets {
        commonMain {
            kotlin.srcDir(files(layout.buildDirectory.dir("generated/linq/commonMain/kotlin")).builtBy(generateBuildInfo))
        }
        androidMain.dependencies {
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.compose.uiTooling)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
        }
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.haze)
            implementation(libs.haze.blur)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.io.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.androidx.room.runtime)
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.androidx.datastore.preferences.core)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.websockets)
            implementation(libs.ktor.client.contentNegotiation)
            implementation(libs.ktor.serialization.kotlinxJson)
        }
        jvmMain.dependencies {
            implementation(libs.ktor.client.cio)
            implementation(libs.ktor.server.core)
            implementation(libs.ktor.server.cio)
            implementation(libs.ktor.server.auth)
            implementation(libs.ktor.server.statusPages)
            implementation(libs.ktor.server.websockets)
            implementation(libs.ktor.server.contentNegotiation)
            implementation(libs.jmdns)
            implementation(libs.jna)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        jvmTest.dependencies {
            implementation(libs.ktor.server.testHost)
            implementation(libs.ktor.client.okhttp)
            // Skiko's native renderer for this OS, so ScreenRenderTest can draw the screens off-screen (test only).
            implementation(compose.desktop.currentOs)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.androidx.testRunner)
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
    add("kspJvm", libs.androidx.room.compiler)
    add("kspAndroid", libs.androidx.room.compiler)
}

// Opt-in tests that need real multicast on this machine: `.\gradlew.bat :shared:jvmTest "-Plinq.mdns.tests=true"` (quoted: PowerShell splits it at the dot otherwise).
tasks.withType<Test>().configureEach {
    systemProperty("linq.mdns.tests", providers.gradleProperty("linq.mdns.tests").getOrElse("false"))
    systemProperty("linq.version", providers.gradleProperty("linq.version").get())
}
