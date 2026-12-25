import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// De dónde baja la app sus versiones nuevas.
val repositorio: String = providers.gradleProperty("repositorio").get()

android {
    namespace = "com.asistentevoz.app"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.asistentevoz.app"
        minSdk = 26 // Android 8.0
        targetSdk = 36
        // Subir los dos en cada versión: la app se actualiza cuando este número es mayor.
        versionCode = 4
        versionName = "0.4"
        buildConfigField("String", "REPOSITORIO", "\"$repositorio\"")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            // La llave de este PC, la misma que usa INSTALAR.cmd: así una versión
            // publicada se instala encima de la que ya hay en el celular.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}
