plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.kapsul.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kapsul.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = 11
        versionName = "0.10.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Signée avec la clé de debug tant qu'il n'y a pas de clé de publication.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Image d'Android pour Robolectric, téléchargée à l'avance si le réseau bloque son téléchargement.
        val robo = System.getenv("ROBOLECTRIC_DEPS_DIR")
        if (robo != null) unitTests.all {
            it.systemProperty("robolectric.offline", "true")
            it.systemProperty("robolectric.dependency.dir", robo)
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.documentfile:documentfile:1.0.1")

    // Tests sur la JVM (Robolectric) : rendu des écrans et captures, sans appareil.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("org.robolectric:nativeruntime-dist-compat") { version { strictly("1.0.15") } }
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Tests sur un appareil ou un émulateur : rendu 3D réel.
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
