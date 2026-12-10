import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
// Clave de firma fija, guardada FUERA del repositorio (../firma.properties, no se sube a GitHub).
// Si no existe (p. ej. en la compilación de GitHub), se usa la clave de depuración normal.
val firma = Properties().apply {
    val f = rootProject.file("../firma.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "org.pictodia.mobile"
    compileSdk = 35
    defaultConfig {
        applicationId = "org.pictodia" // igual que el reloj (Data Layer)
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    signingConfigs {
        if (!firma.isEmpty) create("pictodia") {
            storeFile = rootProject.file("../" + firma.getProperty("archivo"))
            storePassword = firma.getProperty("clave")
            keyAlias = firma.getProperty("alias")
            keyPassword = firma.getProperty("clave")
        }
    }
    buildTypes {
        if (!firma.isEmpty) {
            getByName("debug") { signingConfig = signingConfigs.getByName("pictodia") }
            getByName("release") { signingConfig = signingConfigs.getByName("pictodia") }
        }
    }
}
dependencies {
    implementation(project(":shared"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.play.services.wearable)
}
