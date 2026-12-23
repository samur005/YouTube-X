import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.samur005.youtubex"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.samur005.youtubex"
        minSdk = 26
        targetSdk = 35
        versionCode = 303
        versionName = "3.0.3"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    // Подпись релиза: путь к файлу свойств берётся из переменной окружения
    // YOUTUBEX_KEYSTORE_PROPERTIES или из local.properties (youtubeX.keystoreProperties).
    // Без ключа сборка release остаётся неподписанной, поэтому CI и другие разработчики собирают как обычно.
    val keystorePropsPath: String? = System.getenv("YOUTUBEX_KEYSTORE_PROPERTIES")
        ?: Properties().apply {
            val f = rootProject.file("local.properties")
            if (f.exists()) f.inputStream().use { load(it) }
        }.getProperty("youtubeX.keystoreProperties")
    val keystoreProps = Properties().apply {
        val f = keystorePropsPath?.takeIf { it.isNotBlank() }?.let { rootProject.file(it) }
        if (f != null && f.exists()) f.inputStream().use { load(it) }
    }
    val hasReleaseKey = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
        .all { !keystoreProps.getProperty(it).isNullOrBlank() } &&
        rootProject.file(keystoreProps.getProperty("storeFile", "")).exists()

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            // R8/shrinking пока выключены: вывод R8 не проверялся и может сломать
            // рефлексию/сериализацию/NewPipeExtractor. Сборка остаётся не-debuggable.
            isMinifyEnabled = false
            isShrinkResources = false
            isDebuggable = false
            if (hasReleaseKey) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        // Ложное срабатывание Instantiatable: PlaybackService (@AndroidEntryPoint) наследует
        // Hilt_PlaybackService -> MediaSessionService -> android.app.Service.
        disable += "Instantiatable"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(project(":core:ui"))
    implementation(project(":core:database"))
    implementation(project(":core:innertube"))
    implementation(project(":core:player"))
    implementation(project(":core:downloader"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.webkit)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.foundation)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.coil.compose)
    implementation(libs.datastore.preferences)
    implementation(libs.media3.ui)
    implementation(libs.media3.exoplayer)
    implementation(libs.work.runtime.ktx)

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation(libs.okhttp)
    testImplementation(libs.newpipe.extractor)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.ext.compiler)
}
