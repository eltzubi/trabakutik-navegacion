package com.trabakutik.navegacion.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Mismas pruebas que pruebas/guia.test.cjs, repetidas aquí.

private const val METROS_POR_GRADO = 111194.9
private const val LARGO_RUTA_M = 1000.0

private val ruta = Ruta(listOf(Punto(0.0, 0.0), Punto(0.0, LARGO_RUTA_M / METROS_POR_GRADO)))

private fun puntoEn(distanciaRecorrida: Double) = Punto(0.0, distanciaRecorrida / METROS_POR_GRADO)

private fun fijoEn(distanciaRecorrida: Double, velocidad: Double, instante: Long = 0L) =
    Posicion(puntoEn(distanciaRecorrida), instante, 5.0, velocidad)

private val cruceEnRuta = CruceEnRuta(500.0, ResultadoCruce(Accion.GIRA, Lado.DERECHA, 90.0))

private fun List<Aviso>.deTipo(tipo: TipoAviso) = filter { it.tipo == tipo }

class GuiaTest {

    @Test
    fun `andando el giro se avisa dos veces temprano y de inmediato nunca mas`() {
        val guia = Guia(ruta, listOf(cruceEnRuta))
        val giros = mutableListOf<Pair<Double, Aviso>>()
        var d = 0.0
        while (d <= 520) {
            val avisos = guia.procesaPosicion(fijoEn(d, 1.3, (d * 1000).toLong()))
            avisos.deTipo(TipoAviso.GIRO).forEach { giros.add(d to it) }
            d += 1
        }
        assertEquals(2, giros.size)
        assertEquals(1, giros[0].second.pitidos)
        assertEquals(3, giros[1].second.pitidos)
        assertEquals(Lado.DERECHA, giros[0].second.lado)
        assertEquals(460.0, giros[0].first)
        assertEquals(492.0, giros[1].first)
    }

    @Test
    fun `en bici el mismo giro se avisa mas lejos`() {
        val guia = Guia(ruta, listOf(cruceEnRuta))
        val giros = mutableListOf<Pair<Double, Aviso>>()
        var d = 0.0
        while (d <= 520) {
            val avisos = guia.procesaPosicion(fijoEn(d, 5.0, (d * 1000).toLong()))
            avisos.deTipo(TipoAviso.GIRO).forEach { giros.add(d to it) }
            d += 1
        }
        assertEquals(2, giros.size)
        assertEquals(425.0, giros[0].first)
        assertEquals(485.0, giros[1].first)
    }

    @Test
    fun `el temblor del GPS alrededor del punto de aviso no lo duplica`() {
        val guia = Guia(ruta, listOf(cruceEnRuta))
        val giros = mutableListOf<Aviso>()
        val trayecto = listOf(440.0, 455.0, 460.0, 457.0, 462.0, 459.0, 465.0, 470.0, 492.0, 490.0, 494.0, 500.0, 510.0)
        for (d in trayecto) {
            giros.addAll(guia.procesaPosicion(fijoEn(d, 1.3)).deTipo(TipoAviso.GIRO))
        }
        assertEquals(2, giros.size)
    }

    @Test
    fun `salir del trazado avisa una vez y volver avisa otra vez`() {
        val guia = Guia(ruta, listOf(cruceEnRuta))
        assertTrue(guia.procesaPosicion(fijoEn(100.0, 1.3)).deTipo(TipoAviso.FUERA_DE_RUTA).isEmpty())

        val lejos = Posicion(Punto(0.001, puntoEn(200.0).lon), 1000L, 5.0, 1.3)
        assertEquals(1, guia.procesaPosicion(lejos).deTipo(TipoAviso.FUERA_DE_RUTA).size)
        assertEquals(0, guia.procesaPosicion(lejos).deTipo(TipoAviso.FUERA_DE_RUTA).size)

        val cerca = Posicion(Punto(0.00005, puntoEn(200.0).lon), 2000L, 5.0, 1.3)
        assertEquals(1, guia.procesaPosicion(cerca).deTipo(TipoAviso.VUELTA_A_RUTA).size)
    }

    @Test
    fun `mientras se esta fuera de ruta no se avisa de ningun cruce`() {
        val guia = Guia(ruta, listOf(cruceEnRuta))
        val lejosCercaDelCruce = Posicion(Punto(0.001, puntoEn(495.0).lon), 0L, 5.0, 1.3)
        assertTrue(guia.procesaPosicion(lejosCercaDelCruce).deTipo(TipoAviso.GIRO).isEmpty())
    }

    @Test
    fun `ir claramente hacia atras declara sentido invertido una sola vez`() {
        val guia = Guia(ruta, listOf(cruceEnRuta))
        guia.procesaPosicion(fijoEn(100.0, 1.3, 0L))
        guia.procesaPosicion(fijoEn(100.0, 1.3, 1000L))
        val invertidos = mutableListOf<Aviso>()
        for (d in listOf(90.0, 80.0, 70.0, 60.0, 50.0)) {
            invertidos.addAll(guia.procesaPosicion(fijoEn(d, 1.3)).deTipo(TipoAviso.SENTIDO_INVERTIDO))
        }
        assertEquals(1, invertidos.size)
    }

    @Test
    fun `una vez invertido el sentido no se avisa de cruces del sentido original`() {
        val guia = Guia(ruta, listOf(cruceEnRuta))
        guia.procesaPosicion(fijoEn(600.0, 1.3, 0L))
        for (d in listOf(590.0, 580.0, 570.0, 560.0, 550.0)) guia.procesaPosicion(fijoEn(d, 1.3))
        val giros = mutableListOf<Aviso>()
        for (d in listOf(520.0, 510.0, 505.0, 500.0, 495.0)) {
            giros.addAll(guia.procesaPosicion(fijoEn(d, 1.3)).deTipo(TipoAviso.GIRO))
        }
        assertTrue(giros.isEmpty())
    }

    @Test
    fun `estado informa del progreso y del proximo cruce sin anunciar ni cambiar nada`() {
        val guia = Guia(ruta, listOf(cruceEnRuta))
        val lejosDelCruce = guia.estado(fijoEn(100.0, 1.3))!!
        assertTrue(kotlin.math.abs(lejosDelCruce.distanciaRecorrida - 100.0) < 1.0)
        assertEquals(false, lejosDelCruce.fueraDeRuta)
        assertEquals(false, lejosDelCruce.ambiguo)
        assertTrue(lejosDelCruce.distanciaAlTrazado < 1.0)
        assertEquals(Accion.GIRA, lejosDelCruce.proximoCruce?.accion)
        assertEquals(Lado.DERECHA, lejosDelCruce.proximoCruce?.lado)
        assertTrue(kotlin.math.abs((lejosDelCruce.proximoCruce?.distanciaHastaCruce ?: 0.0) - 400.0) < 1.0)

        val giros = mutableListOf<Pair<Double, Aviso>>()
        var d = 100.0
        while (d <= 520) {
            val avisos = guia.procesaPosicion(fijoEn(d, 1.3, (d * 1000).toLong()))
            avisos.deTipo(TipoAviso.GIRO).forEach { giros.add(d to it) }
            d += 1
        }
        assertEquals(2, giros.size)
        assertEquals(460.0, giros[0].first)
        assertEquals(492.0, giros[1].first)

        val trasElCruce = guia.estado(fijoEn(510.0, 1.3))!!
        assertEquals(null, trasElCruce.proximoCruce)
    }

    @Test
    fun `una posicion sin precision declarada se descarta sin reventar`() {
        val guia = Guia(ruta, listOf(cruceEnRuta))
        val sinPrecision = Posicion(Punto(0.0, 0.0), 0L, Double.NaN)
        assertTrue(guia.procesaPosicion(sinPrecision).isEmpty())
    }
}
