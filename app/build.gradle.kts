import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

/**
 * Release signing: locally from keystore.properties (ignored by git); on
 * GitHub Actions from the SIGNING_* variables. Without either, it's signed
 * with the debug key.
 */
val keystoreProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}

fun signingValue(env: String, prop: String): String? =
    System.getenv(env)?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(prop)

val releaseStoreFile = signingValue("SIGNING_STORE_FILE", "storeFile")?.let { rootProject.file(it) }

android {
    namespace = "io.github.maciasdav.instaglass"
    compileSdk = 37

    defaultConfig {
        // The LSPosed Modules Repo requires io.github.<user> without an own domain.
        applicationId = "io.github.maciasdav.instaglass"
        // RuntimeShader / RenderEffect.createRuntimeShaderEffect need API 33.
        minSdk = 33
        targetSdk = 36
        // On CI they come from the tag (v1.2.3 → 1.2.3) and 100 + the run number,
        // so they always stay above local builds.
        versionCode = providers.gradleProperty("versionCode").orNull?.toInt() ?: 105
        versionName = providers.gradleProperty("versionName").orNull ?: "1.0.5"
    }

    signingConfigs {
        if (releaseStoreFile?.exists() == true) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = signingValue("SIGNING_STORE_PASSWORD", "storePassword")
                keyAlias = signingValue("SIGNING_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("SIGNING_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8 strips the unused parts of Compose and the icons; the module is
            // kept whole (see proguard-rules.pro).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        // Material 3 Expressive is still experimental.
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
        optIn.add("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
    }
}

dependencies {
    // LSPosed provides it at runtime: never bundle it.
    compileOnly("de.robv.android.xposed:api:82")

    // Settings app: Compose 1.11 (what Miuix 0.9.3 needs; works with SDK 36 and AGP 8.10).
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    // 1.5 alpha (same as the Horizon launcher): Material 3 Expressive, shapes and motion.
    implementation("androidx.compose.material3:material3:1.5.0-alpha18")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.15.0")

    // HyperOS style (the same one the KernelSU manager uses). It also brings
    // material-color-utilities, which generates the Material 3 palettes.
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.3")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.3")
    // Material You palette generator (the same version Miuix uses internally).
    implementation("com.materialkolor:material-color-utilities-android:4.1.1")
}
