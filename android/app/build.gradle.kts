// La aplicación de prueba: una pantalla (Empezar/Parar) y GuiaService, el
// Service en primer plano que habla con la pantalla apagada. Usa :engine
// para decidir qué avisar y cuándo; aquí solo vive lo que :engine no puede
// saber (permisos, GPS del sistema, texto a voz, pitidos, notificación).
// Solo se compila en GitHub Actions (necesita el SDK de Android).
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.trabakutik.navegacion"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.trabakutik.navegacion"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1-prueba"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(project(":engine"))
}
