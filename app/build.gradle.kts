import io.gitlab.arturbosch.detekt.Detekt
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.detekt)
    alias(libs.plugins.ktlint)
}

// Signature de la version publiée : fournie par la CI (secrets GitHub) ou par l'environnement local.
// Sans clé, la version "release" est signée avec la clé de développement (suffisant pour un usage personnel).
val releaseKeystorePath: String? = System.getenv("MASAR_KEYSTORE_PATH")

android {
    // Toutes les langues restent dans l'appli : la langue se choisit dans les Réglages.
    bundle {
        language {
            enableSplit = false
        }
    }

    namespace = "com.masar"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.masar"
        minSdk = 26
        targetSdk = 36
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("VERSION_NAME") ?: "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        localeFilters += listOf("fr", "en", "ar")
    }

    signingConfigs {
        // Clé de développement fixe, versionnée : chaque version de test s'installe par-dessus la précédente,
        // quel que soit le poste ou la CI qui l'a construite. Ne pas l'utiliser pour une publication publique.
        getByName("debug") {
            storeFile = rootProject.file("config/signing/dev.keystore")
            storePassword = "android"
            keyAlias = "masar-dev"
            keyPassword = "android"
        }
        if (releaseKeystorePath != null) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = System.getenv("MASAR_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("MASAR_KEY_ALIAS")
                keyPassword = System.getenv("MASAR_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    // Un APK par architecture : le téléphone ne télécharge que le code natif qui le concerne.
    // Désactivé pour l'App Bundle (-Pmasar.abiSplits=false) : le Play Store fait ce découpage lui-même.
    splits {
        abi {
            isEnable = providers.gradleProperty("masar.abiSplits").orNull != "false"
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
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

    lint {
        abortOnError = true
        warningsAsErrors = true
        checkDependencies = true
        // Les mises à jour de versions sont gérées par Dependabot, pas par Lint.
        disable += listOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            val screenshots = providers.gradleProperty("masar.screenshots").orNull == "true"
            test.systemProperty("roborazzi.test.record", "true")
            test.systemProperty("masar.screenshots", screenshots.toString())
            // Captures d'écran seulement sur demande (-Pmasar.screenshots=true) : la CI reste rapide.
            if (!screenshots) test.exclude("**/ScreenshotsTest*")
            // Essais contre les vrais services (réseau) : seulement sur demande (-Pmasar.live=true).
            if (providers.gradleProperty("masar.live").orNull != "true") test.exclude("**/LiveServicesTest*")
        }
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
}

tasks.withType<Detekt>().configureEach {
    jvmTarget = "17"
}

// Detekt 1.23 est compilé avec Kotlin 2.0.21 : on lui fournit cette version, indépendamment de celle du projet.
configurations.matching { it.name == "detekt" }.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin") useVersion("2.0.21")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    // Seules les icônes réellement utilisées restent dans l'APK final (R8).
    implementation(libs.compose.material.icons)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.androidx.car.app)
    implementation(libs.maplibre.android)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
    debugImplementation(libs.leakcanary.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    // Captures d'écran sur la JVM (Robolectric + Roborazzi), sans émulateur : ./gradlew recordScreens
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.leakcanary.instrumentation)
}
