package com.trabakutik.navegacion.engine

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// Puerto a Kotlin de nucleo/geometria.js (repositorio trabakutik-navegacion).
// Mismo comportamiento, mismas pruebas (ver GeometriaTest.kt) — es la pieza
// que tiene que dar igual aquí y en JavaScript.

data class Punto(val lat: Double, val lon: Double, val elevacion: Double? = null)

data class Proyeccion(val fraccion: Double, val separacion: Double, val distanciaDesdeA: Double)

private const val RADIO_TIERRA_M = 6371008.8
private const val GRADOS_A_RADIANES = PI / 180

private fun aRadianes(grados: Double) = grados * GRADOS_A_RADIANES
private fun aGrados(radianes: Double) = radianes / GRADOS_A_RADIANES

fun distanciaMetros(a: Punto, b: Punto): Double {
    val dLat = aRadianes(b.lat - a.lat)
    val dLon = aRadianes(b.lon - a.lon)
    val latA = aRadianes(a.lat)
    val latB = aRadianes(b.lat)
    val h = sin(dLat / 2).let { it * it } + cos(latA) * cos(latB) * sin(dLon / 2).let { it * it }
    val hAcotado = min(1.0, max(0.0, h))
    return 2 * RADIO_TIERRA_M * asin(sqrt(hAcotado))
}

fun rumbo(a: Punto, b: Punto): Double {
    val latA = aRadianes(a.lat)
    val latB = aRadianes(b.lat)
    val dLon = aRadianes(b.lon - a.lon)
    val y = sin(dLon) * cos(latB)
    val x = cos(latA) * sin(latB) - sin(latA) * cos(latB) * cos(dLon)
    val grados = aGrados(atan2(y, x))
    return (grados + 360) % 360
}

fun diferenciaRumbo(r1: Double, r2: Double): Double {
    var diferencia = (r2 - r1) % 360
    if (diferencia <= -180) diferencia += 360
    if (diferencia > 180) diferencia -= 360
    return if (diferencia == -180.0) 180.0 else diferencia
}

fun proyectaSobreTramo(p: Punto, a: Punto, b: Punto): Proyeccion {
    val escalaLat = 111320.0
    val escalaLon = escalaLat * cos(aRadianes(p.lat))
    fun x(punto: Punto) = (punto.lon - p.lon) * escalaLon
    fun y(punto: Punto) = (punto.lat - p.lat) * escalaLat

    val ax = x(a); val ay = y(a)
    val bx = x(b); val by = y(b)
    val dx = bx - ax; val dy = by - ay
    val longitudCuadrado = dx * dx + dy * dy

    if (longitudCuadrado == 0.0) {
        return Proyeccion(fraccion = 0.0, separacion = distanciaMetros(p, a), distanciaDesdeA = 0.0)
    }

    val tSinAcotar = -(ax * dx + ay * dy) / longitudCuadrado
    val fraccion = min(1.0, max(0.0, tSinAcotar))

    val proyectadoX = ax + fraccion * dx
    val proyectadoY = ay + fraccion * dy
    val separacion = hypot(proyectadoX, proyectadoY)
    val longitudTramo = sqrt(longitudCuadrado)
    val distanciaDesdeA = fraccion * longitudTramo

    return Proyeccion(fraccion, separacion, distanciaDesdeA)
}
