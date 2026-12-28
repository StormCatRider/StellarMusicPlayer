plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.stellar.musicplayer"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.stellar.musicplayer"
        minSdk = 29
        targetSdk = 35
        // Versión de la app: se sube en cada cambio. Es la que se pone al publicar en GitHub (vX.Y.Z).
        // El número interno sale solo de la versión (1.1.10 → 10110), así Android acepta la actualización.
        val appVersion = "1.1.21"
        val (vMajor, vMinor, vPatch) = appVersion.split(".").map { it.toInt() }
        versionName = appVersion
        versionCode = vMajor * 10000 + vMinor * 100 + vPatch
    }

    // Dos versiones de la misma app. Todo el código es común (src/main) menos la forma de apoyar:
    //  - github: la que se publica en GitHub, con Ko-fi (src/github)
    //  - play:   la de Google Play, sin Ko-fi (src/play)
    // En Android Studio se elige en "Build Variants": githubDebug, playDebug, etc.
    flavorDimensions += "tienda"
    productFlavors {
        create("github") {
            dimension = "tienda"
            isDefault = true
        }
        create("play") {
            dimension = "tienda"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
    lint {
        // App personal: permitimos MANAGE_EXTERNAL_STORAGE para leer letras .lrc
        disable += "ScopedStorage"
        abortOnError = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // Reproducción
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")

    // Color de portada
    implementation("androidx.palette:palette-ktx:1.0.0")

    // Editar etiquetas y portadas dentro del archivo
    implementation("net.jthink:jaudiotagger:3.0.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.9.0")
    implementation("com.google.guava:guava:33.3.1-android")
}
