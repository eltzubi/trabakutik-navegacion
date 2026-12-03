package com.trabakutik.navegacion.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

// Puerto a Kotlin de nucleo/guia.js. Mismo comportamiento, mismas pruebas
// (ver GuiaTest.kt) — incluida la regla de que ningún tiempo de aviso está en
// metros fijos: se define en segundos y se convierte con la velocidad del
// momento, acotada entre un suelo y un techo.

const val SEGUNDOS_AVISO_TEMPRANO = 15.0
const val METROS_AVISO_TEMPRANO_MIN = 40.0
const val METROS_AVISO_TEMPRANO_MAX = 250.0

const val SEGUNDOS_AVISO_INMEDIATO = 3.0
const val METROS_AVISO_INMEDIATO_MIN = 8.0
const val METROS_AVISO_INMEDIATO_MAX = 30.0

const val VELOCIDAD_POR_DEFECTO_MS = 1.3

const val METROS_SALIDA_DE_RUTA = 20.0
const val METROS_VUELTA_A_RUTA = 10.0
const val METROS_PARA_CONFIRMAR_INVERSION = 25.0

data class Posicion(
    val punto: Punto,
    val instante: Long,
    val precision: Double,
    val velocidad: Double? = null,
    val rumbo: Double? = null,
)

data class Progreso(val distanciaRecorrida: Double, val distanciaAlTrazado: Double, val ambiguo: Boolean)

enum class TipoAviso { FUERA_DE_RUTA, VUELTA_A_RUTA, SENTIDO_INVERTIDO, GIRO, ROTONDA, LLEGADA }

data class Aviso(
    val tipo: TipoAviso,
    val lado: Lado? = null,
    val salida: Int? = null,
    val distanciaHastaCruce: Double? = null,
    val pitidos: Int,
)

data class ProximoCruce(
    val distanciaHastaCruce: Double,
    val accion: Accion,
    val lado: Lado? = null,
    val salida: Int? = null,
)

data class EstadoGuia(
    val distanciaRecorrida: Double,
    val distanciaAlTrazado: Double,
    val fueraDeRuta: Boolean,
    val ambiguo: Boolean,
    val proximoCruce: ProximoCruce?,
)

data class Ruta(val puntos: List<Punto>)
data class CruceEnRuta(val distancia: Double, val resultado: ResultadoCruce)

private fun acotado(valor: Double, minimo: Double, maximo: Double) = min(maximo, max(minimo, valor))

private fun velocidadUtil(posicion: Posicion): Double {
    val v = posicion.velocidad
    return if (v != null && v.isFinite() && v > 0) v else VELOCIDAD_POR_DEFECTO_MS
}

private fun posicionValida(p: Posicion): Boolean {
    return p.punto.lat.isFinite() && p.punto.lon.isFinite() && p.precision.isFinite() && p.precision > 0
}

class RutaPreparada(val puntos: List<Punto>, val acumulado: List<Double>, val total: Double)

fun preparaRuta(ruta: Ruta): RutaPreparada {
    val puntos = ruta.puntos
    val acumulado = MutableList(puntos.size) { 0.0 }
    for (i in 1 until puntos.size) {
        acumulado[i] = acumulado[i - 1] + distanciaMetros(puntos[i - 1], puntos[i])
    }
    return RutaPreparada(puntos, acumulado, acumulado.lastOrNull() ?: 0.0)
}

fun proyectaRuta(rutaPreparada: RutaPreparada, punto: Punto, cerca: Double?): Progreso {
    val puntos = rutaPreparada.puntos
    val acumulado = rutaPreparada.acumulado
    var mejorGlobalDistancia = 0.0
    var mejorGlobalSeparacion = Double.POSITIVE_INFINITY
    var mejorCercaDistancia: Double? = null
    var mejorCercaSeparacion = Double.POSITIVE_INFINITY
    val ventanaCercaniaM = 150.0

    for (i in 1 until puntos.size) {
        val proyeccion = proyectaSobreTramo(punto, puntos[i - 1], puntos[i])
        val distanciaRecorrida = acumulado[i - 1] + proyeccion.distanciaDesdeA
        if (proyeccion.separacion < mejorGlobalSeparacion) {
            mejorGlobalSeparacion = proyeccion.separacion
            mejorGlobalDistancia = distanciaRecorrida
        }
        if (cerca != null && abs(distanciaRecorrida - cerca) <= ventanaCercaniaM) {
            if (proyeccion.separacion < mejorCercaSeparacion) {
                mejorCercaSeparacion = proyeccion.separacion
                mejorCercaDistancia = distanciaRecorrida
            }
        }
    }

    val margenPreferenciaM = 8.0
    var elegidaDistancia = mejorGlobalDistancia
    var elegidaSeparacion = mejorGlobalSeparacion
    if (mejorCercaDistancia != null && mejorCercaSeparacion <= mejorGlobalSeparacion + margenPreferenciaM) {
        elegidaDistancia = mejorCercaDistancia
        elegidaSeparacion = mejorCercaSeparacion
    }

    val umbralDiferenteSitioM = 30.0
    val margenEmpateM = 5.0
    var ambiguo = false
    for (i in 1 until puntos.size) {
        val proyeccion = proyectaSobreTramo(punto, puntos[i - 1], puntos[i])
        val distanciaRecorrida = acumulado[i - 1] + proyeccion.distanciaDesdeA
        if (abs(distanciaRecorrida - elegidaDistancia) > umbralDiferenteSitioM
            && proyeccion.separacion <= elegidaSeparacion + margenEmpateM
        ) {
            ambiguo = true
            break
        }
    }

    return Progreso(elegidaDistancia, elegidaSeparacion, ambiguo)
}

class Guia(ruta: Ruta, avisosCruce: List<CruceEnRuta>) {
    private val rutaPreparada = preparaRuta(ruta)
    private val cruces = avisosCruce.sortedBy { it.distancia }

    private var progresoAnterior: Double? = null
    private var fueraDeRuta = false
    private var sentido = 1
    private var avanceInvertidoAcumulado = 0.0
    private val etapasAvisadas = mutableSetOf<String>()

    fun procesaPosicion(posicion: Posicion): List<Aviso> {
        if (!posicionValida(posicion)) return emptyList()

        val progreso = proyectaRuta(rutaPreparada, posicion.punto, progresoAnterior)
        val avisos = mutableListOf<Aviso>()

        if (!fueraDeRuta && progreso.distanciaAlTrazado > METROS_SALIDA_DE_RUTA) {
            fueraDeRuta = true
            avisos.add(Aviso(tipo = TipoAviso.FUERA_DE_RUTA, pitidos = 3))
        } else if (fueraDeRuta && progreso.distanciaAlTrazado <= METROS_VUELTA_A_RUTA) {
            fueraDeRuta = false
            avisos.add(Aviso(tipo = TipoAviso.VUELTA_A_RUTA, pitidos = 2))
        }

        if (fueraDeRuta || progreso.ambiguo) {
            progresoAnterior = progreso.distanciaRecorrida
            return avisos
        }

        val anterior = progresoAnterior
        if (anterior != null) {
            val avance = progreso.distanciaRecorrida - anterior
            if (sign(avance) == -sign(sentido.toDouble()) && avance != 0.0) {
                avanceInvertidoAcumulado += abs(avance)
            } else {
                avanceInvertidoAcumulado = 0.0
            }
            if (avanceInvertidoAcumulado >= METROS_PARA_CONFIRMAR_INVERSION) {
                sentido = -sentido
                avanceInvertidoAcumulado = 0.0
                etapasAvisadas.clear()
                avisos.add(Aviso(tipo = TipoAviso.SENTIDO_INVERTIDO, pitidos = 2))
            }
        }

        if (sentido == 1) {
            val velocidad = velocidadUtil(posicion)
            val metrosTemprano = acotado(velocidad * SEGUNDOS_AVISO_TEMPRANO, METROS_AVISO_TEMPRANO_MIN, METROS_AVISO_TEMPRANO_MAX)
            val metrosInmediato = acotado(velocidad * SEGUNDOS_AVISO_INMEDIATO, METROS_AVISO_INMEDIATO_MIN, METROS_AVISO_INMEDIATO_MAX)

            for (i in cruces.indices) {
                val entrada = cruces[i]
                if (entrada.resultado.accion == Accion.SILENCIO || entrada.resultado.accion == Accion.SIGUE_RECTO) continue
                val distanciaHastaCruce = entrada.distancia - progreso.distanciaRecorrida
                if (distanciaHastaCruce < -5) continue

                val etapa = when {
                    distanciaHastaCruce <= metrosInmediato -> "inmediata"
                    distanciaHastaCruce <= metrosTemprano -> "temprana"
                    else -> null
                } ?: continue

                val clave = "$i:$etapa"
                if (!etapasAvisadas.add(clave)) continue

                avisos.add(
                    Aviso(
                        tipo = if (entrada.resultado.accion == Accion.ROTONDA) TipoAviso.ROTONDA else TipoAviso.GIRO,
                        lado = entrada.resultado.lado,
                        salida = entrada.resultado.salida,
                        distanciaHastaCruce = distanciaHastaCruce,
                        pitidos = if (etapa == "inmediata") 3 else 1,
                    )
                )
                break
            }
        }

        progresoAnterior = progreso.distanciaRecorrida
        return avisos
    }

    // Diagnóstico de solo lectura: no decide ni anuncia nada, no cambia
    // ningún estado interno — para ver por fuera (pantalla, notificación)
    // qué está pensando la guía en este instante, sobre todo para la
    // validación de campo (Fase 7).
    fun estado(posicion: Posicion): EstadoGuia? {
        if (!posicionValida(posicion)) return null
        val progreso = proyectaRuta(rutaPreparada, posicion.punto, progresoAnterior)

        var proximoCruce: ProximoCruce? = null
        for (entrada in cruces) {
            val distanciaHastaCruce = entrada.distancia - progreso.distanciaRecorrida
            if (distanciaHastaCruce < -5) continue
            proximoCruce = ProximoCruce(
                distanciaHastaCruce = distanciaHastaCruce,
                accion = entrada.resultado.accion,
                lado = entrada.resultado.lado,
                salida = entrada.resultado.salida,
            )
            break
        }

        return EstadoGuia(
            distanciaRecorrida = progreso.distanciaRecorrida,
            distanciaAlTrazado = progreso.distanciaAlTrazado,
            fueraDeRuta = fueraDeRuta,
            ambiguo = progreso.ambiguo,
            proximoCruce = proximoCruce,
        )
    }
}
