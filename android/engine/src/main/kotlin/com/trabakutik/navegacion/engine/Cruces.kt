package com.trabakutik.navegacion.engine

import kotlin.math.abs

// Puerto a Kotlin de nucleo/cruces.js. Mismo comportamiento, mismas pruebas
// (ver CrucesTest.kt).

enum class Sentido { AMBOS, SOLO_ENTRADA, SOLO_SALIDA, PROHIBIDA }
enum class TipoVia { PISTA, CALLE, CARRETERA }
enum class Accion { GIRA, SIGUE_RECTO, ROTONDA, SILENCIO }
enum class Lado { IZQUIERDA, DERECHA }

data class Rama(val rumbo: Double, val tipo: TipoVia = TipoVia.PISTA, val sentido: Sentido = Sentido.AMBOS)

data class Cruce(val punto: Punto, val ramas: List<Rama>, val rotonda: Boolean = false)

data class ResultadoCruce(
    val accion: Accion,
    val lado: Lado? = null,
    val angulo: Double? = null,
    val salida: Int? = null,
)

private const val UMBRAL_RAMA_ENCAJA = 45.0
private const val UMBRAL_RECTO = 30.0

private fun puedeSalirsePor(rama: Rama) = rama.sentido == Sentido.AMBOS || rama.sentido == Sentido.SOLO_SALIDA
private fun puedeEntrarsePor(rama: Rama) = rama.sentido == Sentido.AMBOS || rama.sentido == Sentido.SOLO_ENTRADA

private fun ramaMasCercana(ramas: List<Rama>, rumboBuscado: Double): Rama? {
    var mejor: Rama? = null
    var mejorDiferencia = Double.POSITIVE_INFINITY
    for (rama in ramas) {
        val diferencia = abs(diferenciaRumbo(rama.rumbo, rumboBuscado))
        if (diferencia < mejorDiferencia) {
            mejor = rama
            mejorDiferencia = diferencia
        }
    }
    return if (mejor != null && mejorDiferencia <= UMBRAL_RAMA_ENCAJA) mejor else null
}

private fun giroHorarioDesde(desde: Double, hasta: Double): Double {
    return ((hasta - desde) % 360 + 360) % 360
}

class ClasificacionInvalida(mensaje: String) : Exception(mensaje)

fun clasificaCruce(cruce: Cruce, rumboLlegada: Double, rumboSalida: Double): ResultadoCruce {
    val ramas = cruce.ramas
    val ramasParaEntrar = ramas.filter(::puedeEntrarsePor)
    val ramasParaSalir = ramas.filter(::puedeSalirsePor)

    val ramaLlegada = ramaMasCercana(ramasParaEntrar, (rumboLlegada + 180) % 360)
        ?: throw ClasificacionInvalida("clasificaCruce: ninguna rama de entrada coincide con el rumbo de llegada")

    val ramaSalida = ramaMasCercana(ramasParaSalir, rumboSalida)
        ?: throw ClasificacionInvalida("clasificaCruce: ninguna rama de salida coincide con el rumbo real de salida")

    val alternativas = ramasParaSalir.filter { it !== ramaLlegada && it !== ramaSalida }
    if (alternativas.isEmpty()) {
        return ResultadoCruce(accion = Accion.SILENCIO)
    }

    if (cruce.rotonda) {
        val salidasOrdenadas = ramasParaSalir
            .filter { it !== ramaLlegada }
            .sortedBy { giroHorarioDesde(rumboLlegada, it.rumbo) }
        val salida = salidasOrdenadas.indexOf(ramaSalida) + 1
        val angulo = diferenciaRumbo(rumboLlegada, ramaSalida.rumbo)
        return ResultadoCruce(
            accion = Accion.ROTONDA,
            lado = if (angulo >= 0) Lado.DERECHA else Lado.IZQUIERDA,
            angulo = angulo,
            salida = salida,
        )
    }

    val angulo = diferenciaRumbo(rumboLlegada, ramaSalida.rumbo)
    if (abs(angulo) < UMBRAL_RECTO) {
        return ResultadoCruce(accion = Accion.SIGUE_RECTO)
    }
    return ResultadoCruce(
        accion = Accion.GIRA,
        lado = if (angulo >= 0) Lado.DERECHA else Lado.IZQUIERDA,
        angulo = angulo,
    )
}
