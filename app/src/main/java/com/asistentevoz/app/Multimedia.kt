package com.asistentevoz.app

import android.content.ComponentName
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent
import kotlin.math.abs
import kotlin.math.roundToInt

/** Controla lo que esté sonando en el celular, sea de la app que sea. */
class Multimedia(private val contexto: Context) {

    enum class Resultado { HECHO, SIN_PERMISO, NADA_SONANDO, NO_SE_PUEDE }

    private val audio = contexto.getSystemService(AudioManager::class.java)
    private val sesiones = contexto.getSystemService(MediaSessionManager::class.java)

    /** Si hay música o un video en marcha. No necesita permisos. */
    val sonando: Boolean
        get() = audio.activePlaybackConfigurations.any {
            it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA
        }

    val puedeMover: Boolean
        get() = controles() != null

    fun pausar() = pulsar(KeyEvent.KEYCODE_MEDIA_PAUSE)

    fun reanudar() = pulsar(KeyEvent.KEYCODE_MEDIA_PLAY)

    private fun pulsar(tecla: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, tecla))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, tecla))
    }

    /** Suma o resta puntos de 0 a 100. Devuelve el volumen que queda, en porcentaje. */
    fun cambiarVolumen(puntos: Int): Int {
        // El celular tiene pocos niveles: una cantidad pequeña mueve al menos uno.
        val pasos = niveles(abs(puntos)).coerceAtLeast(1)
        val actual = audio.getStreamVolume(CANAL)
        return dejarEn(
            if (puntos > 0) actual + pasos else (actual - pasos).coerceAtLeast(minOf(actual, nivelMinimo))
        )
    }

    /** Devuelve el volumen que queda, en porcentaje. */
    fun ponerVolumen(porcentaje: Int): Int = dejarEn(niveles(porcentaje).coerceAtLeast(nivelMinimo))

    private val maximo get() = audio.getStreamMaxVolume(CANAL)
    private val nivelMinimo get() = niveles(Comando.VOLUMEN_MINIMO).coerceAtLeast(1)

    private fun niveles(porcentaje: Int) = (maximo * porcentaje / 100f).roundToInt()

    private fun dejarEn(nivel: Int): Int {
        audio.setStreamVolume(CANAL, nivel.coerceIn(0, maximo), AudioManager.FLAG_SHOW_UI)
        return (audio.getStreamVolume(CANAL) * 100f / maximo).roundToInt()
    }

    fun mover(segundos: Int): Resultado {
        val lista = controles() ?: return Resultado.SIN_PERMISO
        val control = lista.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: lista.firstOrNull { it.playbackState != null }
            ?: return Resultado.NADA_SONANDO
        val estado = control.playbackState ?: return Resultado.NADA_SONANDO
        if (estado.actions and PlaybackState.ACTION_SEEK_TO == 0L) return Resultado.NO_SE_PUEDE

        val duracion = control.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val destino = (posicion(estado) + segundos * 1000L).coerceAtLeast(0L)
        control.transportControls.seekTo(if (duracion > 0) destino.coerceAtMost(duracion) else destino)
        return Resultado.HECHO
    }

    /** La app que reproduce solo informa su posición de vez en cuando; el resto se calcula. */
    private fun posicion(estado: PlaybackState): Long {
        if (estado.state != PlaybackState.STATE_PLAYING) return estado.position
        val transcurrido = SystemClock.elapsedRealtime() - estado.lastPositionUpdateTime
        return estado.position + (transcurrido * estado.playbackSpeed).toLong()
    }

    /** Null si la persona no ha dado el acceso a notificaciones, que Android exige para esto. */
    private fun controles(): List<MediaController>? = try {
        sesiones.getActiveSessions(ComponentName(contexto, AccesoMultimedia::class.java))
    } catch (_: SecurityException) {
        null
    }

    private companion object {
        const val CANAL = AudioManager.STREAM_MUSIC
    }
}
