import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val googleWebClientId: String = localProps.getProperty("GOOGLE_WEB_CLIENT_ID", "")
    .trim()
    .replace("\"", "\\\"")

val releaseKeystorePath: String? = System.getenv("RELEASE_KEYSTORE_FILE")
    ?: localProps.getProperty("RELEASE_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

val appVersionCode = 3
val appVersionName = "1.2.0"

android {
    namespace = "com.jenil.expensetracker"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.jenil.expensetracker"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
        androidResources.localeFilters += arrayOf("en")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
    }

    signingConfigs {
        if (releaseKeystorePath != null && file(releaseKeystorePath).exists()) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                    ?: localProps.getProperty("RELEASE_KEYSTORE_PASSWORD", "")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                    ?: localProps.getProperty("RELEASE_KEY_ALIAS", "")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
                    ?: localProps.getProperty("RELEASE_KEY_PASSWORD", "")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += arrayOf("META-INF/*.version", "META-INF/**/LICENSE.txt")
        }
    }
}

dependencies {
    implementation(project(":iris-ui"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(libs.play.services.auth)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.exifinterface)
    testImplementation("junit:junit:4.13.2")
}

// Always emit a cleanly named APK (e.g. Expense_Tracker_v1.2.0.apk) into build/outputs/named-apk/
// so GitHub Release uploads never show the generic "app-release.apk" name.
val copyNamedReleaseApk = tasks.register<Copy>("copyNamedReleaseApk") {
    val srcDir = layout.buildDirectory.dir("outputs/apk/release")
    val outDir = layout.buildDirectory.dir("outputs/named-apk")
    val targetName = "Expense_Tracker_v$appVersionName.apk"
    from(srcDir) {
        include("app-release.apk")
    }
    into(outDir)
    rename("app-release.apk", targetName)
}

val copyNamedDebugApk = tasks.register<Copy>("copyNamedDebugApk") {
    val srcDir = layout.buildDirectory.dir("outputs/apk/debug")
    val outDir = layout.buildDirectory.dir("outputs/named-apk")
    val targetName = "Expense_Tracker_v$appVersionName-debug.apk"
    from(srcDir) {
        include("app-debug.apk")
    }
    into(outDir)
    rename("app-debug.apk", targetName)
}

tasks.matching { it.name == "assembleRelease" }.configureEach {
    finalizedBy(copyNamedReleaseApk)
}
tasks.matching { it.name == "assembleDebug" }.configureEach {
    finalizedBy(copyNamedDebugApk)
}
