package com.trabakutik.navegacion

import com.trabakutik.navegacion.engine.Accion
import com.trabakutik.navegacion.engine.CruceEnRuta
import com.trabakutik.navegacion.engine.Lado
import com.trabakutik.navegacion.engine.Punto
import com.trabakutik.navegacion.engine.ResultadoCruce
import com.trabakutik.navegacion.engine.Ruta

// Ruta y cruces de prueba del primer APK: un tramo de ~1.050 m del GPX real
// que pasó el autor (24_noche.gpx, grabado el 24 de noviembre de 2026).
//
// LOS TRES CRUCES NO ESTÁN COMPROBADOS CONTRA EL MAPA REAL (OpenStreetMap):
// esta sesión no pudo llegar a Overpass (la conexión se corta en el saludo
// TLS, un bloqueo de la política de red de este entorno, no un fallo
// puntual). Están calculados solo con la geometría que el propio GPX ya
// grabó: el rumbo de llegada y de salida en cada punto de giro claro, más
// una rama "sigue recto" inferida como única alternativa, para que
// cruces.js tenga algo que comparar. Sirven para probar que la app habla y
// pita con la pantalla apagada — NO para dar por buena la clasificación de
// esos cruces sobre el terreno real: eso es trabajo de la Fase 7 (validación
// de campo), con el autor andando o pedaleando de verdad.
object RutaPrueba {
    val puntos: List<Punto> = listOf(
        Punto(43.135806, -2.490601),
        Punto(43.135808, -2.490553),
        Punto(43.135837, -2.490538),
        Punto(43.135855, -2.490524),
        Punto(43.135866, -2.490506),
        Punto(43.135879, -2.490482),
        Punto(43.135901, -2.490465),
        Punto(43.135932, -2.490464),
        Punto(43.135963, -2.490476),
        Punto(43.135991, -2.490487),
        Punto(43.136019, -2.490492),
        Punto(43.136044, -2.490496),
        Punto(43.136071, -2.490510),
        Punto(43.136099, -2.490545),
        Punto(43.136119, -2.490593),
        Punto(43.136125, -2.490664),
        Punto(43.136142, -2.490737),
        Punto(43.136161, -2.490821),
        Punto(43.136182, -2.490913),
        Punto(43.136204, -2.491012),
        Punto(43.136226, -2.491112),
        Punto(43.136248, -2.491211),
        Punto(43.136271, -2.491310),
        Punto(43.136296, -2.491413),
        Punto(43.136321, -2.491515),
        Punto(43.136347, -2.491616),
        Punto(43.136371, -2.491718),
        Punto(43.136395, -2.491819),
        Punto(43.136419, -2.491923),
        Punto(43.136442, -2.492023),
        Punto(43.136467, -2.492120),
        Punto(43.136491, -2.492221),
        Punto(43.136518, -2.492323),
        Punto(43.136544, -2.492427),
        Punto(43.136570, -2.492526),
        Punto(43.136597, -2.492623),
        Punto(43.136632, -2.492709),
        Punto(43.136687, -2.492770),
        Punto(43.136753, -2.492800),
        Punto(43.136825, -2.492802),
        Punto(43.136895, -2.492777),
        Punto(43.136961, -2.492746),
        Punto(43.137030, -2.492715),
        Punto(43.137099, -2.492682),
        Punto(43.137167, -2.492649),
        Punto(43.137237, -2.492616),
        Punto(43.137303, -2.492586),
        Punto(43.137364, -2.492559),
        Punto(43.137422, -2.492533),
        Punto(43.137478, -2.492503),
        Punto(43.137532, -2.492468),
        Punto(43.137581, -2.492425),
        Punto(43.137620, -2.492367),
        Punto(43.137654, -2.492305),
        Punto(43.137689, -2.492257),
        Punto(43.137739, -2.492237),
        Punto(43.137791, -2.492255),
        Punto(43.137828, -2.492320),
        Punto(43.137836, -2.492410),
        Punto(43.137828, -2.492508),
        Punto(43.137826, -2.492629),
        Punto(43.137834, -2.492759),
        Punto(43.137851, -2.492894),
        Punto(43.137878, -2.493034),
        Punto(43.137916, -2.493178),
        Punto(43.137954, -2.493322),
        Punto(43.138001, -2.493466),
        Punto(43.138054, -2.493605),
        Punto(43.138105, -2.493749),
        Punto(43.138147, -2.493900),
        Punto(43.138176, -2.494064),
        Punto(43.138192, -2.494236),
        Punto(43.138203, -2.494414),
        Punto(43.138208, -2.494595),
        Punto(43.138210, -2.494780),
        Punto(43.138212, -2.494972),
        Punto(43.138214, -2.495171),
        Punto(43.138216, -2.495376),
        Punto(43.138217, -2.495582),
        Punto(43.138214, -2.495782),
        Punto(43.138203, -2.495982),
        Punto(43.138188, -2.496181),
        Punto(43.138174, -2.496377),
        Punto(43.138171, -2.496575),
        Punto(43.138199, -2.496764),
        Punto(43.138260, -2.496935),
        Punto(43.138328, -2.497098),
        Punto(43.138386, -2.497262),
        Punto(43.138420, -2.497436),
        Punto(43.138431, -2.497616),
        Punto(43.138418, -2.497794),
        Punto(43.138389, -2.497961),
        Punto(43.138356, -2.498123),
        Punto(43.138339, -2.498274),
        Punto(43.138356, -2.498422),
        Punto(43.138413, -2.498550),
        Punto(43.138483, -2.498653),
        Punto(43.138613, -2.498663),
        Punto(43.138730, -2.498675),
        Punto(43.138856, -2.498679),
        Punto(43.138984, -2.498680),
        Punto(43.139111, -2.498711),
        Punto(43.139227, -2.498774),
        Punto(43.139325, -2.498876),
        Punto(43.139409, -2.499014),
        Punto(43.139477, -2.499176),
        Punto(43.139525, -2.499359),    )

    val ruta = Ruta(puntos)

    // Cada cruce: rama por la que se llega, rama que de verdad se tomó (la
    // del propio GPX) y una rama "recto" inferida como alternativa.
    val cruces: List<CruceEnRuta> = listOf(
        cruce(distancia = 226.1, entra = 115.0, sale = 340.5, recto = 295.0),
        cruce(distancia = 383.5, entra = 142.7, sale = 266.5, recto = 322.7),
        cruce(distancia = 898.3, entra = 121.2, sale = 337.7, recto = 301.2),
    )

    private fun cruce(distancia: Double, entra: Double, sale: Double, recto: Double): CruceEnRuta {
        val rumboLlegada = (entra + 180) % 360
        val angulo = ((sale - rumboLlegada + 540) % 360) - 180
        val resultado = ResultadoCruce(
            accion = Accion.GIRA,
            lado = if (angulo >= 0) Lado.DERECHA else Lado.IZQUIERDA,
            angulo = angulo,
        )
        return CruceEnRuta(distancia, resultado)
    }
}
