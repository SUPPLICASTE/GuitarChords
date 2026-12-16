import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.time.Duration
import java.util.Properties

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.application")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation("org.jetbrains.compose.material:material-icons-core:1.7.3")
                implementation(compose.ui)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
                implementation("com.squareup.okio:okio:3.16.4")
                implementation("io.ktor:ktor-client-core:3.6.2")
                implementation("io.ktor:ktor-client-content-negotiation:3.6.2")
                implementation("io.ktor:ktor-serialization-kotlinx-json:3.6.2")
            }
        }

        val androidMain by getting {
            dependencies {
                implementation("androidx.activity:activity-compose:1.9.3")
                implementation("io.ktor:ktor-client-cio:3.6.2")
            }
        }

        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation("io.ktor:ktor-client-cio:3.6.2")
            }
        }

        val commonTest by getting {
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun secret(key: String, envName: String): String? =
    localProperties.getProperty(key)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envName)?.takeIf { it.isNotBlank() }

val releaseStoreFile = secret("guitarchords.storeFile", "GUITARCHORDS_STORE_FILE")
val releaseStorePassword = secret("guitarchords.storePassword", "GUITARCHORDS_STORE_PASSWORD")
val releaseKeyAlias = secret("guitarchords.keyAlias", "GUITARCHORDS_KEY_ALIAS")
val releaseKeyPassword = secret("guitarchords.keyPassword", "GUITARCHORDS_KEY_PASSWORD")

android {
    namespace = "com.supplicaste.guitarchords"
    compileSdk = 36

    signingConfigs {
        if (releaseStoreFile != null && releaseStorePassword != null &&
            releaseKeyAlias != null && releaseKeyPassword != null
        ) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    defaultConfig {
        applicationId = "com.supplicaste.guitarchords"
        minSdk = 26
        targetSdk = 36
        versionCode = 8
        versionName = "1.6.0"
    }

    sourceSets["main"].manifest.srcFile("src/androidMain/AndroidManifest.xml")
    sourceSets["main"].res.srcDirs("src/androidMain/res")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }
    }

    packaging {
        resources.excludes += setOf(
            "META-INF/AL2.0",
            "META-INF/LGPL2.1",
            "META-INF/DEPENDENCIES",
            "META-INF/LICENSE*",
            "META-INF/NOTICE*",
            "META-INF/*.kotlin_module",
        )
    }

    lint {
        abortOnError = false
    }
}

compose.desktop {
    application {
        mainClass = "com.supplicaste.guitarchords.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.AppImage, TargetFormat.Exe)
            packageName = "GuitarChords"
            packageVersion = "1.6.0"
            description = "Acordes y punteos de guitarra y ukelele para tus canciones."
            vendor = "SUPPLICASTE"
            copyright = "© 2026 SUPPLICASTE"

            windows {
                menu = true
                shortcut = true
                perUserInstall = true
                dirChooser = false
                upgradeUuid = "2A4166D5-1EAA-4EFA-8064-DA78644A1473"
            }
        }
    }
}

// Los tests de red de las fuentes solo se activan con -Psmoke=true.
tasks.withType<Test>().configureEach {
    if (project.hasProperty("smoke")) {
        systemProperty("guitarchords.smoke", "true")
        timeout.set(Duration.ofMinutes(15))
    }
}
