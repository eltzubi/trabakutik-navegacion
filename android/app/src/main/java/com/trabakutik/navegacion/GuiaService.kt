package com.trabakutik.navegacion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.util.Log
import com.trabakutik.navegacion.engine.Accion
import com.trabakutik.navegacion.engine.Aviso
import com.trabakutik.navegacion.engine.EstadoGuia
import com.trabakutik.navegacion.engine.Guia
import com.trabakutik.navegacion.engine.Lado
import com.trabakutik.navegacion.engine.Posicion
import com.trabakutik.navegacion.engine.Punto
import com.trabakutik.navegacion.engine.TipoAviso
import java.util.Locale
import kotlin.math.roundToInt

// El Service en primer plano: lo único que sigue vivo con la pantalla
// apagada. No decide NADA sobre la ruta — eso es trabajo de Guia, en
// :engine — solo conecta el GPS del sistema con esa decisión, y esa
// decisión con la voz y los pitidos del móvil.
class GuiaService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var tts: TextToSpeech? = null
    private var ttsListo = false
    private var tonos: ToneGenerator? = null
    private lateinit var guia: Guia
    private val manejador = Handler(Looper.getMainLooper())

    private val listenerUbicacion = LocationListener(::alRecibirUbicacion)

    override fun onCreate() {
        super.onCreate()
        guia = Guia(RutaPrueba.ruta, RutaPrueba.cruces)

        creaCanalNotificacion()
        val notificacionInicial = construyeNotificacion("Esperando señal de GPS")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                ID_NOTIFICACION,
                notificacionInicial,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } else {
            startForeground(ID_NOTIFICACION, notificacionInicial)
        }

        val power = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "trabakutik-navegacion:guia").apply {
            acquire()
        }

        tonos = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)

        tts = TextToSpeech(this) { codigo ->
            ttsListo = codigo == TextToSpeech.SUCCESS
            if (ttsListo) tts?.language = Locale("es", "ES")
        }

        empiezaEscuchaUbicacion()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        lm.removeUpdates(listenerUbicacion)
        tts?.shutdown()
        tonos?.release()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    private fun empiezaEscuchaUbicacion() {
        if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Log.e("GuiaService", "Sin permiso de ubicación, se detiene el servicio")
            stopSelf()
            return
        }
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listenerUbicacion)
    }

    private fun alRecibirUbicacion(ubicacion: Location) {
        val posicion = Posicion(
            punto = Punto(ubicacion.latitude, ubicacion.longitude, if (ubicacion.hasAltitude()) ubicacion.altitude else null),
            instante = ubicacion.time,
            precision = if (ubicacion.hasAccuracy()) ubicacion.accuracy.toDouble() else 30.0,
            velocidad = if (ubicacion.hasSpeed()) ubicacion.speed.toDouble() else null,
            rumbo = if (ubicacion.hasBearing()) ubicacion.bearing.toDouble() else null,
        )
        val avisos = guia.procesaPosicion(posicion)
        val estado = guia.estado(posicion)
        val texto = textoEstado(estado)
        actualizaNotificacion(texto)
        emiteEstado(texto)
        avisos.forEach { atiendeAviso(it) }
    }

    private fun textoEstado(estado: EstadoGuia?): String {
        if (estado == null) return "Esperando señal de GPS"
        if (estado.fueraDeRuta) {
            return "Fuera de ruta, a ${estado.distanciaAlTrazado.roundToInt()} m del trazado"
        }
        if (estado.ambiguo) {
            return "Posición ambigua sobre la ruta"
        }
        val cruce = estado.proximoCruce
        val baseTexto = "A ${estado.distanciaAlTrazado.roundToInt()} m del trazado"
        if (cruce == null) return "$baseTexto · sin más cruces por delante"
        val descripcion = when (cruce.accion) {
            Accion.GIRA -> if (cruce.lado == Lado.DERECHA) "gira a la derecha" else "gira a la izquierda"
            Accion.ROTONDA -> "rotonda, salida ${cruce.salida ?: "?"}"
            Accion.SIGUE_RECTO -> "sigue recto"
            Accion.SILENCIO -> "sin indicación"
        }
        return "$baseTexto · próximo: $descripcion en ${cruce.distanciaHastaCruce.roundToInt()} m"
    }

    private fun emiteEstado(texto: String) {
        val intent = Intent(ACCION_ESTADO).apply {
            setPackage(packageName)
            putExtra(EXTRA_TEXTO, texto)
        }
        sendBroadcast(intent)
    }

    private fun atiendeAviso(aviso: Aviso) {
        pitaVeces(aviso.pitidos)
        manejador.postDelayed({ dice(frasePara(aviso)) }, aviso.pitidos * 200L + 150L)
    }

    private fun frasePara(aviso: Aviso): String = when (aviso.tipo) {
        TipoAviso.FUERA_DE_RUTA -> "Te has salido de la ruta"
        TipoAviso.VUELTA_A_RUTA -> "Has vuelto a la ruta"
        TipoAviso.SENTIDO_INVERTIDO -> "Vas en sentido contrario a la ruta"
        TipoAviso.LLEGADA -> "Has llegado"
        TipoAviso.GIRO -> {
            val lado = if (aviso.lado == Lado.DERECHA) "a la derecha" else "a la izquierda"
            val distancia = aviso.distanciaHastaCruce
            if (aviso.pitidos >= 3 || distancia == null) {
                "Gira $lado"
            } else {
                "En ${distancia.roundToInt()} metros, gira $lado"
            }
        }
        TipoAviso.ROTONDA -> {
            val salida = aviso.salida
            if (salida != null) "En la rotonda, toma la salida $salida" else "Entra en la rotonda"
        }
    }

    private fun pitaVeces(veces: Int, restantes: Int = veces) {
        if (restantes <= 0) return
        tonos?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
        manejador.postDelayed({ pitaVeces(veces, restantes - 1) }, 200L)
    }

    private fun dice(texto: String) {
        if (!ttsListo) return
        tts?.speak(texto, TextToSpeech.QUEUE_ADD, null, null)
    }

    private fun creaCanalNotificacion() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val canal = NotificationChannel(ID_CANAL, "Guía de navegación", NotificationManager.IMPORTANCE_LOW)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(canal)
    }

    private fun construyeNotificacion(texto: String): Notification {
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, ID_CANAL)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle("Trabakutik navegación (prueba)")
            .setContentText(texto)
            .setOngoing(true)
            .setContentIntent(abrir)
            .build()
    }

    private fun actualizaNotificacion(texto: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(ID_NOTIFICACION, construyeNotificacion(texto))
    }

    companion object {
        private const val ID_CANAL = "guia_navegacion"
        private const val ID_NOTIFICACION = 1
        const val ACCION_ESTADO = "com.trabakutik.navegacion.ESTADO"
        const val EXTRA_TEXTO = "texto"
    }
}
