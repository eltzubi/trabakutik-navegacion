package com.trabakutik.navegacion.engine

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Mismas pruebas que pruebas/geometria.test.cjs, repetidas aquí para
// comprobar que el puerto a Kotlin da el mismo resultado.

private const val METROS_POR_GRADO = 111194.9
private const val TOLERANCIA_M = 5.0

class GeometriaTest {

    @Test
    fun `un grado de latitud en el ecuador mide lo que dice la trigonometria`() {
        val a = Punto(0.0, 0.0)
        val b = Punto(1.0, 0.0)
        assertTrue(abs(distanciaMetros(a, b) - METROS_POR_GRADO) < TOLERANCIA_M)
    }

    @Test
    fun `un grado de longitud en el ecuador mide lo mismo que uno de latitud`() {
        val a = Punto(0.0, 0.0)
        val b = Punto(0.0, 1.0)
        assertTrue(abs(distanciaMetros(a, b) - METROS_POR_GRADO) < TOLERANCIA_M)
    }

    @Test
    fun `la distancia de un punto a si mismo es cero`() {
        val p = Punto(43.2, -2.5)
        assertEquals(0.0, distanciaMetros(p, p))
    }

    @Test
    fun `la distancia no depende del orden de los dos puntos`() {
        val a = Punto(43.21, -2.52)
        val b = Punto(43.19, -2.49)
        assertEquals(distanciaMetros(a, b), distanciaMetros(b, a))
    }

    @Test
    fun `rumbo hacia el norte el este el sur y el oeste en el ecuador`() {
        val origen = Punto(0.0, 0.0)
        assertTrue(abs(rumbo(origen, Punto(1.0, 0.0)) - 0) < 0.01)
        assertTrue(abs(rumbo(origen, Punto(0.0, 1.0)) - 90) < 0.01)
        assertTrue(abs(rumbo(origen, Punto(-1.0, 0.0)) - 180) < 0.01)
        assertTrue(abs(rumbo(origen, Punto(0.0, -1.0)) - 270) < 0.01)
    }

    @Test
    fun `el rumbo siempre cae en 0 360`() {
        val r = rumbo(Punto(0.0, -1.0), Punto(0.0, 0.0))
        assertTrue(r >= 0 && r < 360)
    }

    @Test
    fun `diferencia de rumbo giros normales a derecha e izquierda`() {
        assertEquals(10.0, diferenciaRumbo(10.0, 20.0))
        assertEquals(-10.0, diferenciaRumbo(20.0, 10.0))
    }

    @Test
    fun `diferencia de rumbo cruzando el norte`() {
        assertEquals(20.0, diferenciaRumbo(350.0, 10.0))
        assertEquals(-20.0, diferenciaRumbo(10.0, 350.0))
    }

    @Test
    fun `diferencia de rumbo media vuelta siempre da mas 180`() {
        assertEquals(180.0, diferenciaRumbo(0.0, 180.0))
        assertEquals(180.0, diferenciaRumbo(180.0, 0.0))
        assertEquals(180.0, diferenciaRumbo(90.0, 270.0))
    }

    private val a = Punto(0.0, 0.0)
    private val b = Punto(0.0, 0.001)

    @Test
    fun `proyeccion un punto en el punto medio del tramo cae ahi mismo`() {
        val medio = Punto(0.0, 0.0005)
        val r = proyectaSobreTramo(medio, a, b)
        assertTrue(abs(r.fraccion - 0.5) < 0.001)
        assertTrue(r.separacion < 0.5)
    }

    @Test
    fun `proyeccion un punto desplazado en perpendicular mantiene la fraccion`() {
        val desplazado = Punto(0.0005, 0.0005)
        val esperado = METROS_POR_GRADO * 0.0005
        val r = proyectaSobreTramo(desplazado, a, b)
        assertTrue(abs(r.fraccion - 0.5) < 0.005)
        assertTrue(abs(r.separacion - esperado) < TOLERANCIA_M)
    }

    @Test
    fun `proyeccion un punto mas alla del extremo b se acota a fraccion 1`() {
        val masAlla = Punto(0.0, 0.002)
        val r = proyectaSobreTramo(masAlla, a, b)
        assertEquals(1.0, r.fraccion)
        val esperado = METROS_POR_GRADO * 0.001
        assertTrue(abs(r.separacion - esperado) < TOLERANCIA_M)
    }

    @Test
    fun `proyeccion un punto antes del extremo a se acota a fraccion 0`() {
        val antes = Punto(0.0, -0.001)
        val r = proyectaSobreTramo(antes, a, b)
        assertEquals(0.0, r.fraccion)
        val esperado = METROS_POR_GRADO * 0.001
        assertTrue(abs(r.separacion - esperado) < TOLERANCIA_M)
    }

    @Test
    fun `proyeccion distanciaDesdeA no pasa de la longitud del tramo`() {
        val longitudTramo = distanciaMetros(a, b)
        val r = proyectaSobreTramo(b, a, b)
        assertEquals(1.0, r.fraccion)
        assertTrue(abs(r.distanciaDesdeA - longitudTramo) < TOLERANCIA_M)
    }

    @Test
    fun `proyeccion un tramo degenerado no revienta`() {
        val r = proyectaSobreTramo(Punto(0.001, 0.001), a, a)
        assertEquals(0.0, r.fraccion)
        assertTrue(r.separacion > 0)
    }
}
