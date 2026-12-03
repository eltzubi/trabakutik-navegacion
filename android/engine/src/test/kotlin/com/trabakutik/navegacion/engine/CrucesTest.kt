package com.trabakutik.navegacion.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// Mismas pruebas que pruebas/cruces.test.cjs, repetidas aquí.

private fun rama(rumbo: Double, sentido: Sentido = Sentido.AMBOS) = Rama(rumbo, TipoVia.PISTA, sentido)

class CrucesTest {

    @Test
    fun `una via sin alternativa real no dice nada aunque gire`() {
        val cruce = Cruce(Punto(0.0, 0.0), listOf(rama(180.0), rama(60.0)))
        val r = clasificaCruce(cruce, 0.0, 60.0)
        assertEquals(ResultadoCruce(accion = Accion.SILENCIO), r)
    }

    @Test
    fun `T clasica se llega por el sur y solo se puede ir a la izquierda o a la derecha`() {
        val cruce = Cruce(Punto(0.0, 0.0), listOf(rama(180.0), rama(90.0), rama(270.0)))
        val giraDerecha = clasificaCruce(cruce, 0.0, 90.0)
        assertEquals(Accion.GIRA, giraDerecha.accion)
        assertEquals(Lado.DERECHA, giraDerecha.lado)
        assertEquals(90.0, giraDerecha.angulo)

        val giraIzquierda = clasificaCruce(cruce, 0.0, 270.0)
        assertEquals(Accion.GIRA, giraIzquierda.accion)
        assertEquals(Lado.IZQUIERDA, giraIzquierda.lado)
        assertEquals(-90.0, giraIzquierda.angulo)
    }

    @Test
    fun `bifurcacion en angulo cerrado tomar la rama que se separa es gira`() {
        val cruce = Cruce(Punto(0.0, 0.0), listOf(rama(180.0), rama(10.0), rama(70.0)))
        val r = clasificaCruce(cruce, 0.0, 70.0)
        assertEquals(Accion.GIRA, r.accion)
        assertEquals(Lado.DERECHA, r.lado)
        assertEquals(70.0, r.angulo)
    }

    @Test
    fun `bifurcacion en angulo cerrado tomar la rama casi recta es sigue recto`() {
        val cruce = Cruce(Punto(0.0, 0.0), listOf(rama(180.0), rama(10.0), rama(70.0)))
        val r = clasificaCruce(cruce, 0.0, 10.0)
        assertEquals(ResultadoCruce(accion = Accion.SIGUE_RECTO), r)
    }

    @Test
    fun `rotonda de tres salidas cuenta las salidas en el sentido de la marcha`() {
        val cruce = Cruce(
            Punto(0.0, 0.0),
            listOf(rama(180.0), rama(90.0), rama(0.0), rama(270.0)),
            rotonda = true,
        )

        val porElEste = clasificaCruce(cruce, 0.0, 90.0)
        assertEquals(Accion.ROTONDA, porElEste.accion)
        assertEquals(Lado.DERECHA, porElEste.lado)
        assertEquals(2, porElEste.salida)

        val deFrente = clasificaCruce(cruce, 0.0, 0.0)
        assertEquals(1, deFrente.salida)

        val porElOeste = clasificaCruce(cruce, 0.0, 270.0)
        assertEquals(Lado.IZQUIERDA, porElOeste.lado)
        assertEquals(3, porElOeste.salida)
    }

    @Test
    fun `una rama prohibida en el sentido de entrada nunca cuenta como alternativa de salida`() {
        val cruce = Cruce(Punto(0.0, 0.0), listOf(rama(180.0), rama(90.0), rama(270.0, Sentido.SOLO_ENTRADA)))
        val r = clasificaCruce(cruce, 0.0, 90.0)
        assertEquals(ResultadoCruce(accion = Accion.SILENCIO), r)
    }

    @Test
    fun `si ninguna rama coincide con el rumbo real de salida falla alto y claro`() {
        val cruce = Cruce(Punto(0.0, 0.0), listOf(rama(180.0), rama(90.0), rama(270.0)))
        assertFailsWith<ClasificacionInvalida> { clasificaCruce(cruce, 0.0, 10.0) }
    }

    @Test
    fun `si ninguna rama coincide con el rumbo de llegada falla alto y claro`() {
        val cruce = Cruce(Punto(0.0, 0.0), listOf(rama(90.0), rama(270.0)))
        assertFailsWith<ClasificacionInvalida> { clasificaCruce(cruce, 0.0, 90.0) }
    }
}
