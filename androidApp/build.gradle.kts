import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.compose.material3)
    implementation(libs.androidx.lifecycle.runtimeCompose)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

android {
    namespace = "com.vishruth.linq"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.vishruth.linq"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = providers.gradleProperty("linq.version").get()
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Debug-signed for now so the release APK installs on the emulator; a real keystore comes with publishing.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

// Release smoke check of the R8 rules: the classes that are only reached by reflection or JNI must survive
// minification under their own names. Runs after R8: .\gradlew.bat :androidApp:verifyReleaseKeepRules
val verifyReleaseKeepRules by tasks.registering {
    group = "verification"
    description = "Checks that R8 kept the serializers, the Room database and the SQLite JNI classes."
    dependsOn("minifyReleaseWithR8", "mergeReleaseComposeMapping")
    val mapping = layout.buildDirectory.file("outputs/mapping/release/mapping.txt")
    inputs.file(mapping)
    doLast {
        val text = mapping.get().asFile.readText()
        val required = listOf(
            "com.vishruth.linq.net.ItemDto\$\$serializer",
            "com.vishruth.linq.net.HealthResponse\$\$serializer",
            "com.vishruth.linq.net.PairResponse\$\$serializer",
            "com.vishruth.linq.net.ErrorResponse\$\$serializer",
            "com.vishruth.linq.data.LinqDatabase_Impl",
            "androidx.sqlite.driver.bundled.BundledSQLiteDriverKt",
        )
        val missing = required.filterNot { name ->
            Regex("^${Regex.escape(name)} -> ${Regex.escape(name)}:", RegexOption.MULTILINE).containsMatchIn(text)
        }
        check(missing.isEmpty()) { "R8 removed or renamed classes the app needs at runtime: $missing" }
        logger.lifecycle("R8 keep rules OK (${required.size} classes checked)")
    }
}