// Módulo Kotlin puro, sin el plugin de Android: el puerto de /nucleo/ (ver el
// repositorio raíz) para que corra igual dentro de un Service de Android.
// Se compila y se prueba con el JDK solo, sin el SDK de Android.
plugins {
    kotlin("jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
    kotlinOptions.jvmTarget = "17"
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
