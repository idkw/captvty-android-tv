import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.valentin.replaytv"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.valentin.replaytv"
        minSdk = 24
        targetSdk = 36
        versionCode = 29
        // -Preplaytv.versionName=… permet de construire une version « ancienne » pour tester les mises à jour.
        versionName = (project.findProperty("replaytv.versionName") as String?) ?: "0.9.0"
    }

    // Deux variantes de la même application : « tv » (télécommande, Google TV) et « mobile »
    // (écran tactile, smartphone). Le code commun est dans src/main, l'interface de chacune dans
    // src/tv et src/mobile. La variante mobile a son propre identifiant : elle peut coexister avec
    // la version TV sur un même appareil et ne la remplace jamais.
    flavorDimensions += "device"
    productFlavors {
        create("tv") {
            dimension = "device"
            buildConfigField("String", "UPDATE_ASSET_PREFIX", "\"replaytv-v\"")
        }
        create("mobile") {
            dimension = "device"
            applicationIdSuffix = ".mobile"
            buildConfigField("String", "UPDATE_ASSET_PREFIX", "\"replaytv-mobile-v\"")
        }
    }

    // Un APK par architecture (arm64-v8a : box 64 bits, armeabi-v7a : box 32 bits, x86_64 : émulateur)
    // plus un APK universel qui s'installe partout. L'environnement Python de yt-dlp pèse ~30 Mo
    // par architecture, d'où le découpage.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    // Clé de release : fournie par l'environnement (secrets GitHub en CI, .env en local) ; à défaut,
    // la clé de debug, et les mises à jour en place depuis l'application ne fonctionneront pas.
    val releaseKeystorePath = System.getenv("RELEASE_KEYSTORE_PATH")
    val releaseKeystorePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
    val releaseKeyAlias = System.getenv("RELEASE_KEY_ALIAS")
    val releaseKeyPassword = System.getenv("RELEASE_KEY_PASSWORD")
    val releaseSigningConfigured = listOf(releaseKeystorePath, releaseKeystorePassword, releaseKeyAlias, releaseKeyPassword).all { !it.isNullOrBlank() }
    if (releaseSigningConfigured) {
        signingConfigs.create("release") {
            val keystore = File(releaseKeystorePath!!)
            storeFile = if (keystore.isAbsolute) keystore else rootProject.file(releaseKeystorePath)
            storePassword = releaseKeystorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (releaseSigningConfigured) "release" else "debug")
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
        // Requis par youtubedl-android : les .so (python, ffmpeg) doivent être extraits sur disque.
        jniLibs.useLegacyPackaging = true
        // Fichiers de licence et d'index en double dans les jars BouncyCastle.
        resources.excludes += setOf("META-INF/LICENSE.md", "META-INF/NOTICE.md", "META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-opt-in=androidx.tv.material3.ExperimentalTvMaterial3Api")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    "tvImplementation"(libs.tv.material)
    "mobileImplementation"(libs.compose.material3)
    "mobileImplementation"(libs.compose.material.icons.core)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)

    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.bouncycastle.pg)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
}
