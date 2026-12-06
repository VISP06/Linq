import java.util.Properties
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

// Version: linq.version (X.Y.Z) in gradle.properties; versionCode = X*10000 + Y*100 + Z.
val linqVersion: String = providers.gradleProperty("linq.version").get()
val linqVersionCode: Int = run {
    val parts = linqVersion.split('.').map { part ->
        requireNotNull(part.toIntOrNull()) { "linq.version must be X.Y.Z with numbers, was '$linqVersion'" }
    }
    require(parts.size == 3 && parts[1] in 0..99 && parts[2] in 0..99) {
        "linq.version must be X.Y.Z with Y and Z from 0 to 99, was '$linqVersion'"
    }
    parts[0] * 10000 + parts[1] * 100 + parts[2]
}

/**
 * Release signing, from `keystore.properties` in the repository root (gitignored; keys storeFile, storePassword,
 * keyAlias, keyPassword; storeFile relative to the root) or else from the environment variables
 * LINQ_KEYSTORE_FILE, LINQ_KEYSTORE_PASSWORD, LINQ_KEY_ALIAS and LINQ_KEY_PASSWORD. Null when neither is set:
 * then the release build is signed with the debug key and warns (unless "-Plinq.requireReleaseSigning=true", which
 * the release workflow sets, turns that into an error). Values are never printed, only the names of missing keys.
 */
class ReleaseSigning(val storeFile: File, val storePassword: String, val keyAlias: String, val keyPassword: String)

val releaseSigning: ReleaseSigning? = run {
    val propertiesText = providers.fileContents(rootProject.layout.projectDirectory.file("keystore.properties")).asText.orNull
    val values: Map<String, String?> = if (propertiesText != null) {
        val properties = Properties().apply { load(propertiesText.reader()) }
        listOf("storeFile", "storePassword", "keyAlias", "keyPassword").associateWith { properties.getProperty(it) }
    } else {
        mapOf(
            "LINQ_KEYSTORE_FILE" to "storeFile",
            "LINQ_KEYSTORE_PASSWORD" to "storePassword",
            "LINQ_KEY_ALIAS" to "keyAlias",
            "LINQ_KEY_PASSWORD" to "keyPassword",
        ).entries.associate { (variable, key) -> key to providers.environmentVariable(variable).orNull }
    }
    val source = if (propertiesText != null) "keystore.properties" else "LINQ_KEYSTORE_* environment variables"
    val missing = values.filterValues { it.isNullOrBlank() }.keys
    when {
        propertiesText == null && missing.size == values.size -> null
        missing.isNotEmpty() -> throw GradleException("Release signing from $source is incomplete, missing: ${missing.joinToString()}")
        else -> {
            val file = values.getValue("storeFile").orEmpty().let { path ->
                if (propertiesText != null) rootProject.file(path) else file(path)
            }
            if (!file.isFile) throw GradleException("Release keystore from $source not found: ${file.path}")
            ReleaseSigning(file, values.getValue("storePassword").orEmpty(), values.getValue("keyAlias").orEmpty(), values.getValue("keyPassword").orEmpty())
        }
    }
}
val requireReleaseSigning: Boolean = providers.gradleProperty("linq.requireReleaseSigning").orNull == "true"
if (releaseSigning == null && requireReleaseSigning) {
    throw GradleException(
        "linq.requireReleaseSigning is set but no release keystore is configured " +
            "(keystore.properties or LINQ_KEYSTORE_FILE, LINQ_KEYSTORE_PASSWORD, LINQ_KEY_ALIAS, LINQ_KEY_PASSWORD)",
    )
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
        versionCode = linqVersionCode
        versionName = linqVersion
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    signingConfigs {
        releaseSigning?.let { signing ->
            create("release") {
                storeFile = signing.storeFile
                storePassword = signing.storePassword
                keyAlias = signing.keyAlias
                keyPassword = signing.keyPassword
            }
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
            // The real key when configured (see releaseSigning); otherwise the debug key, so local builds never break.
            signingConfig = signingConfigs.getByName(if (releaseSigning != null) "release" else "debug")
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
            "com.vishruth.linq.update.GitHubReleaseDto\$\$serializer",
            "com.vishruth.linq.update.GitHubAssetDto\$\$serializer",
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

// A clear warning when the release APK falls back to the debug key (printed only when a release APK is packaged).
if (releaseSigning == null) {
    tasks.named { it == "packageRelease" }.configureEach {
        doFirst {
            logger.warn(
                "WARNING: Linq release APK is signed with the DEBUG key. Set up keystore.properties or the " +
                    "LINQ_KEYSTORE_* environment variables to sign it for distribution (see docs/RELEASING.md).",
            )
        }
    }
}