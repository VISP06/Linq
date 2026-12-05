import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":shared"))

    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
}

compose.desktop {
    application {
        mainClass = "com.vishruth.linq.MainKt"

        nativeDistributions {
            // Windows is the only supported desktop OS. Both formats need WiX, which the Compose plugin downloads.
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "Linq"
            packageVersion = providers.gradleProperty("linq.version").get()
            description = "Local Wi-Fi clipboard and file bridge between your phone and this PC"
            vendor = "Vishruth"
            copyright = "Copyright 2026 Vishruth"
            // From suggestRuntimeModules plus what is only reached by reflection or service loading
            // (JmDNS logging, the Ktor/coroutines debug probes, charsets, SecureRandom providers).
            modules(
                "java.instrument",
                "java.management",
                "java.naming",
                "java.logging",
                "java.sql",
                "jdk.unsupported",
                "jdk.charsets",
                "jdk.crypto.ec",
            )
            windows {
                iconFile.set(project.file("icons/linq.ico"))
                // Per-user install into %LOCALAPPDATA%: no admin prompt, and the Startup shortcut is per user anyway.
                perUserInstall = true
                dirChooser = false
                menu = true
                menuGroup = "Linq"
                shortcut = true
                // Fixed so a newer installer upgrades the installed version instead of adding a second one.
                upgradeUuid = "6f0f5b7e-3c1a-4b8e-9a52-2d7c1e4f8a31"
            }
        }

        buildTypes.release.proguard {
            // Ktor (server and client), Room, JmDNS and JNA rely on reflection, service loading and JNI. The
            // installer stays correct without shrinking; the size cost is acceptable for a desktop app.
            isEnabled.set(false)
        }
    }
}

// Debug tools (sample-data menu) are on for local runs only. Packaged builds never set this property.
tasks.withType<JavaExec>().configureEach {
    systemProperty("linq.debug", "true")
}
