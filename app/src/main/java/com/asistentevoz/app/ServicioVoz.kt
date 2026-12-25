package com.asistentevoz.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.quicksettings.TileService
import android.speech.SpeechRecognizer
import android.widget.Toast

/**
 * Escucha órdenes mientras se usa otra app.
 *
 * Para gastar menos batería, el micrófono solo está abierto mientras suena un
 * video o música y durante [ESPERA_MS] después. El resto del tiempo el servicio
 * duerme, y Android lo despierta cuando algo vuelve a sonar.
 */
class ServicioVoz : Service(), Escucha.Oyente {

    private val reloj = Handler(Looper.getMainLooper())
    private val turno = Runnable(::decidir)
    private val ejecutarPendiente = Runnable { pendiente?.let(::ejecutar) }

    private lateinit var escucha: Escucha
    private lateinit var ordenes: Ordenes
    private lateinit var multimedia: Multimedia
    private lateinit var audio: AudioManager

    private var pendiente: Comando? = null
    private var ultimaActividad = 0L
    private var fallosSeguidos = 0

    private val alCambiarSonido = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configuraciones: MutableList<AudioPlaybackConfiguration>?) {
            if (dormido && multimedia.sonando) programar(0)
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        escucha = Escucha(this, this)
        multimedia = Multimedia(this)
        ordenes = Ordenes(this, enSegundoPlano = true) { mensaje ->
            Toast.makeText(this, mensaje, Toast.LENGTH_SHORT).show()
        }
        audio = getSystemService(AudioManager::class.java)
        audio.registerAudioPlaybackCallback(alCambiarSonido, reloj)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, getString(R.string.canal), NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == DETENER) {
            stopSelf()
            return START_NOT_STICKY
        }
        val aviso = notificacion(R.string.segundo_plano_escuchando)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(ID, aviso, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(ID, aviso)
        }
        cambiarActivo(true)
        ultimaActividad = SystemClock.elapsedRealtime()
        if (!escucha.activa) programar(0)
        // Android no deja volver a abrir el micrófono sin que la persona abra la app.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        reloj.removeCallbacksAndMessages(null)
        audio.unregisterAudioPlaybackCallback(alCambiarSonido)
        escucha.cerrar()
        cambiarActivo(false)
        super.onDestroy()
    }

    private fun programar(espera: Long) {
        reloj.removeCallbacks(turno)
        reloj.postDelayed(turno, espera)
    }

    private fun decidir() {
        val ahora = SystemClock.elapsedRealtime()
        if (multimedia.sonando) ultimaActividad = ahora
        val dormir = ahora - ultimaActividad > ESPERA_MS
        if (dormir != dormido) {
            dormido = dormir
            ServicioAnuncios.instancia?.mostrarIndicador()
            getSystemService(NotificationManager::class.java).notify(
                ID,
                notificacion(if (dormir) R.string.segundo_plano_dormido else R.string.segundo_plano_escuchando),
            )
        }
        if (!dormir) escucha.empezar()
    }

    override fun alCambiarEstado(escuchando: Boolean, mensaje: Int) {
        if (escuchando) return
        when (escucha.ultimoError) {
            null, SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                fallosSeguidos = 0
                programar(PAUSA_MS)
            }
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                Toast.makeText(this, mensaje, Toast.LENGTH_LONG).show()
                stopSelf()
            }
            else -> {
                // Espera cada vez más, para no gastar batería si el reconocedor está fallando.
                fallosSeguidos = (fallosSeguidos + 1).coerceAtMost(MAX_FALLOS)
                programar(PAUSA_MS shl fallosSeguidos)
            }
        }
    }

    /** Actúa sin esperar al final de la frase, que con un video hablando puede no llegar. */
    override fun alOir(texto: String) {
        val comando = Comando.en(texto)
        if (comando == pendiente && comando !is Comando.Mover) return
        pendiente = comando
        reloj.removeCallbacks(ejecutarPendiente)
        if (comando != null) {
            val espera = Comando.espera(comando, texto)
            if (espera == 0L) ejecutar(comando) else reloj.postDelayed(ejecutarPendiente, espera)
        }
    }

    override fun alTerminar(texto: String) {
        Comando.en(texto)?.let(::ejecutar) ?: olvidar()
    }

    private fun ejecutar(comando: Comando) {
        olvidar()
        ultimaActividad = SystemClock.elapsedRealtime()
        ordenes.ejecutar(comando)
        if (escucha.activa) escucha.cancelar()
    }

    private fun cambiarActivo(nuevo: Boolean) {
        activo = nuevo
        dormido = false
        ServicioAnuncios.instancia?.mostrarIndicador()
        alCambiarActivo?.invoke()
        TileService.requestListeningState(this, ComponentName(this, BotonPanel::class.java))
    }

    private fun olvidar() {
        pendiente = null
        reloj.removeCallbacks(ejecutarPendiente)
    }

    private fun notificacion(estado: Int): Notification {
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val detener = PendingIntent.getService(
            this, 1, Intent(this, ServicioVoz::class.java).setAction(DETENER), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(estado))
            .setContentIntent(abrir)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_notificacion), getString(R.string.detener), detener,
                ).build()
            )
            .build()
    }

    companion object {
        var activo = false
            private set

        /** Encendido, pero con el micrófono cerrado porque no suena nada. */
        var dormido = false
            private set

        /** Avisa a la pantalla de la app, si está abierta. */
        var alCambiarActivo: (() -> Unit)? = null

        private const val CANAL = "escucha"
        private const val ID = 1
        private const val DETENER = "detener"
        private const val ESPERA_MS = 2 * 60 * 1000L
        // Entre una escucha y la siguiente no se oye nada, así que el corte es mínimo.
        private const val PAUSA_MS = 100L
        private const val MAX_FALLOS = 8


        fun empezar(contexto: Context) {
            contexto.startForegroundService(Intent(contexto, ServicioVoz::class.java))
        }

        fun parar(contexto: Context) {
            contexto.stopService(Intent(contexto, ServicioVoz::class.java))
        }
    }
}
